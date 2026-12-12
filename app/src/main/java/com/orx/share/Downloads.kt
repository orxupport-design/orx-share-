package com.orx.share

import android.content.Context
import android.webkit.URLUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext

enum class DlStatus { RUNNING, PAUSED, DONE, FAILED }

data class DownloadItem(
    val id: String,
    val url: String,
    val name: String,
    val path: String,
    val total: Long = -1,
    val done: Long = 0,
    val status: DlStatus = DlStatus.PAUSED,
    val ua: String = "",
    val cookie: String = "",
    val error: String? = null,
)

/**
 * Downloads that can continue where they stopped: the file is written to "name.part" and, after a
 * lost connection or a pause, the next try asks the server only for the bytes that are missing.
 */
object Downloads {
    private lateinit var app: Context
    private val _items = MutableStateFlow<List<DownloadItem>>(emptyList())
    val items: StateFlow<List<DownloadItem>> = _items.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<String, Job>()
    private val conns = ConcurrentHashMap<String, HttpURLConnection>()

    private class PermanentException(msg: String) : IOException(msg)

    fun dir(): File = File(ReceiveDirs.root(app), "downloads").also { it.mkdirs() }

    @Synchronized
    fun init(ctx: Context) {
        if (::app.isInitialized) return
        app = ctx.applicationContext
        _items.value = load().map {
            // Nothing runs right after the app starts: unfinished downloads wait for a tap on Resume.
            val part = File(it.path + ".part")
            when (it.status) {
                DlStatus.DONE -> it
                else -> it.copy(status = if (it.status == DlStatus.FAILED) DlStatus.FAILED else DlStatus.PAUSED,
                    done = if (part.exists()) part.length() else 0L)
            }
        }
    }

    // ---------- Public actions ----------

    fun start(url: String, ua: String, cookie: String, contentDisposition: String?, mime: String?): Boolean {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return false
        val guessed = URLUtil.guessFileName(url, contentDisposition, mime)
        val safe = File(guessed).name.ifBlank { "download" }
        val taken = _items.value.map { it.path }.toSet()
        var target = File(dir(), safe)
        var n = 1
        val base = target.nameWithoutExtension
        val ext = target.extension.let { if (it.isEmpty()) "" else ".$it" }
        while (target.exists() || File(target.path + ".part").exists() || target.path in taken) {
            target = File(dir(), "${base}_$n$ext")
            n++
        }
        val item = DownloadItem(UUID.randomUUID().toString(), url, target.name, target.path, ua = ua, cookie = cookie)
        _items.update { listOf(item) + it }
        save()
        run(item.id)
        return true
    }

    fun resume(id: String) {
        val it = get(id) ?: return
        if (it.status == DlStatus.DONE) return
        run(id)
    }

    fun pause(id: String) {
        jobs[id]?.cancel()
        conns[id]?.disconnect()
        update(id) { if (it.status == DlStatus.RUNNING) it.copy(status = DlStatus.PAUSED, error = null) else it }
        save()
    }

    fun delete(id: String) {
        val item = get(id) ?: return
        jobs[id]?.cancel()
        conns[id]?.disconnect()
        scope.launch {
            jobs[id]?.join()
            File(item.path).delete()
            File(item.path + ".part").delete()
        }
        _items.update { list -> list.filter { it.id != id } }
        save()
    }

    // ---------- Work ----------

    private fun get(id: String) = _items.value.firstOrNull { it.id == id }

    private fun update(id: String, f: (DownloadItem) -> DownloadItem) {
        _items.update { list -> list.map { if (it.id == id) f(it) else it } }
    }

