package com.orx.share.ui

import android.text.format.Formatter
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import android.util.LruCache
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.orx.share.BatteryUse
import com.orx.share.CompatCollector
import com.orx.share.CompatReport
import com.orx.share.Note
import com.orx.share.Reason
import com.orx.share.Verdict
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.orx.share.ApkGroup
import com.orx.share.Finding
import com.orx.share.InstalledApp
import com.orx.share.R
import com.orx.share.Risk
import com.orx.share.ScanReport
import com.orx.share.VtStatus

private val OrxDanger = Color(0xFFFF5252)
private val OrxWarn = Color(0xFFFFB300)
private val OrxOrange = Color(0xFFFF8A3D)
private val OrxGood = Color(0xFF3DDC84)

private object AppIconCache {
    val cache = LruCache<String, ImageBitmap>(160)
}

/** Icon of an installed app. Loaded off the main thread and cached, so long lists scroll smoothly. */
@Composable
fun AppIcon(packageName: String, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val bmp by produceState<ImageBitmap?>(AppIconCache.cache.get(packageName), packageName) {
        if (value == null) {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.packageManager.getApplicationIcon(packageName).toBitmap(96, 96).asImageBitmap()
                }.getOrNull()
            }
            if (loaded != null) AppIconCache.cache.put(packageName, loaded)
            value = loaded
        }
    }
    val b = bmp
    if (b != null) {
        Image(bitmap = b, contentDescription = null, modifier = modifier)
    } else {
        Icon(Icons.Rounded.Android, contentDescription = null, tint = OrxCyan, modifier = modifier)
    }
}

@Composable
private fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) OrxViolet else OrxSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = if (selected) Color.White else OrxMuted,
        )
    }
}

@Composable
private fun CheckCircle(checked: Boolean) {
    Box(
        Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(if (checked) OrxCyan else Color.Transparent)
            .border(2.dp, if (checked) OrxCyan else OrxMuted, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Icon(Icons.Rounded.Check, null, tint = OrxBg, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun AppRow(app: InstalledApp, checked: Boolean, onClick: () -> Unit) {
    val ctx = LocalContext.current
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(app.packageName, Modifier.size(44.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(app.label, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Formatter.formatFileSize(ctx, app.size), color = OrxMuted, fontSize = 12.sp)
                if (app.isGame) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.tag_game),
                        color = OrxCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        CheckCircle(checked)
    }
}

/**
 * Full-screen list of my installed apps: search, filters (all / games / selected), sort by name or size,
 * tap anywhere on a row to select it. Nothing changes until "Done".
 */
@Composable
fun AppPickerDialog(
    apps: List<InstalledApp>,
    loading: Boolean,
    initial: Set<String>,
    onApply: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    var chosen by remember { mutableStateOf(initial) }
    var query by remember { mutableStateOf("") }
    var chip by remember { mutableIntStateOf(0) } // 0 = all, 1 = games, 2 = selected
    var bySize by remember { mutableStateOf(false) }

    val shown = remember(apps, query, chip, bySize, if (chip == 2) chosen else null) {
        val q = query.trim().lowercase()
        apps.asSequence()
            .filter { q.isEmpty() || it.labelLower.contains(q) }
            .filter {
                when (chip) {
                    1 -> it.isGame
                    2 -> it.packageName in chosen
                    else -> true
                }
            }
            .toList()
            .let { list -> if (bySize) list.sortedByDescending { it.size } else list }
    }
    val chosenSize = remember(apps, chosen) { apps.filter { it.packageName in chosen }.sumOf { it.size } }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = OrxBg, contentColor = OrxText) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, null) }
                    Text(
                        stringResource(R.string.picker_title),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { chosen = chosen + shown.map { it.packageName } }) {
                        Text(stringResource(R.string.picker_select_all), fontSize = 13.sp)
                    }
                    TextButton(onClick = { chosen = emptySet() }) {
                        Text(stringResource(R.string.picker_clear), fontSize = 13.sp, color = OrxMuted)
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.picker_search)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                )

                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Pill(stringResource(R.string.chip_all), chip == 0) { chip = 0 }
                    Pill(stringResource(R.string.chip_games), chip == 1) { chip = 1 }
                    Pill(stringResource(R.string.chip_selected) + " (" + chosen.size + ")", chip == 2) { chip = 2 }
                    Spacer(Modifier.weight(1f))
                    Pill(
                        stringResource(if (bySize) R.string.sort_by_size else R.string.sort_by_name),
                        false,
                    ) { bySize = !bySize }
                }

                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        loading -> Text(
                            stringResource(R.string.apps_loading),
                            color = OrxMuted,
                            modifier = Modifier.align(Alignment.Center),
                        )
                        shown.isEmpty() -> Text(
                            stringResource(R.string.picker_empty),
                            color = OrxMuted,
                            modifier = Modifier.align(Alignment.Center),
                        )
                        else -> LazyColumn(Modifier.fillMaxSize(), state = rememberLazyListState()) {
                            items(shown, key = { it.packageName }) { app ->
                                AppRow(app, app.packageName in chosen) {
                                    chosen = if (app.packageName in chosen) chosen - app.packageName
                                    else chosen + app.packageName
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = OrxSurface)
                Row(
                    Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.picker_count, chosen.size, Formatter.formatFileSize(ctx, chosenSize)),
                        color = OrxMuted,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = { onApply(chosen) },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = OrxViolet, contentColor = Color.White),
                    ) { Text(stringResource(R.string.picker_done)) }
                }
            }
        }
    }
}

