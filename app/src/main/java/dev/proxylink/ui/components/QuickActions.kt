package dev.proxylink.ui.components

import dev.proxylink.R
import dev.proxylink.core.Compat

// the one line the compatibility state adds under the tiles; null when there is nothing to warn about. unequal versions with a common
// baseline add no note, the basic transfers work
fun compatNote(c: Compat): Int? = when (c) {
    Compat.PC_TOO_OLD -> R.string.compat_note_pc_old
    Compat.MOBILE_TOO_OLD -> R.string.compat_note_mobile_old
    else -> null
}
