package com.orx.share.ui

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.orx.share.ApkGroup
import com.orx.share.HistoryEntry
import com.orx.share.InstalledApp
import com.orx.share.NearbyManager
import com.orx.share.PickedFile
import com.orx.share.R
import com.orx.share.ScanReport
import com.orx.share.StorageInfo

private const val MAX_SHOWN_FILES = 20

@Composable
fun HomeScreen(
    state: NearbyManager.UiState,
    storage: StorageInfo,
    tab: Int,
    onTab: (Int) -> Unit,
    selectedCount: Int,
    onPickFiles: () -> Unit,
    pickedFiles: List<PickedFile>,
    onRemoveFile: (PickedFile) -> Unit,
    onClearFiles: () -> Unit,
    onScanFile: () -> Unit,
    apps: List<InstalledApp>,
    appsLoading: Boolean,
    selectedApps: Set<String>,
    onApplyApps: (Set<String>) -> Unit,
    vtKey: String,
    onSaveVtKey: (String) -> Unit,
    receivedApps: List<ApkGroup>,
    scanApp: suspend (ApkGroup) -> ScanReport,
    onInstallApp: (ApkGroup) -> Unit,
    onDeleteApp: (ApkGroup) -> Unit,
    onSend: () -> Unit,
    onReceive: () -> Unit,
    onStop: () -> Unit,
    onConnect: (NearbyManager.Peer) -> Unit,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    history: List<HistoryEntry>,
    onClearHistory: () -> Unit,
    language: String,
    onLanguage: (String) -> Unit,
    themeMode: String,
    onTheme: (String) -> Unit,
    onPcActivity: () -> Unit,
    onShowGuide: () -> Unit,
    onSendText: (String) -> Unit,
    onDismissText: () -> Unit,
) {
    val idle = state.phase == NearbyManager.Phase.IDLE
    val gradient = Brush.linearGradient(listOf(OrxCyan, OrxViolet))
    var showVt by remember { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }
    var showPc by remember { mutableStateOf(false) }
    var showTextDialog by remember { mutableStateOf(false) }
    var homeView by rememberSaveable { mutableIntStateOf(0) } // 0 = Send / Receive cards, 1 = choose what to send
    androidx.compose.runtime.LaunchedEffect(idle) { if (idle) homeView = 0 }
    val main = idle && homeView == 0
    var textDraft by remember { mutableStateOf("") }
    var section by rememberSaveable { mutableIntStateOf(0) } // 0 home, 1 received apps, 2 computer, 3 browser, 4 settings

    Column(
        Modifier
            .fillMaxSize()
            .orxBackdrop()
            .systemBarsPadding()
    ) {
    Box(Modifier.weight(1f).fillMaxWidth()) {
        if (section == 0 && homeView == 2) {
            LanScreen(onBack = { homeView = 0 })
        } else if (section == 0) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (main) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OrxLogo(size = 58.dp)
                    Column {
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = TextStyle(brush = gradient, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp),
                            )
                            Text(
                                text = stringResource(R.string.app_name_alt),
                                color = OrxCyan,
                                fontSize = 16.sp,
                                modifier = Modifier.padding(bottom = 4.dp),
                            )
                        }
                        Text(text = stringResource(R.string.tagline), color = OrxMuted, fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(22.dp))
                ActionCard(
                    title = stringResource(R.string.btn_send),
                    subtitle = stringResource(R.string.home_send_sub),
                    icon = Icons.Rounded.Upload,
                    tint = OrxViolet,
                    onClick = { homeView = 1 },
                )
                Spacer(Modifier.height(12.dp))
                ActionCard(
                    title = stringResource(R.string.btn_receive),
                    subtitle = stringResource(R.string.home_receive_sub),
                    icon = Icons.Rounded.Download,
                    tint = OrxCyan,
                    onClick = onReceive,
                )
                Spacer(Modifier.height(12.dp))
                ActionCard(
                    title = stringResource(R.string.lan_card_title),
                    subtitle = stringResource(R.string.lan_card_sub),
                    icon = Icons.Rounded.Bolt,
                    tint = OrxViolet,
                    onClick = { homeView = 2 },
                )
                Spacer(Modifier.height(18.dp))
                if (state.failed || state.done) {
                    StatusBlock(state, onRetry = onStop)
                    Spacer(Modifier.height(16.dp))
                }
                StorageCard(storage)
            } else if (idle) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { homeView = 0 }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = OrxText)
                    }
                    Text(stringResource(R.string.btn_send), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (!main) {
            if (idle) {
            Spacer(Modifier.height(16.dp))
            TabSwitch(tab = tab, onTab = onTab, enabled = idle)

            Spacer(Modifier.height(12.dp))
            if (tab == 0) {
                OutlinedButton(
                    onClick = onPickFiles,
                    enabled = idle,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Icon(Icons.Rounded.AttachFile, null)
                    Spacer(Modifier.size(8.dp))
                    Text(
                        stringResource(
                            if (pickedFiles.isEmpty()) R.string.btn_pick_files else R.string.btn_pick_more
                        )
                    )
                }
                if (pickedFiles.isNotEmpty()) {
                    val ctx = LocalContext.current
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(
                                R.string.files_summary,
                                pickedFiles.size,
                                Formatter.formatFileSize(ctx, pickedFiles.sumOf { it.size }),
                            ),
                            color = OrxMuted,
                            fontSize = 12.sp,
                        )
                        TextButton(onClick = onClearFiles, enabled = idle) {
                            Text(stringResource(R.string.btn_clear_all), fontSize = 12.sp, color = OrxMuted)
                        }
                    }
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .orxCard(16.dp)
                    ) {
                        pickedFiles.take(MAX_SHOWN_FILES).forEach { f ->
                            key(f.uri) {
                                Row(
                                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                                        Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                                        if (f.size > 0) {
                                            Text(
                                                Formatter.formatFileSize(ctx, f.size),
                                                color = OrxMuted,
                                                fontSize = 11.sp,
                                            )
                                        }
                                    }
                                    IconButton(onClick = { onRemoveFile(f) }, enabled = idle) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = stringResource(R.string.btn_remove),
                                            tint = OrxMuted,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                        if (pickedFiles.size > MAX_SHOWN_FILES) {
                            Text(
                                stringResource(R.string.files_more, pickedFiles.size - MAX_SHOWN_FILES),
                                color = OrxMuted,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }
            } else {
                OutlinedButton(
                    onClick = { showPicker = true },
                    enabled = idle,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Icon(Icons.Rounded.Apps, null)
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(R.string.btn_choose_apps))
                }
                val chosenApps = apps.filter { it.packageName in selectedApps }
                if (chosenApps.isNotEmpty()) {
                    val ctx = LocalContext.current
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .orxCard(16.dp)
                            .clickable(enabled = idle) { showPicker = true }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            chosenApps.take(6).forEach { AppIcon(it.packageName, Modifier.size(34.dp)) }
                        }
                        Text(
                            stringResource(
                                R.string.selected_summary,
                                chosenApps.size,
                                Formatter.formatFileSize(ctx, chosenApps.sumOf { it.size }),
                            ),
                            color = OrxMuted,
                            fontSize = 12.sp,
                        )
                    }
                }
            }

            }

            Spacer(Modifier.height(12.dp))
            if (idle) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = onSend,
                        enabled = selectedCount > 0,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (selectedCount > 0) {
                                    Brush.horizontalGradient(listOf(Color(0xFF2F80FF), Color(0xFF0A3FD8)))
                                } else {
                                    Brush.horizontalGradient(listOf(Color(0x261769E8), Color(0x261769E8)))
                                }
                            ),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.Transparent,
                            contentColor = Color.White,
                            disabledContainerColor = Color.Transparent,
                            disabledContentColor = OrxMuted,
                        ),
                    ) {
                        Icon(Icons.Rounded.Upload, null)
                        Spacer(Modifier.size(8.dp))
                        Text(stringResource(R.string.btn_send))
                    }
                }
            } else {
                OutlinedButton(
                    onClick = onStop,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Icon(Icons.Rounded.Stop, null)
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(R.string.btn_stop))
                }
            }

            }

            if (!main) {
                Spacer(Modifier.height(20.dp))
                StatusBlock(state, onRetry = onStop)
            }

            if (state.phase == NearbyManager.Phase.CONNECTED) {
                Spacer(Modifier.height(12.dp))
                androidx.compose.material3.OutlinedButton(
                    onClick = { textDraft = ""; showTextDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                ) { Text(stringResource(R.string.text_send)) }
            }

            if (state.phase == NearbyManager.Phase.DISCOVERING) {
                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(R.string.nearby_devices),
                    color = OrxMuted,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                if (state.peers.isEmpty()) {
                    Text(stringResource(R.string.no_devices), color = OrxMuted, fontSize = 13.sp)
                }
                state.peers.forEach { peer ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .orxCard(14.dp)
                            .clickable { onConnect(peer) }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.PhoneAndroid, null, tint = OrxCyan)
                        Spacer(Modifier.size(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(peer.name, fontWeight = FontWeight.Medium)
                            Text(stringResource(R.string.tap_to_connect), color = OrxMuted, fontSize = 12.sp)
                        }
                    }
                }
            }

            state.savedDir?.takeIf { !main }?.let {
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.received_in, it),
                    color = OrxMuted,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                )
            }

            if (main && history.isNotEmpty()) {
                val ctx = LocalContext.current
                Spacer(Modifier.height(20.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.history_title), color = OrxMuted)
                    TextButton(onClick = onClearHistory) {
                        Text(stringResource(R.string.history_clear), fontSize = 12.sp, color = OrxMuted)
                    }
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .orxCard(16.dp)
                ) {
                    history.take(10).forEach { h ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !h.sent && h.path.isNotEmpty()) {
                                    if (!openReceivedFile(ctx, h.path)) {
                                        android.widget.Toast.makeText(
                                            ctx, ctx.getString(R.string.open_failed), android.widget.Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                if (h.sent) Icons.Rounded.Upload else Icons.Rounded.Download,
                                contentDescription = stringResource(
                                    if (h.sent) R.string.history_sent else R.string.history_received
                                ),
                                tint = if (h.sent) OrxViolet else OrxCyan,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.size(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(h.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                                Text(
                                    Formatter.formatFileSize(ctx, h.size) + "  •  " +
                                        DateUtils.getRelativeTimeSpanString(h.time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS),
                                    color = OrxMuted,
                                    fontSize = 11.sp,
                                )
                            }
                        }
                    }
                }
            }
        }
        } else if (section == 1) {
            // ---------- Received apps ----------
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 20.dp),
            ) {
                Text(
                    stringResource(R.string.received_apps_title),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onScanFile,
                    enabled = idle,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Icon(Icons.Rounded.AttachFile, null)
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(R.string.btn_scan_file))
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = { showVt = true }) {
                        Icon(Icons.Rounded.Settings, null, Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(stringResource(R.string.vt_settings), fontSize = 12.sp)
                    }
                }
                if (receivedApps.isEmpty()) {
                    Text(
                        stringResource(R.string.received_empty),
                        color = OrxMuted,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
                receivedApps.forEach { group ->
                    key(group.id) {
                        ReceivedAppCard(
                            group = group,
                            rescanKey = vtKey,
                            busy = state.transferring,
                            scan = scanApp,
                            onInstall = { onInstallApp(group) },
                            onDelete = { onDeleteApp(group) },
                        )
                    }
                }
            }
        } else if (section == 2) {
            // ---------- Computer ----------
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(32.dp))
                Icon(Icons.Rounded.Computer, null, tint = OrxCyan, modifier = Modifier.size(72.dp))
                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(R.string.pc_title),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.pc_intro),
                    color = OrxMuted,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.pc_files_note),
                    color = OrxMuted,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(24.dp))
                Button(
                    onClick = { showPc = true },
                    enabled = idle,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = OrxViolet, contentColor = Color.White),
                ) { Text(stringResource(R.string.pc_start)) }
            }
        } else if (section == 3) {
            // ---------- Browser ----------
            BrowserSection()
        } else {
            // ---------- Settings (section 4) ----------
            val ctx = LocalContext.current
            SettingsContent(
                language = language,
                onLanguage = onLanguage,
                canChangeLanguage = idle,
                themeMode = themeMode,
                onTheme = onTheme,
                vtOn = vtKey.isNotBlank(),
                onOpenVt = { showVt = true },
                historyCount = history.size,
                onClearHistory = onClearHistory,
                versionName = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "" },
                onShowGuide = onShowGuide,
            )
        }
    }

    // ---------- Bottom navigation ----------
    NavigationBar(
        containerColor = OrxSurface,
        contentColor = OrxText,
        windowInsets = WindowInsets(0, 0, 0, 0),
    ) {
        val items = listOf(
            Icons.Rounded.Home to R.string.nav_home,
            Icons.Rounded.Android to R.string.nav_apps,
            Icons.Rounded.Computer to R.string.nav_computer,
            Icons.Rounded.Public to R.string.nav_browser,
            Icons.Rounded.Settings to R.string.settings_title,
        )
        items.forEachIndexed { index, (icon, label) ->
            NavigationBarItem(
                selected = section == index,
                onClick = { section = index },
                icon = {
                    if (index == 1 && receivedApps.isNotEmpty()) {
                        BadgedBox(badge = { Badge { Text(receivedApps.size.toString()) } }) {
                            Icon(icon, contentDescription = null)
                        }
                    } else {
                        Icon(icon, contentDescription = null)
                    }
                },
                label = { Text(stringResource(label), fontSize = 11.sp, maxLines = 1) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = Color.White,
                    selectedTextColor = OrxCyan,
                    indicatorColor = OrxViolet,
                    unselectedIconColor = OrxMuted,
                    unselectedTextColor = OrxMuted,
                ),
            )
        }
    }
    }

    if (showTextDialog) {
        AlertDialog(
            onDismissRequest = { showTextDialog = false },
            title = { Text(stringResource(R.string.text_send_title)) },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = textDraft,
                    onValueChange = { textDraft = it.take(8000) },
                    placeholder = { Text(stringResource(R.string.text_hint)) },
                    minLines = 3,
                    maxLines = 6,
                )
            },
            confirmButton = {
                TextButton(
                    enabled = textDraft.isNotBlank(),
                    onClick = { onSendText(textDraft); showTextDialog = false },
                ) { Text(stringResource(R.string.text_send_btn)) }
            },
            dismissButton = {
                TextButton(onClick = { showTextDialog = false }) { Text(stringResource(R.string.text_close)) }
            },
        )
    }
    state.receivedText?.let { received ->
        val ctxT = LocalContext.current
        AlertDialog(
            onDismissRequest = onDismissText,
            title = { Text(stringResource(R.string.text_received_title)) },
            text = {
                androidx.compose.foundation.text.selection.SelectionContainer {
                    Text(received, modifier = Modifier.verticalScroll(rememberScrollState()))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val cm = ctxT.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("JISR", received))
                    android.widget.Toast.makeText(ctxT, ctxT.getString(R.string.text_copied), android.widget.Toast.LENGTH_SHORT).show()
                    onDismissText()
                }) { Text(stringResource(R.string.text_copy)) }
            },
            dismissButton = {
                TextButton(onClick = onDismissText) { Text(stringResource(R.string.text_close)) }
            },
        )
    }

    if (showPc) {
        PcShareDialog(
            files = pickedFiles,
            onActivity = onPcActivity,
            onDismiss = { showPc = false },
        )
    }

    if (showPicker) {
        AppPickerDialog(
            apps = apps,
            loading = appsLoading,
            initial = selectedApps,
            onApply = {
                onApplyApps(it)
                showPicker = false
            },
            onDismiss = { showPicker = false },
        )
    }

    if (showVt) {
        VtKeyDialog(
            current = vtKey,
            onSave = {
                onSaveVtKey(it)
                showVt = false
            },
            onDismiss = { showVt = false },
        )
    }

    state.pending?.let { p ->
        AlertDialog(
            onDismissRequest = onReject,
            title = { Text(stringResource(R.string.verify_title)) },
            text = {
                Column {
                    Text(p.name, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.verify_body, p.digits))
                }
            },
            confirmButton = {
                TextButton(onClick = onAccept) { Text(stringResource(R.string.btn_accept)) }
            },
            dismissButton = {
                TextButton(onClick = onReject) { Text(stringResource(R.string.btn_reject)) }
            },
        )
    }
}

