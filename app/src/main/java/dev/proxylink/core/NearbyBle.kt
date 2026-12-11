package dev.proxylink.core

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import java.util.UUID

// the bluetooth part of sending to a device nearby (docs/nearby.md). bluetooth only finds the other phone and carries a few small messages (the key
// agreement, the request, the answer, the sealed hotspot data); the file itself never goes over bluetooth. one GATT service with one characteristic
// is a message pipe: the sender writes to it, the receiver answers by notifications. the messages are cut into pieces by NearbyFrames.
//   receiver  = NearbyPeripheral: advertises the service (no name, only the rotating id of NearbyId) and serves ONE client at a time
//   sender    = NearbyCentral: scans 15 s for the service, connects to the one the person picks
// the callers check the permissions first (NearbyBle.missing) and say why before the system dialog; every call here is made after that
object NearbyBle {
    val SERVICE_UUID: UUID = UUID.fromString("b8148ada-b940-4e32-ad92-318d43bd31b7")
    val CHAR_UUID: UUID = UUID.fromString("b8148adb-b940-4e32-ad92-318d43bd31b7")
    val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    const val WANTED_MTU = 185

    const val SCAN_PERMISSION = Manifest.permission.BLUETOOTH_SCAN
    const val ADVERTISE_PERMISSION = Manifest.permission.BLUETOOTH_ADVERTISE
    const val CONNECT_PERMISSION = Manifest.permission.BLUETOOTH_CONNECT
    const val WIFI_PERMISSION = Manifest.permission.NEARBY_WIFI_DEVICES

    // sending needs scan, connect and the wifi devices (the hotspot); receiving needs advertise, connect and the wifi devices (joining it)
    val SEND_PERMISSIONS = arrayOf(SCAN_PERMISSION, CONNECT_PERMISSION, WIFI_PERMISSION)
    val RECEIVE_PERMISSIONS = arrayOf(ADVERTISE_PERMISSION, CONNECT_PERMISSION, WIFI_PERMISSION)

    fun missing(ctx: Context, wanted: Array<String>): List<String> =
        wanted.filter { ctx.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }

    fun enabled(ctx: Context): Boolean = ctx.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true
}

// ---- the receiving side ----
@SuppressLint("MissingPermission")
class NearbyPeripheral(private val ctx: Context, private val id: NearbyId, private val l: Listener) {
    interface Listener {
        fun onClient(connected: Boolean)
        fun onMessage(message: ByteArray)
        fun onError(reason: String)
    }

    private val main = Handler(Looper.getMainLooper())
    private val manager = ctx.getSystemService(BluetoothManager::class.java)
    private var server: BluetoothGattServer? = null
    private var advertiser: BluetoothLeAdvertiser? = null
    private var characteristic: BluetoothGattCharacteristic? = null
    @Volatile private var client: BluetoothDevice? = null
    @Volatile private var mtu = 23
    private val joiner = NearbyFrames.Joiner()
    private val queue = ArrayDeque<ByteArray>()
    private var notifying = false
    @Volatile private var running = false

    private val refresh = object : Runnable {
        override fun run() { if (running) { advertise(); main.postDelayed(this, NearbyId.PERIOD_MS) } }
    }

    private val advCb = object : AdvertiseCallback() {
        override fun onStartFailure(errorCode: Int) { main.post { l.onError("advertise $errorCode") } }
    }

