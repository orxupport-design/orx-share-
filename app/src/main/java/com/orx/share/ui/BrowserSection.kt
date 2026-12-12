package com.orx.share.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.text.format.Formatter
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.orx.share.AdBlock
import com.orx.share.DlStatus
import com.orx.share.DownloadItem
import com.orx.share.Downloads
import com.orx.share.Favorites
import com.orx.share.R
import java.io.ByteArrayInputStream
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

private var lastUrl: String = ""

private const val DESKTOP_UA =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

/** The in-app browser: ad blocking plus downloads that can continue after a lost connection. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserSection() {
    val ctx = LocalContext.current
    remember { Downloads.init(ctx) }
    val downloads by Downloads.items.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) } // 0 web, 1 downloads, 2 favorites
    val activeCount = downloads.count { it.status != DlStatus.DONE }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            WebLogo(size = 54.dp)
            Column {
                Text(stringResource(R.string.browser_title), fontSize = 22.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                Text(stringResource(R.string.tagline), fontSize = 12.sp, color = OrxMuted)
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TabChip(Icons.Rounded.Public, stringResource(R.string.browser_tab_web), tab == 0) { tab = 0 }
            val dl = stringResource(R.string.browser_tab_downloads)
            TabChip(Icons.Rounded.Download, if (activeCount > 0) "$dl ($activeCount)" else dl, tab == 1) { tab = 1 }
            TabChip(Icons.Rounded.Star, stringResource(R.string.browser_tab_favorites), tab == 2) { tab = 2 }
        }
        if (tab == 0) {
            WebPane(onDownloadStarted = { tab = 1 })
        } else if (tab == 1) {
            DownloadsPane(downloads)
        } else {
            FavoritesPane(onOpen = { url -> lastUrl = url; tab = 0 })
        }
    }
}

@Composable
private fun TabChip(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .then(if (selected) Modifier.clip(RoundedCornerShape(24.dp)).background(OrxViolet) else Modifier.orxCard(24.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, null, tint = if (selected) androidx.compose.ui.graphics.Color.White else OrxText, modifier = Modifier.size(18.dp))
        Text(text, color = if (selected) androidx.compose.ui.graphics.Color.White else OrxText, fontSize = 14.sp)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WebPane(onDownloadStarted: () -> Unit) {
    val ctx = LocalContext.current
    var urlText by remember { mutableStateOf(lastUrl.ifBlank { "https://duckduckgo.com" }) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var canBack by remember { mutableStateOf(false) }
    var canForward by remember { mutableStateOf(false) }
    var blocked by remember { mutableIntStateOf(0) }
    var adOn by remember { mutableStateOf(true) }
    var favs by remember { mutableStateOf(Favorites.load(ctx)) }
    var menuOpen by remember { mutableStateOf(false) }
    var desktop by remember { mutableStateOf(false) }
    val defaultUa = remember { WebSettings.getDefaultUserAgent(ctx) }
    val adFlag = remember { AtomicBoolean(true) }

    val web = remember {
        WebView(ctx).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.setSupportZoom(true)
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                    if (adFlag.get() && !request.isForMainFrame && AdBlock.isBlocked(request.url.host)) {
                        view.post { blocked++ }
                        return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                    }
                    return null
                }

                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val s = request.url.scheme
                    return !(s == "http" || s == "https") // never open other kinds of links (intent:, file:, ...)
                }

                override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                    loading = true
                    if (url != null) urlText = url
                }

                override fun onPageFinished(view: WebView, url: String?) {
                    loading = false
                    if (url != null) {
                        urlText = url
                        lastUrl = url
                    }
                    canBack = view.canGoBack()
                    canForward = view.canGoForward()
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView, newProgress: Int) {
                    loadProgress = newProgress
                }
            }
            setDownloadListener { url, ua, cd, mime, _ ->
                val cookie = CookieManager.getInstance().getCookie(url) ?: ""
                if (Downloads.start(url, ua ?: "", cookie, cd, mime)) {
                    Toast.makeText(ctx, ctx.getString(R.string.browser_download_started), Toast.LENGTH_SHORT).show()
                    onDownloadStarted()
                } else {
                    Toast.makeText(ctx, ctx.getString(R.string.browser_download_unsupported), Toast.LENGTH_SHORT).show()
                }
            }
            loadUrl(urlText)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            web.stopLoading()
            web.destroy()
        }
    }
    BackHandler(enabled = canBack) { web.goBack() }

    fun go() {
        val t = urlText.trim()
        if (t.isEmpty()) return
        val target = when {
            t.startsWith("http://") || t.startsWith("https://") -> t
            t.contains('.') && !t.contains(' ') -> "https://$t"
            else -> "https://duckduckgo.com/?q=" + java.net.URLEncoder.encode(t, "UTF-8")
        }
        web.loadUrl(target)
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).orxCard(18.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { web.goBack() }, enabled = canBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = if (canBack) OrxText else OrxMuted)
            }
            IconButton(onClick = { web.goForward() }, enabled = canForward) {
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = if (canForward) OrxText else OrxMuted)
            }
            IconButton(onClick = { if (loading) web.stopLoading() else web.reload() }) {
                Icon(Icons.Rounded.Refresh, null, tint = OrxText)
            }
            OutlinedTextField(
                value = urlText,
                onValueChange = { urlText = it },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp),
                leadingIcon = { Icon(Icons.Rounded.Lock, null, tint = OrxViolet, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.weight(1f).padding(vertical = 4.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { go() }),
            )
            val isFav = favs.any { it.url == urlText }
            IconButton(onClick = { favs = Favorites.toggle(ctx, urlText, web.title ?: "") }) {
                Icon(if (isFav) Icons.Rounded.Star else Icons.Rounded.StarBorder, null, tint = if (isFav) OrxCyan else OrxMuted)
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Rounded.MoreVert, null, tint = OrxText)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text((if (desktop) "✓  " else "") + stringResource(R.string.browser_menu_desktop)) },
                        onClick = {
                            menuOpen = false
                            desktop = !desktop
                            web.settings.userAgentString = if (desktop) DESKTOP_UA else defaultUa
                            web.settings.useWideViewPort = desktop
                            web.settings.loadWithOverviewMode = desktop
                            web.reload()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.browser_menu_share)) },
                        onClick = {
                            menuOpen = false
                            val send = android.content.Intent(android.content.Intent.ACTION_SEND)
                                .setType("text/plain")
                                .putExtra(android.content.Intent.EXTRA_TEXT, urlText)
                            ctx.startActivity(android.content.Intent.createChooser(send, null))
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.browser_menu_clear)) },
                        onClick = {
                            menuOpen = false
                            web.clearCache(true)
                            web.clearHistory()
                            CookieManager.getInstance().removeAllCookies(null)
                            WebStorage.getInstance().deleteAllData()
                            canBack = false
                            canForward = false
                            Toast.makeText(ctx, ctx.getString(R.string.browser_cleared), Toast.LENGTH_SHORT).show()
                        },
                    )
                }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(if (adOn) androidx.compose.ui.graphics.Color(0x241769E8) else androidx.compose.ui.graphics.Color(0x14808080))
                .clickable { adOn = !adOn; adFlag.set(adOn) }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Rounded.Shield, null, tint = if (adOn) OrxViolet else OrxMuted, modifier = Modifier.size(22.dp))
            Text(
                if (adOn) stringResource(R.string.browser_adblock_on, blocked) else stringResource(R.string.browser_adblock_off),
                color = if (adOn) OrxViolet else OrxMuted,
                fontSize = 13.sp,
            )
        }
        if (loading) {
            LinearProgressIndicator(
                progress = { loadProgress / 100f },
                modifier = Modifier.fillMaxWidth().height(3.dp),
                color = OrxCyan,
                trackColor = OrxSurface,
            )
        } else {
            Spacer(Modifier.height(3.dp))
        }
        AndroidView(factory = { web }, modifier = Modifier.weight(1f).fillMaxWidth())
    }
}

@Composable
private fun FavoritesPane(onOpen: (String) -> Unit) {
    val ctx = LocalContext.current
    var items by remember { mutableStateOf(Favorites.load(ctx)) }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (items.isEmpty()) {
            Text(stringResource(R.string.browser_favorites_empty), color = OrxMuted)
        }
        items.forEach { f ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .orxCard(16.dp)
                    .clickable { onOpen(f.url) }
                    .padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(f.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                    Text(f.url, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 11.sp, color = OrxMuted)
                }
                TextButton(onClick = { items = Favorites.remove(ctx, f.url) }) {
                    Text(stringResource(R.string.settings_delete_yes))
                }
            }
        }
    }
}

@Composable
private fun DownloadsPane(items: List<DownloadItem>) {
    val ctx = LocalContext.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(stringResource(R.string.browser_downloads_note), color = OrxMuted, fontSize = 12.sp)
        if (items.isEmpty()) {
            Text(stringResource(R.string.browser_downloads_empty), color = OrxMuted)
        }
        items.forEach { d ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .orxCard(16.dp)
                    .padding(14.dp),
            ) {
                Text(d.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                Spacer(Modifier.height(6.dp))
                if (d.status != DlStatus.DONE && d.total > 0) {
                    LinearProgressIndicator(
                        progress = { (d.done.toFloat() / d.total).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        color = OrxCyan,
                        trackColor = OrxBg,
                    )
                    Spacer(Modifier.height(6.dp))
                }
                val sizeText = if (d.total > 0) {
                    Formatter.formatFileSize(ctx, d.done) + " / " + Formatter.formatFileSize(ctx, d.total)
                } else {
                    Formatter.formatFileSize(ctx, d.done)
                }
                val statusText = when (d.status) {
                    DlStatus.RUNNING -> if (d.error != null) stringResource(R.string.dl_retrying) else stringResource(R.string.dl_running)
                    DlStatus.PAUSED -> stringResource(R.string.dl_paused)
                    DlStatus.DONE -> stringResource(R.string.dl_done)
                    DlStatus.FAILED -> stringResource(R.string.dl_failed)
                }
                Text("$statusText  •  $sizeText", color = OrxMuted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    when (d.status) {
                        DlStatus.RUNNING -> TextButton(onClick = { Downloads.pause(d.id) }) { Text(stringResource(R.string.dl_pause)) }
                        DlStatus.PAUSED, DlStatus.FAILED ->
                            TextButton(onClick = { Downloads.resume(d.id) }) { Text(stringResource(R.string.dl_resume)) }
                        DlStatus.DONE -> TextButton(onClick = {
                            if (!openDownloaded(ctx, d.path)) {
                                Toast.makeText(ctx, ctx.getString(R.string.open_failed), Toast.LENGTH_SHORT).show()
                            }
                        }) { Text(stringResource(R.string.dl_open)) }
                    }
                    TextButton(onClick = { Downloads.delete(d.id) }) { Text(stringResource(R.string.settings_delete_yes)) }
                }
            }
        }
    }
}

private fun openDownloaded(ctx: android.content.Context, path: String): Boolean =
    try {
        val f = File(path)
        if (!f.exists()) {
            false
        } else {
            val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
            val mime = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "*/*"
            ctx.startActivity(
                android.content.Intent(android.content.Intent.ACTION_VIEW)
                    .setDataAndType(uri, mime)
                    .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            )
            true
        }
    } catch (e: Exception) {
        false
    }