/** Switch between sharing files and sharing apps. */
@Composable
private fun ActionCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .orxCard(22.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = OrxMuted, fontSize = 13.sp)
        }
        Box(
            Modifier.size(62.dp).clip(RoundedCornerShape(18.dp)).background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(32.dp))
        }
    }
}

@Composable
private fun TabSwitch(tab: Int, onTab: (Int) -> Unit, enabled: Boolean) {
    Row(
        Modifier
            .fillMaxWidth()
            .orxCard(14.dp)
            .padding(4.dp)
    ) {
        listOf(R.string.tab_files, R.string.tab_apps).forEachIndexed { index, label ->
            val selected = tab == index
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) OrxViolet else Color.Transparent)
                    .clickable(enabled = enabled) { onTab(index) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        if (index == 0) Icons.Rounded.Folder else Icons.Rounded.Apps,
                        null,
                        tint = if (selected) Color.White else OrxMuted,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        stringResource(label),
                        fontWeight = FontWeight.Medium,
                        color = if (selected) Color.White else OrxMuted,
                    )
                }
            }
        }
    }
}

@Composable
private fun StorageCard(storage: StorageInfo) {
    val ctx = LocalContext.current
    fun fmt(b: Long) = Formatter.formatFileSize(ctx, b)
    Column(
        Modifier
            .fillMaxWidth()
            .orxCard(20.dp)
            .padding(18.dp)
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(
            Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Brush.linearGradient(listOf(Color(0xFFDCEBFF), Color(0xFFD3F6DC)))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Storage, null, tint = OrxViolet, modifier = Modifier.size(30.dp))
        }
        Column {
        Text(stringResource(R.string.storage_title), color = OrxMuted, fontSize = 13.sp)
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                stringResource(R.string.storage_free, fmt(storage.free)),
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = OrxCyan,
            )
            Spacer(Modifier.size(8.dp))
            Text(
                stringResource(R.string.storage_total, fmt(storage.total)),
                color = OrxMuted,
                modifier = Modifier.padding(bottom = 3.dp),
            )
        }
        }
      }
        Spacer(Modifier.height(12.dp))
        LinearProgressIndicator(
            progress = { storage.usedFraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = OrxViolet,
            trackColor = OrxBg,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(R.string.storage_used, fmt(storage.used)),
            color = OrxMuted,
            fontSize = 12.sp,
        )
    }
}