    // must be called on the main thread. false: nothing started (the reason went to onError)
    fun start(): Boolean {
        val adapter = manager?.adapter
        if (adapter == null || !adapter.isEnabled) { l.onError("bluetooth_off"); return false }
        advertiser = adapter.bluetoothLeAdvertiser
        if (advertiser == null) { l.onError("advertise_unsupported"); return false }
        server = manager.openGattServer(ctx, gattCb)
        val srv = server ?: run { l.onError("gatt"); return false }
        val ch = BluetoothGattCharacteristic(
            NearbyBle.CHAR_UUID, BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_NOTIFY, BluetoothGattCharacteristic.PERMISSION_WRITE,
        )
        ch.addDescriptor(BluetoothGattDescriptor(NearbyBle.CCCD_UUID, BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE))
        val svc = BluetoothGattService(NearbyBle.SERVICE_UUID, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        svc.addCharacteristic(ch)
        characteristic = ch
        running = true
        srv.addService(svc)                         // the advertising starts when the service is in (onServiceAdded)
        return true
    }

    fun stop() {
        running = false
        main.removeCallbacks(refresh)
        runCatching { advertiser?.stopAdvertising(advCb) }
        client?.let { c -> runCatching { server?.cancelConnection(c) } }
        runCatching { server?.close() }
        server = null; advertiser = null; characteristic = null; client = null
        queue.clear(); notifying = false; mtu = 23
        id.clear()
    }

    // sends one message to the connected phone (main thread)
    fun send(message: ByteArray) {
        if (client == null) return
        NearbyFrames.cut(message, mtu - 3).forEach { queue.addLast(it) }
        pump()
    }

    fun dropClient() { client?.let { c -> runCatching { server?.cancelConnection(c) } } }

    private fun pump() {
        if (notifying || queue.isEmpty()) return
        val c = client ?: return
        val ch = characteristic ?: return
        val piece = queue.removeFirst()
        notifying = true
        val r = runCatching { server?.notifyCharacteristicChanged(c, ch, false, piece) }.getOrNull()
        if (r != BluetoothStatusCodes.SUCCESS) { notifying = false; queue.clear(); l.onError("notify") }
    }

    private fun advertise() {
        val adv = advertiser ?: return
        runCatching { adv.stopAdvertising(advCb) }
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_BALANCED).setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM)
            .setConnectable(true).setTimeout(0).build()
        // the service in the advertisement, the rotating id in the scan response (together they do not fit 31 bytes); no name, no fingerprint
        val data = AdvertiseData.Builder().setIncludeDeviceName(false).addServiceUuid(ParcelUuid(NearbyBle.SERVICE_UUID)).build()
        val response = AdvertiseData.Builder().setIncludeDeviceName(false).addServiceData(ParcelUuid(NearbyBle.SERVICE_UUID), id.current()).build()
        adv.startAdvertising(settings, data, response, advCb)
    }

    private val gattCb = object : BluetoothGattServerCallback() {
        override fun onServiceAdded(status: Int, service: BluetoothGattService) {
            main.post {
                if (!running) return@post
                if (status == BluetoothGatt.GATT_SUCCESS) { advertise(); main.postDelayed(refresh, NearbyId.PERIOD_MS) } else l.onError("service $status")
            }
        }

        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                if (client == null) { client = device; joiner.reset(); main.post { l.onClient(true) } }
                else runCatching { server?.cancelConnection(device) }       // one phone at a time
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED && device == client) {
                client = null
                main.post { queue.clear(); notifying = false; mtu = 23; l.onClient(false); if (running) advertise() }
            }
        }

        override fun onMtuChanged(device: BluetoothDevice, mtu: Int) { if (device == client) this@NearbyPeripheral.mtu = mtu }

        override fun onCharacteristicWriteRequest(
            device: BluetoothDevice, requestId: Int, characteristic: BluetoothGattCharacteristic, preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray,
        ) {
            if (responseNeeded) runCatching { server?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null) }
            if (device != client || characteristic.uuid != NearbyBle.CHAR_UUID) return
            joiner.feed(value)?.let { m -> main.post { l.onMessage(m) } }
        }

        override fun onDescriptorWriteRequest(
            device: BluetoothDevice, requestId: Int, descriptor: BluetoothGattDescriptor, preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray,
        ) {
            if (responseNeeded) runCatching { server?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null) }
        }

        override fun onNotificationSent(device: BluetoothDevice, status: Int) { main.post { notifying = false; pump() } }
    }
}

// ---- the sending side ----
@SuppressLint("MissingPermission")
class NearbyCentral(private val ctx: Context, private val l: Listener) {
    class Found(val address: String, val id: ByteArray, val rssi: Int)

    interface Listener {
        fun onFound(found: Found)
        fun onScanEnd()
        fun onReady()
        fun onMessage(message: ByteArray)
        fun onClosed(reason: String)
    }

