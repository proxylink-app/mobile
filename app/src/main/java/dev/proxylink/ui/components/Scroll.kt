package dev.proxylink.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier

// the height of the bottom navigation bar that lies OVER the screens (the screens scroll under the glass bar); a scrolling screen leaves
// this much room at its end so the last item can be reached. 0 where there is no bar (dialogs, screens without it)
val LocalBottomBarInset = compositionLocalOf { 0.dp }

@Composable
fun Modifier.verticalScrollCompat(): Modifier = this.verticalScroll(rememberScrollState()).padding(bottom = LocalBottomBarInset.current)

@Composable
fun Modifier.horizontalScrollCompat(): Modifier = this.horizontalScroll(rememberScrollState())
