package com.orx.share.ui

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.orx.share.History
import com.orx.share.HistoryEntry
import com.orx.share.PcServer
import com.orx.share.PickedFile
import com.orx.share.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicReference

/**
 * "Share with computer": starts a small web page on this phone. A computer on the same Wi-Fi opens the
 * address, types the code, then downloads the chosen files or uploads files to the phone.
 */
@Composable
fun PcShareDialog(
    files: List<PickedFile>,
    onActivity: () -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val latestFiles by rememberUpdatedState(files)
    val latestActivity by rememberUpdatedState(onActivity)
    val serverRef = remember { AtomicReference<PcServer?>(null) }
    val handler = remember { Handler(Looper.getMainLooper()) }

    var running by remember { mutableStateOf(false) }
    var addresses by remember { mutableStateOf<List<String>>(emptyList()) }
    var pin by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var noWifi by remember { mutableStateOf(false) }
    var locked by remember { mutableStateOf(false) }
    var transfers by remember { mutableStateOf<List<String>>(emptyList()) }

    // Never leave the server running after this screen closes.
    DisposableEffect(Unit) {
        onDispose { serverRef.getAndSet(null)?.stop() }
    }
    // Keep the screen awake while sharing, otherwise the phone may sleep and the page stops answering.
    val view = LocalView.current
    DisposableEffect(running) {
        view.keepScreenOn = running
        onDispose { view.keepScreenOn = false }
    }
    LaunchedEffect(running) {
        while (running) {
            locked = serverRef.get()?.locked == true
            delay(1000)
        }
    }

    fun start() {
        errorText = null
        noWifi = false
        val ips = com.orx.share.PcServer.localIps()
        if (ips.isEmpty()) {
            noWifi = true
            return
        }
        val code = (100000 + SecureRandom().nextInt(900000)).toString()
        scope.launch {
            try {
                val server = PcServer(ctx.applicationContext, code, { latestFiles }) { name, size, sent ->
                    History.add(ctx.applicationContext, HistoryEntry(name, size, sent, System.currentTimeMillis()))
                    handler.post {
                        transfers = (listOf(name) + transfers).take(8)
                        latestActivity()
                    }
                }
                val port = withContext(Dispatchers.IO) { server.start() }
                serverRef.set(server)
                pin = code
                addresses = ips.map { "http://$it:$port" }
                running = true
            } catch (e: Exception) {
                errorText = e.message ?: e.javaClass.simpleName
            }
        }
    }

    fun stop() {
        serverRef.getAndSet(null)?.stop()
        running = false
        locked = false
    }

    Dialog(onDismissRequest = { stop(); onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = OrxBg, contentColor = OrxText) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 8.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { stop(); onDismiss() }) { Icon(Icons.Rounded.Close, null) }
                    Text(stringResource(R.string.pc_title), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }

                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (!running) {
                        Text(stringResource(R.string.pc_intro), color = OrxMuted, fontSize = 14.sp)
                        Text(stringResource(R.string.pc_files_note), color = OrxMuted, fontSize = 13.sp)
                        if (noWifi) Text(stringResource(R.string.pc_no_wifi), color = Color(0xFFFF8A3D))
                        errorText?.let { Text(stringResource(R.string.pc_error, it), color = Color(0xFFFF5252)) }
                        Button(
                            onClick = { start() },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = OrxViolet, contentColor = Color.White),
                        ) { Text(stringResource(R.string.pc_start)) }
                    } else {
                        Text(stringResource(R.string.pc_step_address), color = OrxMuted, fontSize = 14.sp)
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(OrxSurface).padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            addresses.forEach {
                                Text(it, fontFamily = FontFamily.Monospace, fontSize = 18.sp, color = OrxCyan, fontWeight = FontWeight.Bold)
                            }
                        }
                        Text(stringResource(R.string.pc_step_code), color = OrxMuted, fontSize = 14.sp)
                        Text(
                            pin,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 36.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(OrxSurface).padding(16.dp),
                        )
                        if (locked) Text(stringResource(R.string.pc_locked), color = Color(0xFFFF5252))
                        Text(stringResource(R.string.pc_warning), color = Color(0xFFFF8A3D), fontSize = 13.sp)
                        if (transfers.isNotEmpty()) {
                            Text(stringResource(R.string.pc_activity), color = OrxMuted, fontSize = 13.sp)
                            Column(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(OrxSurface).padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) { transfers.forEach { Text(it, fontSize = 13.sp, maxLines = 1) } }
                        }
                        OutlinedButton(
                            onClick = { stop() },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                        ) { Text(stringResource(R.string.pc_stop)) }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}
