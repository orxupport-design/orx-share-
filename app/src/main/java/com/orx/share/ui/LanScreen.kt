package com.orx.share.ui

import android.graphics.Bitmap
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.orx.share.LanCode
import com.orx.share.LanItem
import com.orx.share.LanSession
import com.orx.share.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the QR code of the receiving phone carries. */
private data class LanTarget(val host: String, val port: Int, val code: String, val name: String)

private fun qrPayload(host: String, port: Int, code: String, name: String): String =
    "jisr://connect?h=" + Uri.encode(host) + "&p=" + port + "&c=" + Uri.encode(code) + "&n=" + Uri.encode(name)

private fun parseTarget(raw: String?): LanTarget? {
    if (raw == null) return null
    return try {
        val u = Uri.parse(raw.trim())
        if (u.scheme != "jisr" || u.host != "connect") return null
        val host = u.getQueryParameter("h") ?: return null
        val port = u.getQueryParameter("p")?.toIntOrNull() ?: return null
        val code = u.getQueryParameter("c") ?: return null
        LanTarget(host, port, code, u.getQueryParameter("n") ?: "")
    } catch (e: Exception) {
        null
    }
}

private fun qrBitmap(text: String, size: Int): Bitmap {
    val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.MARGIN to 1))
    val pixels = IntArray(size * size) { i ->
        if (matrix.get(i % size, i / size)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
    }
    return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
}

