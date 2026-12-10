package dev.proxylink.ui.screens

import android.app.LocaleManager
import android.os.LocaleList
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.proxylink.R
import dev.proxylink.ui.components.DropdownRow
import dev.proxylink.ui.components.Panel
import dev.proxylink.ui.components.SubScreen

// language of the app: follow the system, cestina or english. it is the system "app language" setting (android 13+, the same one the
// system settings show), so the choice survives a restart and is the same in both places. the screen is recreated by the system
@Composable
fun LanguageSection(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val manager = remember { ctx.getSystemService(LocaleManager::class.java) }
    fun current(): String = manager.applicationLocales.takeIf { !it.isEmpty }?.get(0)?.language ?: ""
    var selected by remember { mutableStateOf(current()) }
    // the system itself may change the choice (system settings); the screen starts from what is set now
    SubScreen(stringResource(R.string.title_language), onBack) {
        Panel {
            val tags = listOf("", "cs", "en")
            DropdownRow(
                stringResource(R.string.title_language),
                // the names of the languages are written in their own language and not translated
                listOf(stringResource(R.string.language_system), "Čeština", "English"),
                tags.indexOf(selected).coerceAtLeast(0),
                onSelect = { i ->
                    val tag = tags[i]
                    selected = tag
                    manager.applicationLocales = if (tag.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
                },
            )
        }
    }
}
