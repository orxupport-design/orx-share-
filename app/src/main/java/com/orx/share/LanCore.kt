package com.orx.share

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.concurrent.thread

/** A file chosen for sending over the local network. */
data class LanItem(val uri: Uri, val name: String, val size: Long)

/** What the other phone wants to send us (shown in the "accept?" dialog). */
data class LanOffer(val from: String, val files: List<Pair<String, Long>>)

/** An error that has a message the user can read. */
class LanError(val res: Int) : IOException("lan error $res")

/** The pairing code: 12 letters and digits (no look-alike characters), shown as ABCD-EFGH-JKLM. */
object LanCode {
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    fun generate(): String {
        val r = SecureRandom()
        return buildString { repeat(12) { append(ALPHABET[r.nextInt(ALPHABET.length)]) } }
    }

    fun normalize(s: String): String = s.uppercase().filter { it in ALPHABET }

    fun pretty(code: String): String = code.chunked(4).joinToString("-")
}

/**
 * An encrypted connection. Both sides send 16 random bytes; the key is made from those bytes and
 * the shared code, and every message is sealed with AES-256-GCM, so a wrong code or a changed byte
 * is always noticed.
 */
internal class LanChannel(private val sock: Socket, secret: String, private val isClient: Boolean) {
    class Frame(val type: Char, val data: ByteArray)

    private val din = DataInputStream(BufferedInputStream(sock.getInputStream(), 1 shl 16))
    private val dout = DataOutputStream(BufferedOutputStream(sock.getOutputStream(), 1 shl 16))
    private val secretBytes = secret.toByteArray(Charsets.UTF_8)
    private lateinit var key: SecretKeySpec
    private val enc = Cipher.getInstance("AES/GCM/NoPadding")
    private val dec = Cipher.getInstance("AES/GCM/NoPadding")
    private var sendCounter = 0L
    private var recvCounter = 0L

    fun handshake() {
        val mine = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val theirs = ByteArray(16)
        if (isClient) {
            dout.write(mine); dout.flush()
            din.readFully(theirs)
        } else {
            din.readFully(theirs)
            dout.write(mine); dout.flush()
        }
        val clientPart = if (isClient) mine else theirs
        val serverPart = if (isClient) theirs else mine
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secretBytes, "HmacSHA256"))
        mac.update("jisr-lan-v1".toByteArray(Charsets.UTF_8))
        mac.update(clientPart)
        mac.update(serverPart)
        key = SecretKeySpec(mac.doFinal(), "AES")
    }

    private fun nonce(counter: Long, fromClient: Boolean): ByteArray {
        val b = ByteBuffer.allocate(12)
        b.put((if (fromClient) 1 else 2).toByte())
        b.position(4)
        b.putLong(counter)
        return b.array()
    }

    @Synchronized
    fun send(type: Char, data: ByteArray = ByteArray(0), off: Int = 0, len: Int = data.size) {
        val plain = ByteArray(1 + len)
        plain[0] = type.code.toByte()
        System.arraycopy(data, off, plain, 1, len)
        enc.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, nonce(sendCounter++, isClient)))
        val sealed = enc.doFinal(plain)
        dout.writeInt(sealed.size)
        dout.write(sealed)
        dout.flush()
    }

    fun receive(): Frame {
        val n = din.readInt()
        if (n < 17 || n > MAX_FRAME) throw IOException("bad frame")
        val sealed = ByteArray(n)
        din.readFully(sealed)
        val plain = try {
            dec.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, nonce(recvCounter++, !isClient)))
            dec.doFinal(sealed)
        } catch (e: Exception) {
            throw IOException("auth")
        }
        return Frame((plain[0].toInt() and 0xFF).toChar(), plain.copyOfRange(1, plain.size))
    }

    companion object {
        private const val MAX_FRAME = 1 shl 20
    }
}

/**
 * Fast phone-to-phone transfer over the local network (same Wi-Fi, or one phone's hotspot).
 *
 * The receiver listens and shows a QR code; the sender scans it (or types the address and code).
 * Files are sent in encrypted pieces, the receiver keeps a ".part" file, so after a lost connection
 * the sender can resume from the byte where it stopped, and every file is checked with SHA-256.
 */
object LanSession {
    enum class Status { IDLE, LISTENING, CONNECTING, WAITING, TRANSFERRING, DONE, FAILED }

