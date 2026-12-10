package dev.proxylink.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.proxylink.R
import dev.proxylink.core.AppVersion
import dev.proxylink.core.AuthPurpose
import dev.proxylink.core.Biometrics
import dev.proxylink.ui.components.CategoryCard
import dev.proxylink.ui.components.ScreenHeader
import dev.proxylink.ui.components.verticalScrollCompat
import dev.proxylink.ui.theme.PaletteStore
import dev.proxylink.ui.theme.ProxyTokens

// top level (v3): four equal category cards, each opens one page: functions, appearance, security, about. the pages that were listed here before
// (language, notifications, connection, phones, music, screen) are reached from the page of the functions
@Composable
fun SettingsScreen(onOpen: (String) -> Unit) {
    val secured = AuthPurpose.entries.any { Biometrics.required(it) }
    Column(
        Modifier.fillMaxSize().verticalScrollCompat().padding(horizontal = ProxyTokens.screenMargin, vertical = ProxyTokens.gap),
        verticalArrangement = Arrangement.spacedBy(ProxyTokens.section),
    ) {
        ScreenHeader(stringResource(R.string.settings))
        CategoryCard(R.drawable.ic_features, stringResource(R.string.title_features), stringResource(R.string.settings_sum_features)) { onOpen("features") }
        CategoryCard(R.drawable.ic_appearance, stringResource(R.string.title_appearance), when (PaletteStore.current.name) { "brand" -> stringResource(R.string.set_theme_brand); "mono" -> stringResource(R.string.set_theme_mono); else -> PaletteStore.current.label }) { onOpen("appearance") }
        CategoryCard(
            R.drawable.ic_security, stringResource(R.string.title_privacy),
            stringResource(if (secured) R.string.tile_security_on else R.string.tile_security_off),
        ) { onOpen("privacy") }
        CategoryCard(R.drawable.ic_about, stringResource(R.string.title_about), stringResource(R.string.about_version, AppVersion.DISPLAY)) { onOpen("about") }
    }
}