@Composable
private fun StatusBlock(state: NearbyManager.UiState, onRetry: () -> Unit = {}) {
    val text = when {
        state.failed -> stringResource(R.string.status_failed)
        state.done -> stringResource(R.string.status_done)
        state.transferring && state.sending -> stringResource(R.string.status_sending, state.progress)
        state.transferring -> stringResource(R.string.status_receiving, state.progress)
        state.phase == NearbyManager.Phase.CONNECTED ->
            stringResource(R.string.status_connected, state.connectedName ?: "")
        state.phase == NearbyManager.Phase.CONNECTING -> stringResource(R.string.status_connecting)
        state.phase == NearbyManager.Phase.ADVERTISING -> stringResource(R.string.status_advertising)
        state.phase == NearbyManager.Phase.DISCOVERING -> stringResource(R.string.status_discovering)
        else -> stringResource(R.string.status_idle)
    }
    val failedCard = if (state.failed) {
        Modifier.clip(RoundedCornerShape(18.dp)).background(Color(0xFFFDE9E7)).padding(14.dp)
    } else {
        Modifier
    }
    Column(Modifier.fillMaxWidth().then(failedCard), horizontalAlignment = Alignment.CenterHorizontally) {
        if (state.transferring) {
            Box(Modifier.size(190.dp), contentAlignment = Alignment.Center) {
                androidx.compose.material3.CircularProgressIndicator(
                    progress = { state.progress / 100f },
                    modifier = Modifier.fillMaxSize(),
                    color = OrxViolet,
                    strokeWidth = 14.dp,
                    trackColor = OrxViolet.copy(alpha = 0.15f),
                )
                Text("${state.progress}%", fontSize = 40.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(16.dp))
        }
        if (state.failed) {
            Icon(Icons.Rounded.ErrorOutline, null, tint = Color(0xFFD32F2F), modifier = Modifier.size(30.dp))
            Spacer(Modifier.height(4.dp))
        }
        Text(text, fontWeight = FontWeight.Medium, color = if (state.failed) Color(0xFF7A1A14) else OrxText)
        state.error?.let {
            Spacer(Modifier.height(6.dp))
            Text(it, color = if (state.failed) Color(0xFF8A4A45) else OrxMuted, fontSize = 12.sp, textAlign = TextAlign.Center)
            val hint = when {
                "RADIO_ERROR" in it || "BLUETOOTH_ERROR" in it -> R.string.err_hint_radio
                "MISSING_PERMISSION" in it -> R.string.err_hint_perm
                "ENDPOINT_IO_ERROR" in it || "NOT_CONNECTED" in it || "ENDPOINT_UNKNOWN" in it -> R.string.err_hint_lost
                "REJECTED" in it -> R.string.err_hint_rejected
                else -> null
            }
            if (state.failed) {
                androidx.compose.material3.TextButton(onClick = onRetry) {
                    Icon(Icons.Rounded.Refresh, null, tint = Color(0xFFB3261E), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(stringResource(R.string.btn_retry), color = Color(0xFFB3261E))
                }
            }
            if (hint != null) {
                Spacer(Modifier.height(8.dp))
                Text(stringResource(hint), color = if (state.failed) Color(0xFF5A1A14) else OrxText, fontSize = 13.sp, textAlign = TextAlign.Center)
            }
        }
        if (state.transferring && state.speedBps > 0) {
            val ctx = LocalContext.current
            Spacer(Modifier.height(6.dp))
            val speed = Formatter.formatFileSize(ctx, state.speedBps)
            Text(
                if (state.etaSec >= 0) {
                    stringResource(R.string.status_speed_eta, speed, DateUtils.formatElapsedTime(state.etaSec))
                } else {
                    stringResource(R.string.status_speed, speed)
                },
                color = OrxMuted,
                fontSize = 12.sp,
            )
        }
    }
}


/** A thin line, a small eight-point star, a thin line: a quiet Arabic-style divider. */
@Composable
private fun OrnamentDivider() {
    Row(
        Modifier.fillMaxWidth(0.55f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.weight(1f).height(1.dp).background(OrxMuted.copy(alpha = 0.35f)))
        Icon(Icons.Rounded.Bolt, null, tint = OrxCyan, modifier = Modifier.size(18.dp))
        Box(Modifier.weight(1f).height(1.dp).background(OrxMuted.copy(alpha = 0.35f)))
    }
}

/** Opens a received file with whatever app on the phone can show it. Returns false if it can't. */
private fun openReceivedFile(ctx: android.content.Context, path: String): Boolean =
    try {
        val f = java.io.File(path)
        if (!f.exists()) {
            false
        } else {
            val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
            val ext = f.extension.lowercase()
            val mime = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
            val i = android.content.Intent(android.content.Intent.ACTION_VIEW)
                .setDataAndType(uri, mime)
                .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            ctx.startActivity(i)
            true
        }
    } catch (e: Exception) {
        false
    }