    data class UiState(
        val status: Status = Status.IDLE,
        val host: String = "",
        val port: Int = 0,
        val code: String = "",
        val peer: String = "",
        val pending: LanOffer? = null,
        val sending: Boolean = false,
        val fileName: String = "",
        val fileIndex: Int = 0,
        val fileCount: Int = 0,
        val total: Long = 0,
        val done: Long = 0,
        val speedBps: Long = 0,
        val message: Int? = null,
        val canResume: Boolean = false,
        val historyTick: Int = 0,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private lateinit var app: Context
    private var server: ServerSocket? = null
    private var active: Socket? = null
    private var approval: CompletableFuture<Boolean>? = null
    private var failedLogins = 0
    private var stopped = false

    private class SendParams(val host: String, val port: Int, val code: String, val items: List<LanItem>)

    private var lastSend: SendParams? = null

    private const val CHUNK = 60 * 1024

    // ---------- Helpers ----------

    private fun deviceName(): String = AppSettings.deviceName(app).ifBlank { Build.MODEL ?: "Android" }

    fun describe(ctx: Context, uri: Uri): LanItem {
        var name = "file"
        var size = -1L
        ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val si = c.getColumnIndex(OpenableColumns.SIZE)
                if (ni >= 0) name = c.getString(ni) ?: name
                if (si >= 0 && !c.isNull(si)) size = c.getLong(si)
            }
        }
        if (size < 0) {
            size = try {
                ctx.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: 0L
            } catch (e: Exception) {
                0L
            }
        }
        return LanItem(uri, name, size)
    }

    private fun safeName(name: String): String {
        val base = File(name).name.replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), "_").trimStart('.').trim()
        return base.ifBlank { "file" }.take(150)
    }

    private fun partFile(name: String, size: Long): File {
        val dir = File(ReceiveDirs.root(app), ".parts").also { it.mkdirs() }
        return File(dir, safeName(name) + "." + size + ".part")
    }

    private fun uniqueFile(dir: File, name: String): File {
        var f = File(dir, name)
        var n = 1
        val base = f.nameWithoutExtension
        val ext = f.extension.let { if (it.isEmpty()) "" else ".$it" }
        while (f.exists()) {
            f = File(dir, "$base ($n)$ext")
            n++
        }
        return f
    }

    private fun hex(b: ByteArray): String = b.joinToString("") { "%02x".format(it) }

    private var lastTick = 0L
    private var lastBytes = 0L

    private fun resetSpeed(startBytes: Long) {
        lastTick = 0L
        lastBytes = startBytes
    }

    private fun progress(done: Long, force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && lastTick != 0L && now - lastTick < 250) return
        val speed = if (lastTick == 0L) 0L else (done - lastBytes) * 1000 / (now - lastTick).coerceAtLeast(1)
        lastTick = now
        lastBytes = done
        _state.update { it.copy(done = done, speedBps = (it.speedBps * 6 + speed * 4) / 10) }
    }

    private fun addHistory(name: String, size: Long, sent: Boolean, path: String) {
        History.add(app, HistoryEntry(name, size, sent, System.currentTimeMillis(), path))
        _state.update { it.copy(historyTick = it.historyTick + 1) }
    }

    // ---------- Receiving ----------

    /** Starts listening. The state then holds the address and code to show (as text and as a QR code). */
    fun startListening(ctx: Context) {
        app = ctx.applicationContext
        stop()
        stopped = false
        val host = PcServer.localIps().firstOrNull()
        if (host == null) {
            _state.value = UiState(status = Status.FAILED, message = R.string.lan_err_no_wifi)
            return
        }
        val code = LanCode.generate()
        val ss = try {
            ServerSocket(0)
        } catch (e: IOException) {
            _state.value = UiState(status = Status.FAILED, message = R.string.lan_err_connect)
            return
        }
        server = ss
        failedLogins = 0
        _state.value = UiState(status = Status.LISTENING, host = host, port = ss.localPort, code = code)
        thread(name = "jisr-lan-accept", isDaemon = true) {
            while (!ss.isClosed) {
                val s = try {
                    ss.accept()
                } catch (e: IOException) {
                    break
                }
                if (failedLogins >= 5) {
                    runCatching { s.close() }
                    continue
                }
                handleIncoming(s, code)
            }
        }
    }

    fun respond(accept: Boolean) {
        approval?.complete(accept)
    }

    private fun handleIncoming(s: Socket, code: String) {
        active = s
        try {
            s.soTimeout = 15_000
            val ch = LanChannel(s, code, false)
            ch.handshake()
            val hello = ch.receive() // a wrong code fails here
            if (hello.type != 'H') throw IOException("protocol")
            failedLogins = 0
            val peer = JSONObject(String(hello.data, Charsets.UTF_8)).optString("name", "?")
            ch.send('H', JSONObject().put("name", deviceName()).toString().toByteArray(Charsets.UTF_8))
            s.soTimeout = 130_000

            val offer = ch.receive()
            if (offer.type != 'O') throw IOException("protocol")
            val arr = JSONObject(String(offer.data, Charsets.UTF_8)).getJSONArray("files")
            val files = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                o.getString("n") to o.getLong("s")
            }
            val total = files.sumOf { it.second }
            _state.update {
                it.copy(status = Status.WAITING, peer = peer, sending = false, pending = LanOffer(peer, files),
                    fileCount = files.size, total = total, done = 0, message = null, canResume = false)
            }
            val fut = CompletableFuture<Boolean>()
            approval = fut
            val ok = try {
                fut.get(120, TimeUnit.SECONDS)
            } catch (e: Exception) {
                false
            }
            approval = null
            _state.update { it.copy(pending = null) }
            if (!ok) {
                runCatching { ch.send('N') }
                _state.update { it.copy(status = Status.LISTENING) }
                return
            }

            // Tell the sender where each file can continue from.
            val offsets = files.map { (name, size) ->
                val part = partFile(name, size)
                val have = if (part.exists()) part.length() else 0L
                if (have in 1 until size) have else {
                    part.delete()
                    0L
                }
            }
            ch.send('A', JSONObject().put("o", JSONArray(offsets)).toString().toByteArray(Charsets.UTF_8))

            var done = offsets.sum()
            _state.update { it.copy(status = Status.TRANSFERRING, done = done) }
            resetSpeed(done)
            for ((index, file) in files.withIndex()) {
                val (name, size) = file
                _state.update { it.copy(fileName = name, fileIndex = index + 1) }
                val header = ch.receive()
                if (header.type != 'F') throw IOException("protocol")
                val off = JSONObject(String(header.data, Charsets.UTF_8)).getLong("o")
                val part = partFile(name, size)
                val md = MessageDigest.getInstance("SHA-256")
                if (off != offsets[index]) throw IOException("protocol")
                if (off > 0) {
                    FileInputStream(part).use { fis ->
                        val buf = ByteArray(CHUNK)
                        var left = off
                        while (left > 0) {
                            val n = fis.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                            if (n < 0) throw IOException("short part")
                            md.update(buf, 0, n)
                            left -= n
                        }
                    }
                }
                var got = off
                FileOutputStream(part, true).use { out ->
                    while (true) {
                        val fr = ch.receive()
                        if (fr.type == 'D') {
                            out.write(fr.data)
                            md.update(fr.data)
                            got += fr.data.size
                            done += fr.data.size
                            progress(done)
                        } else if (fr.type == 'E') {
                            val expected = String(fr.data, Charsets.UTF_8)
                            out.flush()
                            if (got == size && hex(md.digest()) == expected) {
                                break
                            }
                            part.delete()
                            ch.send('X')
                            throw LanError(R.string.lan_err_integrity)
                        } else {
                            throw IOException("protocol")
                        }
                    }
                }
                val finalFile = uniqueFile(ReceiveDirs.root(app), safeName(name))
                if (!part.renameTo(finalFile)) {
                    part.copyTo(finalFile, overwrite = true)
                    part.delete()
                }
                addHistory(finalFile.name, size, false, finalFile.absolutePath)
                ch.send('K')
            }
            progress(done, force = true)
            val z = ch.receive()
            if (z.type == 'Z') ch.send('Z')
            _state.update { it.copy(status = Status.DONE, message = R.string.lan_done, canResume = false) }
        } catch (e: Exception) {
            if (e.message == "auth") failedLogins++
            if (!stopped) {
                val res = (e as? LanError)?.res ?: if (e.message == "auth") R.string.lan_err_auth else R.string.lan_err_lost
                _state.update { it.copy(status = Status.LISTENING, pending = null, message = res) }
            }
        } finally {
            runCatching { s.close() }
            active = null
        }
    }

    // ---------- Sending ----------

    fun send(ctx: Context, host: String, port: Int, rawCode: String, items: List<LanItem>) {
        app = ctx.applicationContext
        val code = LanCode.normalize(rawCode)
        lastSend = SendParams(host, port, code, items)
        runSend()
    }

    /** Tries again with the same phone and files; the receiver tells us where each file can continue from. */
    fun resume(ctx: Context) {
        app = ctx.applicationContext
        if (lastSend != null) runSend()
    }

    private fun runSend() {
        val p = lastSend ?: return
        stopped = false
        val total = p.items.sumOf { it.size }
        _state.value = UiState(
            status = Status.CONNECTING, sending = true, host = p.host, port = p.port,
            fileCount = p.items.size, total = total,
        )
        thread(name = "jisr-lan-send", isDaemon = true) {
            val sock = Socket()
            active = sock
            var stage = 0 // 0 = connecting, 1 = proving the code, 2 = transferring
            try {
                try {
                    sock.connect(InetSocketAddress(p.host, p.port), 8_000)
                } catch (e: IOException) {
                    throw LanError(R.string.lan_err_connect)
                }
                sock.tcpNoDelay = true
                sock.soTimeout = 15_000
                val ch = LanChannel(sock, p.code, true)
                stage = 1
                ch.handshake()
                ch.send('H', JSONObject().put("name", deviceName()).toString().toByteArray(Charsets.UTF_8))
                val hello = try {
                    ch.receive()
                } catch (e: IOException) {
                    throw LanError(R.string.lan_err_auth)
                }
                if (hello.type != 'H') throw LanError(R.string.lan_err_auth)
                val peer = JSONObject(String(hello.data, Charsets.UTF_8)).optString("name", "?")
                stage = 2
                sock.soTimeout = 130_000
                _state.update { it.copy(status = Status.WAITING, peer = peer) }

                val files = JSONArray()
                p.items.forEach { files.put(JSONObject().put("n", it.name).put("s", it.size)) }
                ch.send('O', JSONObject().put("files", files).toString().toByteArray(Charsets.UTF_8))
                val answer = ch.receive()
                if (answer.type == 'N') throw LanError(R.string.lan_err_rejected)
                if (answer.type != 'A') throw IOException("protocol")
                val offs = JSONObject(String(answer.data, Charsets.UTF_8)).getJSONArray("o")
                var done = (0 until p.items.size).sumOf { offs.getLong(it) }
                _state.update { it.copy(status = Status.TRANSFERRING, done = done) }
                resetSpeed(done)

                val resolver = app.contentResolver
                val buf = ByteArray(CHUNK)
                for ((index, item) in p.items.withIndex()) {
                    val off = offs.getLong(index)
                    _state.update { it.copy(fileName = item.name, fileIndex = index + 1) }
                    ch.send('F', JSONObject().put("o", off).toString().toByteArray(Charsets.UTF_8))
                    val pfd = resolver.openFileDescriptor(item.uri, "r") ?: throw LanError(R.string.lan_err_lost)
                    run {
                        ParcelFileDescriptor.AutoCloseInputStream(pfd).use { fis ->
                            val md = MessageDigest.getInstance("SHA-256")
                            var left = off
                            while (left > 0) { // the part the receiver already has still counts for the checksum
                                val n = fis.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                                if (n < 0) throw LanError(R.string.lan_err_size)
                                md.update(buf, 0, n)
                                left -= n
                            }
                            var sent = off
                            while (true) {
                                val n = fis.read(buf)
                                if (n < 0) break
                                md.update(buf, 0, n)
                                ch.send('D', buf, 0, n)
                                sent += n
                                done += n
                                progress(done)
                            }
                            if (sent != item.size) throw LanError(R.string.lan_err_size)
                            ch.send('E', hex(md.digest()).toByteArray(Charsets.UTF_8))
                        }
                    }
                    val r = ch.receive()
                    if (r.type == 'X') throw LanError(R.string.lan_err_integrity)
                    if (r.type != 'K') throw IOException("protocol")
                    addHistory(item.name, item.size, true, "")
                }
                progress(done, force = true)
                ch.send('Z')
                runCatching { ch.receive() }
                _state.update { it.copy(status = Status.DONE, message = R.string.lan_done, canResume = false) }
                lastSend = null
            } catch (e: Exception) {
                if (!stopped) {
                    val res = (e as? LanError)?.res
                        ?: if (stage == 1) R.string.lan_err_auth else R.string.lan_err_lost
                    val resumable = res == R.string.lan_err_lost || res == R.string.lan_err_integrity
                    _state.update { it.copy(status = Status.FAILED, message = res, canResume = resumable, pending = null) }
                }
            } finally {
                runCatching { sock.close() }
                active = null
            }
        }
    }

    // ---------- Stop ----------

    /** Stops listening or sending and goes back to the start. */
    fun stop() {
        stopped = true
        approval?.complete(false)
        runCatching { active?.close() }
        runCatching { server?.close() }
        server = null
        active = null
        _state.value = UiState(historyTick = _state.value.historyTick)
    }

    /** Clears a "done" or "failed" message and returns to the start. */
    fun dismiss() {
        val s = _state.value
        if (s.status == Status.DONE || s.status == Status.FAILED) {
            if (server != null && !(server?.isClosed ?: true)) {
                _state.update { it.copy(status = Status.LISTENING, message = null, canResume = false) }
            } else {
                lastSend = null
                _state.value = UiState(historyTick = s.historyTick)
            }
        }
    }
}
