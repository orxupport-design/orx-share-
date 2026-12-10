package com.orx.share.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.orx.share.R
import com.orx.share.ReceiveDirs

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        color = OrxCyan,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        modifier = Modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp),
    )
}

/** One selectable line with a check mark on the chosen one. */
@Composable
private fun ChoiceRow(label: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            modifier = Modifier.weight(1f),
            color = if (enabled) OrxText else OrxMuted,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
        if (selected) Icon(Icons.Rounded.Check, null, tint = OrxCyan, modifier = Modifier.size(20.dp))
    }
}

/** Full-screen settings: language, appearance, security, data and about. */
@Composable
fun SettingsDialog(
    language: String,
    onLanguage: (String) -> Unit,
    canChangeLanguage: Boolean,
    themeMode: String,
    onTheme: (String) -> Unit,
    vtOn: Boolean,
    onOpenVt: () -> Unit,
    historyCount: Int,
    onClearHistory: () -> Unit,
    versionName: String,
    onShowGuide: () -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = OrxBg, contentColor = OrxText) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, null) }
                    Text(
                        stringResource(R.string.settings_title),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }

                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                ) {
                    // ----- Language -----
                    SectionTitle(stringResource(R.string.settings_language))
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(OrxSurface)) {
                        listOf(
                            "system" to stringResource(R.string.lang_system),
                            "ar" to "العربية",
                            "en" to "English",
                            "fr" to "Français",
                            "es" to "Español",
                            "tr" to "Türkçe",
                        ).forEach { (code, name) ->
                            ChoiceRow(name, language == code, enabled = canChangeLanguage || language == code) {
                                if (code != language) onLanguage(code)
                            }
                        }
                    }
                    Text(
                        stringResource(
                            if (canChangeLanguage) R.string.settings_language_note else R.string.settings_language_busy
                        ),
                        color = OrxMuted,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                    )

                    // ----- Appearance -----
                    SectionTitle(stringResource(R.string.settings_theme))
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(OrxSurface)) {
                        listOf(
                            "system" to R.string.theme_system,
                            "light" to R.string.theme_light,
                            "dark" to R.string.theme_dark,
                        ).forEach { (mode, label) ->
                            ChoiceRow(stringResource(label), themeMode == mode) { onTheme(mode) }
                        }
                    }

                    // ----- Security -----
                    SectionTitle(stringResource(R.string.settings_security))
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(OrxSurface)) {
                        ChoiceRow(
                            stringResource(if (vtOn) R.string.settings_vt_on else R.string.settings_vt_off),
                            selected = false,
                            onClick = onOpenVt,
                        )
                    }

                    // ----- Data -----
                    SectionTitle(stringResource(R.string.settings_data))
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(OrxSurface)) {
                        ChoiceRow(
                            stringResource(R.string.settings_clear_history),
                            selected = false,
                            enabled = historyCount > 0,
                            onClick = onClearHistory,
                        )
                    }
                    Text(
                        stringResource(R.string.settings_folder, ReceiveDirs.root(ctx).absolutePath),
                        color = OrxMuted,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                    )

                    // ----- About -----
                    SectionTitle(stringResource(R.string.settings_about))
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(OrxSurface)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(stringResource(R.string.app_name), fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.app_version, versionName), color = OrxMuted, fontSize = 13.sp)
                        Text(stringResource(R.string.tagline), color = OrxMuted, fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(OrxSurface)) {
                        ChoiceRow(stringResource(R.string.settings_guide), selected = false, onClick = onShowGuide)
                    }
                    Spacer(Modifier.height(32.dp))
                }
            }
        }
    }
}