@Composable
private fun FindingRow(f: Finding) {
    val color = if (f.risk == Risk.DANGER) OrxDanger else OrxWarn
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.Top) {
        Icon(Icons.Rounded.Warning, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(f.res, f.arg), color = color, fontSize = 13.sp)
    }
}


@Composable
private fun noteText(n: Note): String {
    val ctx = LocalContext.current
    return when (n.reason) {
        Reason.ANDROID_TOO_OLD -> stringResource(R.string.reason_android_too_old, n.arg)
        Reason.NO_MATCHING_CPU -> stringResource(R.string.reason_no_cpu)
        Reason.GL_TOO_OLD -> stringResource(R.string.reason_gl_too_old, n.arg)
        Reason.NEEDS_VULKAN -> stringResource(R.string.reason_needs_vulkan)
        Reason.MISSING_FEATURE -> stringResource(R.string.reason_missing_feature, n.arg)
        Reason.TARGET_TOO_OLD -> stringResource(R.string.reason_target_old)
        Reason.HEAVY_ON_LOW_PHONE -> stringResource(R.string.reason_heavy_low)
        Reason.HEAVY_ON_MID_PHONE -> stringResource(R.string.reason_heavy_mid)
        Reason.MEDIUM_ON_LOW_PHONE -> stringResource(R.string.reason_medium_low)
        Reason.LOW_STORAGE -> stringResource(
            R.string.reason_low_storage,
            Formatter.formatFileSize(ctx, n.arg.toLongOrNull() ?: 0L),
            Formatter.formatFileSize(ctx, n.arg2.toLongOrNull() ?: 0L),
        )
    }
}