    private fun run(id: String) {
        val old = jobs[id]
        old?.cancel()
        conns[id]?.disconnect()
        jobs[id] = scope.launch {
            old?.join() // never two writers on the same file
            update(id) { it.copy(status = DlStatus.RUNNING, error = null) }
            save()
            var attempt = 0
            while (isActive) {
                val item = get(id) ?: return@launch
                val before = item.done
                try {
                    transfer(item)
                    update(id) { it.copy(status = DlStatus.DONE, done = if (it.total > 0) it.total else it.done, error = null) }
                    save()
                    return@launch
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (!isActive) return@launch
                    if ((get(id)?.done ?: 0L) > before) attempt = 0
                    attempt++
                    if (e is PermanentException || e.message?.contains("Cleartext") == true || attempt > 12) {
                        update(id) { it.copy(status = DlStatus.FAILED, error = e.message ?: "error") }
                        save()
                        return@launch
                    }
                    update(id) { it.copy(error = e.message ?: "error") }
                    delay(minOf(30_000L, 2_000L * attempt)) // wait for the connection to come back
                }
            }
        }
    }

    private suspend fun transfer(item: DownloadItem) {
        val part = File(item.path + ".part")
        var have = if (part.exists()) part.length() else 0L
        val conn = (URL(item.url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            if (item.ua.isNotBlank()) setRequestProperty("User-Agent", item.ua)
            if (item.cookie.isNotBlank()) setRequestProperty("Cookie", item.cookie)
            setRequestProperty("Accept-Encoding", "identity")
            if (have > 0) setRequestProperty("Range", "bytes=$have-")
        }
        conns[item.id] = conn
        try {
            val code = conn.responseCode
            if (code == 416) {
                // "Range not satisfiable": either the file is already complete, or the old part is useless.
                if (item.total > 0 && have >= item.total) {
                    finish(part, item.path)
                    return
                }
                part.delete()
                throw IOException("restarting")
            }
            if (code in 400..499) throw PermanentException("HTTP $code")
            if (code !in 200..299) throw IOException("HTTP $code")

            val resumed = code == 206 && have > 0
            if (!resumed) {
                part.delete()
                have = 0
            }
            val length = conn.contentLengthLong
            val total = if (code == 206) {
                conn.getHeaderField("Content-Range")?.substringAfter("/")?.toLongOrNull()
                    ?: if (length >= 0) have + length else -1L
            } else {
                length
            }
            update(item.id) { it.copy(total = total, done = have) }

            var last = 0L
            FileOutputStream(part, resumed).use { out ->
                conn.inputStream.use { input ->
                    val buf = ByteArray(64 * 1024)
                    var written = have
                    while (true) {
                        coroutineContext.let { if (!it.isActive) throw CancellationException() }
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        written += n
                        val now = System.currentTimeMillis()
                        if (now - last > 300) {
                            last = now
                            update(item.id) { it.copy(done = written) }
                        }
                    }
                    update(item.id) { it.copy(done = written) }
                }
            }
            if (total > 0 && part.length() < total) throw IOException("connection lost")
            finish(part, item.path)
        } finally {
            conns.remove(item.id)
            conn.disconnect()
        }
    }

    private fun finish(part: File, path: String) {
        val target = File(path)
        target.delete()
        if (!part.renameTo(target)) throw PermanentException("could not save the file")
    }

    // ---------- Storage of the list ----------

    private fun sp() = app.getSharedPreferences("orx_downloads", Context.MODE_PRIVATE)

    @Synchronized
    private fun save() {
        val arr = JSONArray()
        _items.value.forEach {
            arr.put(
                JSONObject().put("id", it.id).put("url", it.url).put("name", it.name).put("path", it.path)
                    .put("total", it.total).put("status", it.status.name).put("ua", it.ua)
            )
        }
        sp().edit().putString("items", arr.toString()).apply()
    }

    private fun load(): List<DownloadItem> =
        try {
            val arr = JSONArray(sp().getString("items", "[]") ?: "[]")
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                DownloadItem(
                    id = o.getString("id"), url = o.getString("url"), name = o.getString("name"),
                    path = o.getString("path"), total = o.optLong("total", -1),
                    status = runCatching { DlStatus.valueOf(o.getString("status")) }.getOrDefault(DlStatus.PAUSED),
                    ua = o.optString("ua", ""),
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
}
