package dev.proxylink

import android.nfc.cardemulation.HostApduService
import android.os.Bundle
import dev.proxylink.core.NfcShare

// nfc card emulation of the SENDING phone. it answers one command and nothing else: the SELECT of the proxylink AID, with the one-time
// ticket of the open image offer (address, port, token, certificate fingerprint; no image, no name). without an open offer, or after the
// ticket was given out once, or after the offer expired, it answers "not found". the other phone reads it in reader mode.
// not Android Beam (removed from android), no data of the user goes over nfc
class NfcOfferService : HostApduService() {
    override fun processCommandApdu(apdu: ByteArray, extras: Bundle?): ByteArray {
        val isSelect = apdu.size >= 5 + AID.size && apdu[0] == 0x00.toByte() && apdu[1] == 0xA4.toByte() && apdu[2] == 0x04.toByte() &&
            apdu[3] == 0x00.toByte() && apdu[4].toInt() == AID.size && AID.indices.all { apdu[5 + it] == AID[it] }
        if (!isSelect) return SW_INS_NOT_SUPPORTED
        val ticket = NfcShare.takeTicket() ?: return SW_NOT_FOUND
        return ticket + SW_OK
    }

    override fun onDeactivated(reason: Int) {}

    companion object {
        // F0 + "PROXYLINK" (a proprietary application id); the same value is in res/xml/apdu_service.xml
        val AID = byteArrayOf(0xF0.toByte(), 0x50, 0x52, 0x4F, 0x58, 0x59, 0x4C, 0x49, 0x4E, 0x4B)
        val SW_OK = byteArrayOf(0x90.toByte(), 0x00)
        val SW_NOT_FOUND = byteArrayOf(0x6A, 0x82.toByte())
        val SW_INS_NOT_SUPPORTED = byteArrayOf(0x6D, 0x00)

        // the command the reading phone sends: SELECT by AID
        fun selectCommand(): ByteArray = byteArrayOf(0x00, 0xA4.toByte(), 0x04, 0x00, AID.size.toByte()) + AID + byteArrayOf(0x00)
    }
}