/** "Will it run well on MY phone, and how much battery will it use?" (an estimate, not a benchmark). */
@Composable
private fun CompatBlock(c: CompatReport) {
    val color = when (c.verdict) {
        Verdict.GOOD -> OrxGood
        Verdict.LIMITED -> OrxWarn
        Verdict.POOR -> OrxOrange
        Verdict.INCOMPATIBLE -> OrxDanger
    }
    val title = when (c.verdict) {
        Verdict.GOOD -> R.string.compat_title_good
        Verdict.LIMITED -> R.string.compat_title_limited
        Verdict.POOR -> R.string.compat_title_poor
        Verdict.INCOMPATIBLE -> R.string.compat_title_incompatible
    }
    val batteryName = when (c.battery) {
        BatteryUse.LOW -> R.string.battery_low
        BatteryUse.MEDIUM -> R.string.battery_medium
        BatteryUse.HIGH -> R.string.battery_high
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(OrxBg)
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(title), color = color, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        c.notes.forEach {
            Text(noteText(it), color = OrxText, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        }
        Text(
            stringResource(R.string.battery_label, stringResource(batteryName)),
            color = OrxText,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            stringResource(R.string.compat_estimate_note),
            color = OrxMuted,
            fontSize = 11.sp,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/**
 * A received app. It is checked automatically. A security warning appears ONLY when something looks harmful;
 * the fit-for-this-phone box is always shown.
 */
@Composable
fun ReceivedAppCard(
    group: ApkGroup,
    rescanKey: String,
    busy: Boolean,
    scan: suspend (ApkGroup) -> ScanReport,
    onInstall: () -> Unit,
    onDelete: () -> Unit,
) {
    val ctx = LocalContext.current
    var report by remember(group.id, group.hasBase, group.version, rescanKey) { mutableStateOf<ScanReport?>(null) }
    var compat by remember(group.id, group.hasBase, group.version) { mutableStateOf<CompatReport?>(null) }
    LaunchedEffect(group.id, group.hasBase, group.version, rescanKey) {
        if (group.hasBase) {
            report = try {
                scan(group)
            } catch (e: Exception) {
                null
            }
        }
    }
    LaunchedEffect(group.id, group.hasBase, group.version) {
        if (group.hasBase) {
            compat = try {
                withContext(Dispatchers.IO) { CompatCollector.analyze(ctx, group) }
            } catch (e: Exception) {
                null
            }
        }
    }
    val r = report
    val icon = remember(r) {
        r?.icon?.let { d -> runCatching { d.toBitmap(96, 96).asImageBitmap() }.getOrNull() }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(OrxSurface)
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(44.dp))
            } else {
                Icon(Icons.Rounded.Android, contentDescription = null, tint = OrxCyan, modifier = Modifier.size(44.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    r?.label ?: group.packageHint,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val size = Formatter.formatFileSize(ctx, group.size)
                val version = r?.versionName.orEmpty()
                val line = if (version.isNotBlank()) {
                    stringResource(R.string.app_version, version) + "  •  " + size
                } else {
                    size
                }
                Text(line, color = OrxMuted, fontSize = 12.sp)
            }
        }

        if (!group.hasBase) {
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.receiving_wait), color = OrxMuted, fontSize = 13.sp)
        } else if (r == null) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = OrxCyan)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.scanning), color = OrxMuted, fontSize = 13.sp)
            }
        } else {
            // Security warnings only when something is wrong.
            r.findings.filter { it.risk != Risk.SAFE }.forEach { FindingRow(it) }

            val vtText: Int? = when (r.vt) {
                VtStatus.CLEAN -> R.string.vt_clean
                VtStatus.UNKNOWN -> R.string.vt_unknown
                VtStatus.ERROR -> R.string.vt_error
                VtStatus.BAD_KEY -> R.string.vt_bad_key
                else -> null
            }
            if (vtText != null) {
                Text(
                    stringResource(vtText),
                    color = OrxMuted,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            compat?.let { CompatBlock(it) }

            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDelete) {
                    Text(stringResource(R.string.btn_delete), color = OrxMuted)
                }
                Spacer(Modifier.weight(1f))
                if (busy) {
                    Text(stringResource(R.string.receiving_wait), color = OrxMuted, fontSize = 12.sp)
                } else {
                    val warn = r.risk != Risk.SAFE || compat?.verdict == Verdict.INCOMPATIBLE
                    Button(
                        onClick = onInstall,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (warn) OrxDanger else OrxViolet,
                            contentColor = Color.White,
                        ),
                    ) {
                        Text(stringResource(if (warn) R.string.btn_install_anyway else R.string.btn_install))
                    }
                }
            }
        }
    }
}

/** Dialog to paste the (free) VirusTotal API key. Empty = online scan off. */
@Composable
fun VtKeyDialog(current: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.vt_dialog_title)) },
        text = {
            Column {
                Text(stringResource(R.string.vt_dialog_body), fontSize = 13.sp)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.vt_key_hint)) },
                    visualTransformation = PasswordVisualTransformation(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(text.trim()) }) { Text(stringResource(R.string.btn_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.btn_cancel)) }
        },
    )
}