    private val main = Handler(Looper.getMainLooper())
    private val manager = ctx.getSystemService(BluetoothManager::class.java)
    private var scanning = false
    private var gatt: BluetoothGatt? = null
    private var characteristic: BluetoothGattCharacteristic? = null
    @Volatile private var mtu = 23
    private val joiner = NearbyFrames.Joiner()
    private val queue = ArrayDeque<ByteArray>()
    private var writing = false
    private var open = false
    private val stopScanRunnable = Runnable { stopScan(); l.onScanEnd() }

    private val scanCb = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val id = result.scanRecord?.getServiceData(ParcelUuid(NearbyBle.SERVICE_UUID)) ?: return
            val f = Found(result.device.address, id, result.rssi)
            main.post { if (scanning) l.onFound(f) }
        }
        override fun onScanFailed(errorCode: Int) { main.post { scanning = false; main.removeCallbacks(stopScanRunnable); l.onClosed("scan $errorCode") } }
    }

    // looks for phones that receive nearby, for at most durationMs (main thread)
    fun scan(durationMs: Long): Boolean {
        val adapter = manager?.adapter
        val scanner = adapter?.bluetoothLeScanner
        if (adapter == null || !adapter.isEnabled || scanner == null) { l.onClosed("bluetooth_off"); return false }
        val filter = ScanFilter.Builder().setServiceUuid(ParcelUuid(NearbyBle.SERVICE_UUID)).build()
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        scanning = true
        scanner.startScan(listOf(filter), settings, scanCb)
        main.postDelayed(stopScanRunnable, durationMs)
        return true
    }

    fun stopScan() {
        main.removeCallbacks(stopScanRunnable)
        if (scanning) runCatching { manager?.adapter?.bluetoothLeScanner?.stopScan(scanCb) }
        scanning = false
    }

    fun connect(address: String) {
        stopScan()
        val device = runCatching { manager?.adapter?.getRemoteDevice(address) }.getOrNull() ?: run { l.onClosed("device"); return }
        open = true
        gatt = device.connectGatt(ctx, false, gattCb, BluetoothDevice.TRANSPORT_LE)
    }

    fun send(message: ByteArray) {
        if (!open) return
        NearbyFrames.cut(message, mtu - 3).forEach { queue.addLast(it) }
        pump()
    }

    fun close() {
        stopScan()
        open = false
        queue.clear(); writing = false
        runCatching { gatt?.disconnect() }
        runCatching { gatt?.close() }
        gatt = null; characteristic = null; mtu = 23
    }

    private fun fail(reason: String) { if (open) { close(); l.onClosed(reason) } }

    private fun pump() {
        if (writing || queue.isEmpty()) return
        val g = gatt ?: return
        val ch = characteristic ?: return
        val piece = queue.removeFirst()
        writing = true
        val r = runCatching { g.writeCharacteristic(ch, piece, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) }.getOrNull()
        if (r != BluetoothStatusCodes.SUCCESS) { writing = false; fail("write") }
    }

    private val gattCb = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                if (!g.requestMtu(NearbyBle.WANTED_MTU)) g.discoverServices()
            } else main.post { fail(if (newState == BluetoothProfile.STATE_DISCONNECTED) "disconnected" else "connect $status") }
        }

        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) this@NearbyCentral.mtu = mtu
            g.discoverServices()
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            val ch = g.getService(NearbyBle.SERVICE_UUID)?.getCharacteristic(NearbyBle.CHAR_UUID)
            val cccd = ch?.getDescriptor(NearbyBle.CCCD_UUID)
            if (status != BluetoothGatt.GATT_SUCCESS || ch == null || cccd == null) { main.post { fail("service") }; return }
            characteristic = ch
            g.setCharacteristicNotification(ch, true)
            val r = g.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
            if (r != BluetoothStatusCodes.SUCCESS) main.post { fail("subscribe") }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            main.post { if (status == BluetoothGatt.GATT_SUCCESS) { joiner.reset(); l.onReady() } else fail("subscribe") }
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, ch: BluetoothGattCharacteristic, value: ByteArray) {
            joiner.feed(value)?.let { m -> main.post { if (open) l.onMessage(m) } }
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, ch: BluetoothGattCharacteristic, status: Int) {
            main.post { writing = false; if (status == BluetoothGatt.GATT_SUCCESS) pump() else fail("write $status") }
        }
    }
}
