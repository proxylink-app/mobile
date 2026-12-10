package dev.proxylink.core

import android.content.Context

// what kind of device something is. the local android device is told apart by its screen (the usual android rule: the smallest side of
// 600 dp or more is a tablet). the other side is never guessed from a screen: the pc is the pc the app is connected to, and a device
// seen through the pc has no announced type today, so it is shown as a phone-like device. when a phone announces "dev" in its hello
// (this app does since 2.2.3; the pc ignores the field), that value is taken as it is
enum class DeviceKind(val key: String) {
    PHONE("phone"), TABLET("tablet"), PC("pc");

    companion object {
        fun local(ctx: Context): DeviceKind =
            if (ctx.resources.configuration.smallestScreenWidthDp >= 600) TABLET else PHONE

        fun from(key: String?): DeviceKind? = entries.firstOrNull { it.key == key }
    }
}
