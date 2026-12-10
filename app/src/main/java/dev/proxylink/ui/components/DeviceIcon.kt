package dev.proxylink.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.proxylink.R
import dev.proxylink.core.DeviceKind

// one set of vector icons for phone, tablet and pc (sources: design/icons/*.svg), colored by the theme in use
@Composable
fun DeviceIcon(kind: DeviceKind, modifier: Modifier = Modifier, size: Dp = 24.dp, tint: Color = MaterialTheme.colorScheme.primary) {
    Icon(
        painterResource(
            when (kind) {
                DeviceKind.PHONE -> R.drawable.ic_device_phone
                DeviceKind.TABLET -> R.drawable.ic_device_tablet
                DeviceKind.PC -> R.drawable.ic_device_pc
            },
        ),
        contentDescription = null, tint = tint, modifier = modifier.size(size),
    )
}
