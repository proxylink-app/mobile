package dev.proxylink.core

import android.content.Context
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class KnownDevice(val id: String, val name: String, val lastConnected: Long)

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("proxylink", Context.MODE_PRIVATE)

    init { migrate() }

    // brings values stored by older versions to the current layout. nothing is deleted, old keys stay (a downgrade keeps working)
    private fun migrate() {
        if (sp.getInt("schema", 1) >= SCHEMA) return
        val e = sp.edit()
        var theme: String? = null   // the theme chosen by an earlier step of this same pass (the editor is not applied yet)
        // 1 -> 2: clipboard send / receive get their own stored value (they followed the old "autosync" switch),
        // users who already kept the clipboard history keep it without the new limits, an unknown image quality goes back to original
        val auto = sp.getBoolean("autosync", true)
        if (!sp.contains("clipsend")) e.putBoolean("clipsend", auto)
        if (!sp.contains("cliprecv")) e.putBoolean("cliprecv", auto)
        if (sp.getBoolean("cliphist", false)) { e.putInt("clipmax", 0); e.putInt("clipdays", 0) }
        if (sp.getString("imgq", null) !in listOf<String?>(null, "original", "high", "economy")) e.remove("imgq")
        // 2 -> 3: only two built-in themes remain (brand, navyOrange) and dark / light / system is its own setting. the old theme is
        // moved to the nearest remaining one and the mode follows whether the old theme was light (system colors -> brand, system). old keys ("palette", "dynamic") stay
        if (!sp.contains("theme")) {
            val old = sp.getString("palette", null) ?: "brand"
            theme = LEGACY_THEME[old] ?: "brand"
            e.putString("theme", theme)
            // system colors (material you) followed the system light / dark setting, so they become brand + "system"
            val system = sp.getBoolean("dynamic", false)
            e.putString("thememode", if (system) "system" else if (old in LEGACY_LIGHT) "light" else "dark")
        }
        // 3 -> 4 (redesign 3.0.0): the built-in themes are brand and mono. brand stays; ocel (the gray-blue accent) becomes mono; navyOrange, granat
        // and jantar become brand; an imported theme keeps its name. the mode (thememode) is kept. the choices that no longer exist (font, mono font, text size,
        // density, element size, corner style) go back to their defaults so the new look is not bent by them; old keys of earlier schemas stay
        if (sp.getInt("schema", 1) < 4) {
            // the default of the automatic acceptance is off now; whoever already used the app and never touched it keeps the old default (on)
            if (sp.all.isNotEmpty() && !sp.contains("autoaccept")) e.putBoolean("autoaccept", true)
            if (sp.all.isNotEmpty()) e.putBoolean("look_notice", true)   // an existing user sees the short notice once
            val cur = theme ?: sp.getString("theme", null) ?: "brand"
            e.putString("theme", THEME_V4[cur] ?: cur)   // an imported theme keeps its name (resolve falls back to brand if it is gone)
            e.remove("font").remove("monofont").remove("textscale").remove("uidensity").remove("elemsize").remove("shape")
        }
        e.putInt("schema", SCHEMA).apply()
    }

    val id: String = sp.getString("id", null)
        ?: UUID.randomUUID().toString().also { sp.edit().putString("id", it).apply() }

    var name: String
        get() = sp.getString("name", null) ?: Build.MODEL
        set(v) = sp.edit().putString("name", v).apply()

    // appearance: the built-in theme (brand or mono) and its mode (system, light or dark), chosen separately
    var palette: String
        get() = sp.getString("theme", null) ?: "brand"
        set(v) = sp.edit().putString("theme", v).apply()

    // verification (BiometricPrompt: biometrics with the screen lock as the backup) before sensitive actions. the prompt only checks
    // that the person holding the unlocked phone is its owner; nothing biometric is read or stored by the app
    var authSend: Boolean                       // before sending something (buttons, share sheet, widgets, nfc)
        get() = sp.getBoolean("auth_send", false)
        set(v) = sp.edit().putBoolean("auth_send", v).apply()

    var authReceiveUnknown: Boolean             // before accepting something from a sender that is not the paired pc
        get() = sp.getBoolean("auth_recv_unknown", true)
        set(v) = sp.edit().putBoolean("auth_recv_unknown", v).apply()

    var authSecurity: Boolean                   // before changing security: forgetting devices, these options, automatic accepting
        get() = sp.getBoolean("auth_security", true)
        set(v) = sp.edit().putBoolean("auth_security", v).apply()

    // the background and the glass effect (ui/theme/Effects.kt)
    var bgType: String
        get() = sp.getString("bg_type", null) ?: "gradient"
        set(v) = sp.edit().putString("bg_type", v).apply()

    var bgColors: String
        get() = sp.getString("bg_colors", null) ?: "theme"
        set(v) = sp.edit().putString("bg_colors", v).apply()

    var bgIntensity: Int
        get() = sp.getInt("bg_intensity", 1)
        set(v) = sp.edit().putInt("bg_intensity", v).apply()

    var bgAnimate: Boolean
        get() = sp.getBoolean("bg_animate", false)
        set(v) = sp.edit().putBoolean("bg_animate", v).apply()

    var glassQuality: String
        get() = sp.getString("glass_quality", null) ?: "auto"
        set(v) = sp.edit().putString("glass_quality", v).apply()

    // safe preferences that a layout file may set (and the app exports): the screen the app opens on, brief status lines
    var startScreen: String
        get() = sp.getString("start_screen", null) ?: "dashboard"
        set(v) = sp.edit().putString("start_screen", v).apply()

    var briefStatus: Boolean
        get() = sp.getBoolean("brief_status", true)
        set(v) = sp.edit().putBoolean("brief_status", v).apply()

    // the dashboard tiles: order, sizes, visibility as json (see core/DashboardLayout.kt); empty = the default layout
    var dashboardLayout: String
        get() = sp.getString("dashboard_layout", null) ?: ""
        set(v) = sp.edit().putString("dashboard_layout", v).apply()

    // the phones and tablets paired for the direct link, as the text kept by core/PhonePeers.kt (empty = none)
    var phonePeers: String
        get() = sp.getString("phonepeers", null) ?: ""
        set(v) = sp.edit().putString("phonepeers", v).apply()

    // themes imported from a json file (see ui/theme/CustomThemes.kt), as a json array. the selected one is stored in "theme" as "custom:<id>"
    var customThemes: String
        get() = sp.getString("customthemes", null) ?: "[]"
        set(v) = sp.edit().putString("customthemes", v).apply()

    var themeMode: String
        get() = sp.getString("thememode", null) ?: "dark"
        set(v) = sp.edit().putString("thememode", v).apply()

    // the dashboard panel with the quick actions (file, photo, clipboard); the actions stay in the share tab and the widgets
    var quickPanel: Boolean
        get() = sp.getBoolean("quickpanel", true)
        set(v) = sp.edit().putBoolean("quickpanel", v).apply()

    // the accent of the black-and-white theme: none (default), by state, or one chosen color (see AccentStore); only used with the mono theme
    var accentMode: String
        get() = sp.getString("accent_mode", null) ?: "none"
        set(v) = sp.edit().putString("accent_mode", v).apply()

    var accentColor: String
        get() = sp.getString("accent_color", null) ?: "green"
        set(v) = sp.edit().putString("accent_color", v).apply()

    // true = launcher icon follows the selected palette (colored), false = original brand icon
    var paletteIcon: Boolean
        get() = sp.getBoolean("paletteicon", false)
        set(v) = sp.edit().putBoolean("paletteicon", v).apply()

    // main ui font: default, inter, plex, atkinson or system (see ui/theme/Type.kt)
    var font: String
        get() = sp.getString("font", null) ?: "default"
        set(v) = sp.edit().putString("font", v).apply()

    // corner style of the whole ui: square, default or round (see ui/theme/Shape.kt)
    var shape: String
        get() = sp.getString("shape", null) ?: "default"
        set(v) = sp.edit().putString("shape", v).apply()

    // notifications show a generic text on the lock screen. the system lock screen setting can still allow full content
    var notifHideContent: Boolean
        get() = sp.getBoolean("notifhide", true)
        set(v) = sp.edit().putBoolean("notifhide", v).apply()

    // visual preferences (reset by "restore default look"): text size in percent, density, element size, monospace font
    var textScale: Int
        get() = sp.getInt("textscale", 100)
        set(v) = sp.edit().putInt("textscale", v).apply()
    var uiDensity: String
        get() = sp.getString("uidensity", null) ?: "default"
        set(v) = sp.edit().putString("uidensity", v).apply()
    var elementSize: String
        get() = sp.getString("elemsize", null) ?: "default"
        set(v) = sp.edit().putString("elemsize", v).apply()
    var monoFont: String
        get() = sp.getString("monofont", null) ?: "bundled"
        set(v) = sp.edit().putString("monofont", v).apply()

    // quality of images sent with "send image": original, high or economy. files are always sent as they are
    var imageQuality: String
        get() = sp.getString("imgq", "original") ?: "original"
        set(v) = sp.edit().putString("imgq", v).apply()

    // the clipboard feature as a whole. off = no automatic sync, no send button anywhere, nothing recorded; stored data stays
    var clipEnabled: Boolean
        get() = sp.getBoolean("clipon", true)
        set(v) = sp.edit().putBoolean("clipon", v).apply()

    // clipboard. send and receive are separate; the old single "autosync" value is the default for both
    var clipSend: Boolean
        get() = sp.getBoolean("clipsend", sp.getBoolean("autosync", true))
        set(v) = sp.edit().putBoolean("clipsend", v).apply()

    var clipReceive: Boolean
        get() = sp.getBoolean("cliprecv", sp.getBoolean("autosync", true))
        set(v) = sp.edit().putBoolean("cliprecv", v).apply()

    // automatic clipboard sync is paused until this time (epoch ms), Long.MAX_VALUE = until the user resumes, 0 = not paused
    var clipPausedUntil: Long
        get() = sp.getLong("clippause", 0L)
        set(v) = sp.edit().putLong("clippause", v).apply()

    // clipboard text in the history, off by default
    var clipHistory: Boolean
        get() = sp.getBoolean("cliphist", false)
        set(v) = sp.edit().putBoolean("cliphist", v).apply()

    // limits of the clipboard history: newest N items (0 = no limit) and days to keep them (0 = keep). files are not affected
    var clipHistoryMax: Int
        get() = sp.getInt("clipmax", 100)
        set(v) = sp.edit().putInt("clipmax", v).apply()

    var clipHistoryDays: Int
        get() = sp.getInt("clipdays", 30)
        set(v) = sp.edit().putInt("clipdays", v).apply()

    // open a received file right away while the app is on screen (off by default)
    var openAfterReceive: Boolean
        get() = sp.getBoolean("openrecv", false)
        set(v) = sp.edit().putBoolean("openrecv", v).apply()

    // with "accept automatically" on, files bigger than this many MB still ask first (0 = no limit)
    var autoAcceptMaxMb: Int
        get() = sp.getInt("acceptmax", 0)
        set(v) = sp.edit().putInt("acceptmax", v).apply()

    // true = accept requests from the paired pc without asking
    // v3.0.0: the one-time notice "the look was changed" for users who had the app before (set by the migration, cleared by the Close button)
    var lookNoticePending: Boolean
        get() = sp.getBoolean("look_notice", false)
        set(v) = sp.edit().putBoolean("look_notice", v).apply()

    // the reception from devices nearby (docs/nearby.md, point 3): off until the person switches it on
    var nearbyReceive: Boolean
        get() = sp.getBoolean("nearbyrx", false)
        set(v) = sp.edit().putBoolean("nearbyrx", v).apply()

    var autoAccept: Boolean
        get() = sp.getBoolean("autoaccept", false)
        set(v) = sp.edit().putBoolean("autoaccept", v).apply()

    // the user disconnected on purpose: no auto connect, also after the app or the phone restarts, until they connect again
    var userDisconnected: Boolean
        get() = sp.getBoolean("userdisc", false)
        set(v) = sp.edit().putBoolean("userdisc", v).apply()

    // with a preferred device auto connect and the tile go to it, other paired devices connect manually
    var preferredId: String?
        get() = sp.getString("preferred", null)
        set(v) = sp.edit().apply { if (v == null) remove("preferred") else putString("preferred", v) }.apply()

    // true = connect to a paired device as soon as it is in range
    var autoConnect: Boolean
        get() = sp.getBoolean("autoconnect", true)
        set(v) = sp.edit().putBoolean("autoconnect", v).apply()

    // the music control of the pc (Settings > Functions > Music on the pc): on by default since 3.0.0 at the request of the author (the system player
    // shows only while something plays on the pc and the link is up); a phone where the user already chose keeps its choice
    var musicControl: Boolean
        get() = sp.getBoolean("musicctl", true)
        set(v) = sp.edit().putBoolean("musicctl", v).apply()

    // the explicit permission to play the sound of the pc in this phone (Settings > Music on the pc): off until the user turns it on
    var audioStream: Boolean
        get() = sp.getBoolean("audiostream", false)
        set(v) = sp.edit().putBoolean("audiostream", v).apply()

    // frames per second of a shared screen: 15 or 30 (30 by default)
    var screenFps: Int
        get() = sp.getInt("screenfps", 30).let { if (it == 15) 15 else 30 }
        set(v) = sp.edit().putInt("screenfps", if (v == 15) 15 else 30).apply()

    var startOnBoot: Boolean
        get() = sp.getBoolean("boot", true)
        set(v) = sp.edit().putBoolean("boot", v).apply()

    var haptics: Boolean
        get() = sp.getBoolean("haptics", true)
        set(v) = sp.edit().putBoolean("haptics", v).apply()

    // v3: the share tab is in the navigation (settings > functions switches it)
    var shareEnabled: Boolean
        get() = sp.getBoolean("share_enabled", true)
        set(v) = sp.edit().putBoolean("share_enabled", v).apply()

    // pinned sha-256 fingerprint of the pc certificate
    fun pin(peerId: String): String? = sp.getString("p_$peerId", null)
    fun setPin(peerId: String, fp: String) = sp.edit().putString("p_$peerId", fp).apply()

    fun secret(peerId: String): String? = sp.getString("s_$peerId", null)
    fun setSecret(peerId: String, s: String) = sp.edit().putString("s_$peerId", s).apply()

    // paired devices the phone remembers
    fun knownDevices(): List<KnownDevice> {
        val arr = runCatching { JSONArray(sp.getString("known", "[]")) }.getOrDefault(JSONArray())
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            KnownDevice(o.getString("id"), o.getString("name"), o.optLong("last"))
        }
    }

    companion object {
        const val SCHEMA = 4

        // the ten earlier themes -> nearest of the two built-in ones (green / teal -> brand, blue / orange / violet / sand -> navyOrange)
        private val LEGACY_THEME = mapOf(
            "brand" to "brand", "forest" to "brand", "ocean" to "brand", "brandLight" to "brand", "mint" to "brand",
            "navyOrange" to "navyOrange", "graphite" to "navyOrange", "plum" to "navyOrange", "paper" to "navyOrange", "sand" to "navyOrange",
        )
        private val LEGACY_LIGHT = setOf("paper", "brandLight", "sand", "mint")
        private val THEME_V4 = mapOf("navyOrange" to "brand", "granat" to "brand", "jantar" to "brand", "ocel" to "mono")
    }

    fun remember(id: String, name: String) {
        val list = knownDevices().filter { it.id != id } + KnownDevice(id, name, System.currentTimeMillis())
        saveKnown(list)
    }

    // forget = remove the secret, the pin and the entry, only paired devices are listed
    fun forget(id: String) {
        saveKnown(knownDevices().filter { it.id != id })
        sp.edit().remove("s_$id").remove("p_$id").apply()
    }

    private fun saveKnown(list: List<KnownDevice>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("id", it.id).put("name", it.name).put("last", it.lastConnected)) }
        sp.edit().putString("known", arr.toString()).apply()
    }
}