/** Fast transfer over the local network: one phone shows a QR code, the other scans it. */
@Composable
fun LanScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val gradient = Brush.linearGradient(listOf(OrxCyan, OrxViolet))
    val s by LanSession.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(0) } // 0 = send, 1 = receive
    var items by remember { mutableStateOf<List<LanItem>>(emptyList()) }
    var host by rememberSaveable { mutableStateOf("") }
    var port by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    var peerName by rememberSaveable { mutableStateOf("") }
    var scanFailed by remember { mutableStateOf(false) }

    val busy = s.status == LanSession.Status.CONNECTING ||
        s.status == LanSession.Status.WAITING ||
        s.status == LanSession.Status.TRANSFERRING

    // Keep the screen on while bytes are moving.
    val view = LocalView.current
    DisposableEffect(busy) {
        view.keepScreenOn = busy
        onDispose { view.keepScreenOn = false }
    }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val added = withContext(Dispatchers.IO) { uris.map { LanSession.describe(ctx.applicationContext, it) } }
                items = (items + added).distinctBy { it.uri }
            }
        }
    }

    fun scan() {
        scanFailed = false
        val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
        GmsBarcodeScanning.getClient(ctx, options).startScan()
            .addOnSuccessListener { barcode ->
                val t = parseTarget(barcode.rawValue)
                if (t == null) {
                    scanFailed = true
                } else {
                    host = t.host
                    port = t.port.toString()
                    code = LanCode.pretty(t.code)
                    peerName = t.name
                }
            }
            .addOnFailureListener { scanFailed = true }
    }

    val canSend = items.isNotEmpty() && host.isNotBlank() && port.toIntOrNull() != null && LanCode.normalize(code).length == 12

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = {
                if (!busy) {
                    if (s.status != LanSession.Status.IDLE) LanSession.stop()
                    onBack()
                }
            }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = OrxText)
            }
            Text(stringResource(R.string.lan_title), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(12.dp))

        if (s.status == LanSession.Status.IDLE) {
            // ----- Not doing anything yet: choose Send or Receive -----
            Row(Modifier.fillMaxWidth().orxCard(16.dp).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(R.string.lan_tab_send, R.string.lan_tab_receive).forEachIndexed { i, label ->
                    val on = tab == i
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (on) OrxViolet else Color.Transparent)
                            .clickable(onClick = { tab = i })
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(stringResource(label), color = if (on) Color.White else OrxMuted, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            if (tab == 1) {
                Text(stringResource(R.string.lan_receive_intro), color = OrxMuted, fontSize = 14.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                GradientButton(stringResource(R.string.lan_start), Icons.Rounded.Download, gradient, true) {
                    LanSession.startListening(ctx)
                }
            } else {
                Text(stringResource(R.string.lan_send_intro), color = OrxMuted, fontSize = 14.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                // 1) files
                OutlinedButton(onClick = { pick.launch("*/*") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                    Icon(Icons.Rounded.AttachFile, null)
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(R.string.lan_pick_files))
                }
                if (items.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.lan_selected, items.size, Formatter.formatFileSize(ctx, items.sumOf { it.size })),
                            color = OrxMuted, fontSize = 13.sp, modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { items = emptyList() }) { Text(stringResource(R.string.lan_clear)) }
                    }
                }
                Spacer(Modifier.height(12.dp))
                // 2) the other phone
                OutlinedButton(onClick = { scan() }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                    Icon(Icons.Rounded.QrCodeScanner, null)
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(R.string.lan_scan_qr))
                }
                if (scanFailed) {
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.lan_scan_failed), color = Color(0xFFD32F2F), fontSize = 13.sp)
                }
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.lan_manual), color = OrxMuted, fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = host, onValueChange = { host = it.trim() }, singleLine = true,
                        label = { Text(stringResource(R.string.lan_host_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.weight(2f),
                    )
                    OutlinedTextField(
                        value = port, onValueChange = { port = it.filter { c -> c.isDigit() }.take(5) }, singleLine = true,
                        label = { Text(stringResource(R.string.lan_port_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = LanCode.pretty(LanCode.normalize(it).take(12)) },
                    singleLine = true,
                    label = { Text(stringResource(R.string.lan_code_input)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (peerName.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.lan_ready_to, peerName), color = OrxCyan, fontSize = 13.sp)
                }
                Spacer(Modifier.height(16.dp))
                GradientButton(stringResource(R.string.lan_send_now), Icons.Rounded.Upload, gradient, canSend) {
                    LanSession.send(ctx, host, port.toInt(), code, items)
                }
                if (items.isEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.lan_no_files), color = OrxMuted, fontSize = 12.sp)
                }
            }
        } else if (s.sending) {
            // ----- Sending -----
            SendReceivePanel(s, sending = true)
            Spacer(Modifier.height(16.dp))
            when (s.status) {
                LanSession.Status.FAILED -> {
                    if (s.canResume) {
                        GradientButton(stringResource(R.string.lan_resume), Icons.Rounded.Refresh, gradient, true) {
                            LanSession.resume(ctx)
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    OutlinedButton(
                        onClick = { LanSession.stop() },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                    ) { Text(stringResource(R.string.btn_cancel)) }
                }
                LanSession.Status.DONE -> {
                    GradientButton(stringResource(R.string.lan_ok), Icons.Rounded.CheckCircle, gradient, true) {
                        LanSession.dismiss()
                    }
                }
                else -> {
                    OutlinedButton(
                        onClick = { LanSession.stop() },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(Icons.Rounded.Stop, null)
                        Spacer(Modifier.size(8.dp))
                        Text(stringResource(R.string.btn_stop))
                    }
                }
            }
        } else {
            // ----- Receiving -----
            if (s.status == LanSession.Status.LISTENING) {
                val payload = remember(s.host, s.port, s.code) {
                    qrPayload(s.host, s.port, s.code, com.orx.share.AppSettings.deviceName(ctx).ifBlank { android.os.Build.MODEL ?: "Android" })
                }
                val bmp = remember(payload) { qrBitmap(payload, 640) }
                Text(stringResource(R.string.lan_scan_hint), color = OrxMuted, fontSize = 14.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(14.dp))
                Box(Modifier.clip(RoundedCornerShape(20.dp)).background(Color.White).padding(10.dp)) {
                    Image(bitmap = bmp.asImageBitmap(), contentDescription = null, modifier = Modifier.size(250.dp))
                }
                Spacer(Modifier.height(14.dp))
                Text(stringResource(R.string.lan_code_label), color = OrxMuted, fontSize = 12.sp)
                Text(LanCode.pretty(s.code), fontSize = 24.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.lan_address_label), color = OrxMuted, fontSize = 12.sp)
                Text(s.host + ":" + s.port, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.lan_same_wifi), color = OrxMuted, fontSize = 12.sp, textAlign = TextAlign.Center)
                s.message?.let { m ->
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(m), color = Color(0xFFD32F2F), fontSize = 13.sp, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(16.dp))
                OutlinedButton(onClick = { LanSession.stop() }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                    Icon(Icons.Rounded.Stop, null)
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(R.string.btn_stop))
                }
            } else {
                SendReceivePanel(s, sending = false)
                Spacer(Modifier.height(16.dp))
                if (s.status == LanSession.Status.DONE) {
                    GradientButton(stringResource(R.string.lan_ok), Icons.Rounded.CheckCircle, gradient, true) {
                        LanSession.dismiss()
                    }
                } else {
                    OutlinedButton(onClick = { LanSession.stop() }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                        Icon(Icons.Rounded.Stop, null)
                        Spacer(Modifier.size(8.dp))
                        Text(stringResource(R.string.btn_stop))
                    }
                }
            }
        }
    }

    // The other phone wants to send something: ask first.
    val offer = s.pending
    if (offer != null) {
        val total = offer.files.sumOf { it.second }
        AlertDialog(
            onDismissRequest = { },
            title = { Text(stringResource(R.string.lan_offer_title, offer.from)) },
            text = {
                Column {
                    Text(stringResource(R.string.lan_offer_body, offer.files.size, Formatter.formatFileSize(ctx, total)))
                    Spacer(Modifier.height(8.dp))
                    offer.files.take(5).forEach { f ->
                        Text(f.first, fontSize = 13.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                    if (offer.files.size > 5) Text("…", fontSize = 13.sp)
                }
            },
            confirmButton = { TextButton(onClick = { LanSession.respond(true) }) { Text(stringResource(R.string.lan_accept)) } },
            dismissButton = { TextButton(onClick = { LanSession.respond(false) }) { Text(stringResource(R.string.lan_decline)) } },
        )
    }
}

@Composable
private fun SendReceivePanel(s: LanSession.UiState, sending: Boolean) {
    val ctx = LocalContext.current
    val failed = s.status == LanSession.Status.FAILED
    val done = s.status == LanSession.Status.DONE
    Column(
        Modifier.fillMaxWidth().orxCard(22.dp).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when {
            failed -> Icon(Icons.Rounded.ErrorOutline, null, tint = Color(0xFFD32F2F), modifier = Modifier.size(40.dp))
            done -> Icon(Icons.Rounded.CheckCircle, null, tint = OrxCyan, modifier = Modifier.size(40.dp))
        }
        val head = when (s.status) {
            LanSession.Status.CONNECTING -> stringResource(R.string.lan_connecting)
            LanSession.Status.WAITING -> if (sending) stringResource(R.string.lan_waiting_peer) else stringResource(R.string.lan_waiting_you, s.peer)
            LanSession.Status.TRANSFERRING ->
                if (sending) stringResource(R.string.lan_sending_to, s.peer) else stringResource(R.string.lan_receiving_from, s.peer)
            else -> ""
        }
        if (head.isNotEmpty()) Text(head, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        s.message?.let { m ->
            Text(
                stringResource(m),
                color = if (failed) Color(0xFFD32F2F) else OrxCyan,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
        }
        if (s.total > 0 && !failed) {
            Spacer(Modifier.height(14.dp))
            if (s.fileName.isNotEmpty()) {
                Text(s.fileName, fontSize = 13.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text(stringResource(R.string.lan_file_of, s.fileIndex, s.fileCount), color = OrxMuted, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
            }
            LinearProgressIndicator(
                progress = { (s.done.toFloat() / s.total.toFloat()).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = OrxCyan,
                trackColor = OrxMuted.copy(alpha = 0.2f),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                Formatter.formatFileSize(ctx, s.done) + " / " + Formatter.formatFileSize(ctx, s.total),
                color = OrxMuted, fontSize = 12.sp,
            )
            if (s.status == LanSession.Status.TRANSFERRING && s.speedBps > 0) {
                Text(
                    stringResource(R.string.lan_speed, Formatter.formatFileSize(ctx, s.speedBps)),
                    color = OrxCyan, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun GradientButton(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    gradient: Brush,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (enabled) gradient else Brush.linearGradient(listOf(OrxMuted.copy(alpha = 0.25f), OrxMuted.copy(alpha = 0.25f)))),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            contentColor = Color.White,
            disabledContainerColor = Color.Transparent,
            disabledContentColor = OrxMuted,
        ),
    ) {
        Icon(icon, null)
        Spacer(Modifier.size(8.dp))
        Text(text)
    }
}
