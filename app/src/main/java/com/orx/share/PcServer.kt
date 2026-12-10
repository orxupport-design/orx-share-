package com.orx.share

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * A tiny web server so a computer on the SAME Wi-Fi can open a page in its browser to
 * download the files chosen on the phone and to upload files to the phone.
 *
 * Safety: every action needs the one-time [pin] shown on the phone, five wrong codes lock the server,
 * downloads are only the files the user chose (by number, never by path), and uploads can only land
 * in the app's own "Received" folder under a cleaned-up name.
 */
class PcServer(
    private val ctx: Context,
    private val pin: String,
    private val files: () -> List<PickedFile>,
    /** Called when a transfer finished: name, size, and true when the phone SENT it to the computer. */
    private val onTransfer: (String, Long, Boolean) -> Unit,
) {
    @Volatile private var server: ServerSocket? = null
    private val pool = Executors.newCachedThreadPool()
    private val open = ConcurrentHashMap.newKeySet<Socket>()
    private val fails = AtomicInteger(0)

    val locked: Boolean get() = fails.get() >= MAX_FAILS

    /** Starts listening and returns the port. Throws if no port is free. */
    fun start(): Int {
        var last: IOException? = null
        for (port in 8080..8090) {
            try {
                val s = ServerSocket(port)
                server = s
                pool.execute { acceptLoop(s) }
                return port
            } catch (e: IOException) {
                last = e
            }
        }
        throw last ?: IOException("No free port")
    }

    fun stop() {
        runCatching { server?.close() }
        server = null
        open.forEach { runCatching { it.close() } }
        open.clear()
        pool.shutdownNow()
    }

    private fun acceptLoop(s: ServerSocket) {
        while (!s.isClosed) {
            val c = try {
                s.accept()
            } catch (e: Exception) {
                break
            }
            open.add(c)
            try {
                pool.execute {
                    try {
                        handle(c)
                    } catch (e: Exception) {
                        // A browser that disconnects half way is normal; nothing to report.
                    } finally {
                        open.remove(c)
                        runCatching { c.close() }
                    }
                }
            } catch (e: Exception) {
                runCatching { c.close() }
                break
            }
        }
    }

    // ---------- Requests ----------

    private fun handle(c: Socket) {
        c.soTimeout = 30_000
        val input = BufferedInputStream(c.getInputStream(), 16 * 1024)
        val out = c.getOutputStream()

        val head = readHead(input) ?: return
        val lines = head.split("\r\n")
        val parts = lines[0].split(" ")
        if (parts.size < 3) return
        val method = parts[0]
        val target = parts[1]
        val headers = HashMap<String, String>()
        for (l in lines.drop(1)) {
            val i = l.indexOf(':')
            if (i > 0) headers[l.substring(0, i).trim().lowercase()] = l.substring(i + 1).trim()
        }
        val path = target.substringBefore('?')
        val query = parseQuery(target.substringAfter('?', ""))

        if (method == "GET" && path == "/") {
            respond(out, 200, "text/html; charset=utf-8", PAGE.toByteArray(Charsets.UTF_8))
            return
        }

        val isApi = path == "/api/list" || path.startsWith("/dl/") || path == "/up"
        if (!isApi) {
            respond(out, 404, "text/plain", "Not found".toByteArray())
            return
        }
        if (locked) {
            respond(out, 429, "text/plain", "Locked".toByteArray())
            return
        }
        val given = headers["x-pin"] ?: query["pin"] ?: ""
        if (!MessageDigest.isEqual(given.toByteArray(), pin.toByteArray())) {
            fails.incrementAndGet()
            respond(out, 403, "text/plain", "Wrong code".toByteArray())
            return
        }

        when {
            method == "GET" && path == "/api/list" -> {
                val arr = JSONArray()
                files().forEachIndexed { i, f ->
                    arr.put(JSONObject().put("i", i).put("name", f.name).put("size", f.size))
                }
                respond(out, 200, "application/json; charset=utf-8", JSONObject().put("files", arr).toString().toByteArray())
            }
            method == "GET" && path.startsWith("/dl/") -> download(out, path.removePrefix("/dl/"))
            method == "POST" && path == "/up" -> upload(out, input, headers, query["name"])
            else -> respond(out, 405, "text/plain", "Method not allowed".toByteArray())
        }
    }

    private fun download(out: OutputStream, indexText: String) {
        val file = indexText.toIntOrNull()?.let { files().getOrNull(it) }
        if (file == null) {
            respond(out, 404, "text/plain", "Not found".toByteArray())
            return
        }
        val stream = try {
            ctx.contentResolver.openInputStream(file.uri)
        } catch (e: Exception) {
            null
        }
        if (stream == null) {
            respond(out, 404, "text/plain", "Not found".toByteArray())
            return
        }
        stream.use { s ->
            val encoded = URLEncoder.encode(file.name, "UTF-8").replace("+", "%20")
            val sb = StringBuilder("HTTP/1.1 200 OK\r\n")
            sb.append("Content-Type: application/octet-stream\r\n")
            sb.append("Content-Disposition: attachment; filename*=UTF-8''").append(encoded).append("\r\n")
            if (file.size > 0) sb.append("Content-Length: ").append(file.size).append("\r\n")
            sb.append("Cache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nConnection: close\r\n\r\n")
            out.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
            var total = 0L
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = s.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                total += n
            }
            out.flush()
            onTransfer(file.name, total, true)
        }
    }

    private fun upload(out: OutputStream, input: InputStream, headers: Map<String, String>, rawName: String?) {
        val length = headers["content-length"]?.toLongOrNull()
        if (length == null || length < 0) {
            respond(out, 411, "text/plain", "Length required".toByteArray())
            return
        }
        val dir = ReceiveDirs.root(ctx)
        val cleaned = cleanName(rawName)
        var target = File(dir, cleaned)
        val base = target.nameWithoutExtension
        val ext = target.extension.let { if (it.isEmpty()) "" else ".$it" }
        var n = 1
        while (target.exists()) {
            target = File(dir, "${base}_$n$ext")
            n++
        }
        val tmp = File(dir, "${target.name}.part")
        try {
            tmp.outputStream().use { o ->
                val buf = ByteArray(64 * 1024)
                var left = length
                while (left > 0) {
                    val r = input.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                    if (r < 0) throw IOException("Connection closed")
                    o.write(buf, 0, r)
                    left -= r
                }
            }
            if (!tmp.renameTo(target)) throw IOException("Could not save the file")
        } catch (e: Exception) {
            tmp.delete()
            respond(out, 500, "text/plain", "Upload failed".toByteArray())
            return
        }
        onTransfer(target.name, length, false)
        respond(out, 200, "application/json", JSONObject().put("name", target.name).toString().toByteArray())
    }

    // ---------- Helpers ----------

    /** The file name must never contain folders or odd characters. */
    private fun cleanName(raw: String?): String {
        val name = File((raw ?: "").replace('\\', '/')).name
            .filter { it.code >= 32 && it != '/' && it != ':' }
            .trim()
            .take(150)
        return name.ifBlank { "from_computer_${System.currentTimeMillis()}" }
    }

    private fun readHead(input: InputStream): String? {
        val sb = StringBuilder()
        while (sb.length < MAX_HEAD) {
            val b = input.read()
            if (b < 0) return null
            sb.append(b.toChar())
            if (sb.length >= 4 && sb.endsWith("\r\n\r\n")) return sb.substring(0, sb.length - 4)
        }
        return null
    }

    private fun parseQuery(q: String): Map<String, String> {
        val map = HashMap<String, String>()
        if (q.isEmpty()) return map
        for (pair in q.split('&')) {
            val i = pair.indexOf('=')
            val k = if (i < 0) pair else pair.substring(0, i)
            val v = if (i < 0) "" else pair.substring(i + 1)
            try {
                map[URLDecoder.decode(k, "UTF-8")] = URLDecoder.decode(v, "UTF-8")
            } catch (e: Exception) {
                // Ignore a badly encoded pair.
            }
        }
        return map
    }

    private fun respond(out: OutputStream, code: Int, type: String, body: ByteArray) {
        val text = when (code) {
            200 -> "OK"
            403 -> "Forbidden"
            404 -> "Not Found"
            405 -> "Method Not Allowed"
            411 -> "Length Required"
            429 -> "Too Many Requests"
            else -> "Error"
        }
        val head = "HTTP/1.1 $code $text\r\nContent-Type: $type\r\nContent-Length: ${body.size}\r\n" +
            "Cache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nConnection: close\r\n\r\n"
        out.write(head.toByteArray(Charsets.ISO_8859_1))
        out.write(body)
        out.flush()
    }

    companion object {
        private const val MAX_FAILS = 5
        private const val MAX_HEAD = 16 * 1024

        /** Addresses a computer on the same Wi-Fi / hotspot can use to reach this phone. */
        fun localIps(): List<String> =
            try {
                Collections.list(NetworkInterface.getNetworkInterfaces())
                    .filter { it.isUp && !it.isLoopback }
                    .filter { n ->
                        val name = n.name.lowercase()
                        name.startsWith("wlan") || name.startsWith("ap") || name.startsWith("swlan") ||
                            name.startsWith("softap") || name.startsWith("eth")
                    }
                    .flatMap { Collections.list(it.inetAddresses) }
                    .filterIsInstance<Inet4Address>()
                    .filter { it.isSiteLocalAddress }
                    .mapNotNull { it.hostAddress }
            } catch (e: Exception) {
                emptyList()
            }

        private val PAGE = """<!doctype html><html><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1"><title>orx share</title>
<style>
body{font-family:system-ui,sans-serif;background:#0B1020;color:#E8ECFF;margin:0;padding:24px;max-width:720px;margin:auto}
h1{background:linear-gradient(90deg,#00E5FF,#7C4DFF);-webkit-background-clip:text;background-clip:text;color:transparent}
.card{background:#141B33;border-radius:16px;padding:16px;margin:16px 0}
input,button{font-size:16px;padding:10px 14px;border-radius:12px;border:0}
input[type=text]{background:#0B1020;color:#E8ECFF;border:1px solid #2a3560}
button{background:#7C4DFF;color:#fff;cursor:pointer}
a{color:#00E5FF}.row{display:flex;justify-content:space-between;gap:12px;padding:8px 0;border-bottom:1px solid #1f2850}
.muted{color:#8E98BD;font-size:13px}#drop{border:2px dashed #2a3560;border-radius:16px;padding:24px;text-align:center}
#drop.on{border-color:#00E5FF}
</style></head><body>
<h1>orx share</h1>
<div id="login" class="card"><div>Enter the code shown on the phone / أدخل الرمز الظاهر على الهاتف</div>
<p><input type="text" id="pin" inputmode="numeric" maxlength="8" autofocus> <button onclick="go()">OK</button></p>
<div id="err" class="muted"></div></div>
<div id="app" style="display:none">
<div class="card"><b>Files on the phone / ملفات الهاتف</b><div id="list" class="muted"></div></div>
<div class="card"><b>Send to the phone / إرسال إلى الهاتف</b>
<div id="drop">Drop files here / اسحب الملفات هنا<br><br><input type="file" id="f" multiple></div>
<div id="up"></div></div>
</div>
<script>
var PIN="";
function api(path,cb){var x=new XMLHttpRequest();x.open("GET",path);x.setRequestHeader("X-Pin",PIN);
x.onload=function(){cb(x.status,x.responseText)};x.onerror=function(){cb(0,"")};x.send()}
function size(n){if(n<=0)return"";var u=["B","KB","MB","GB"],i=0;while(n>=1024&&i<3){n/=1024;i++}return n.toFixed(i?1:0)+" "+u[i]}
function go(){PIN=document.getElementById("pin").value.trim();
api("/api/list",function(s,t){
if(s==200){document.getElementById("login").style.display="none";document.getElementById("app").style.display="block";show(JSON.parse(t))}
else document.getElementById("err").textContent=s==429?"Locked. Stop and start sharing again on the phone.":(s==0?"Cannot reach the phone":"Wrong code / الرمز غير صحيح")})}
function show(d){var l=document.getElementById("list");l.innerHTML="";
if(!d.files.length){l.textContent="Choose files in the Files tab on the phone / اختر ملفات من تبويب الملفات في الهاتف";return}
d.files.forEach(function(f){var r=document.createElement("div");r.className="row";
var a=document.createElement("a");a.href="/dl/"+f.i+"?pin="+encodeURIComponent(PIN);a.textContent=f.name;a.setAttribute("download",f.name);
var s=document.createElement("span");s.className="muted";s.textContent=size(f.size);r.appendChild(a);r.appendChild(s);l.appendChild(r)})}
function send(file){var box=document.getElementById("up");var line=document.createElement("div");line.className="row";
var nm=document.createElement("span");nm.textContent=file.name;var st=document.createElement("span");st.className="muted";st.textContent="0%";
line.appendChild(nm);line.appendChild(st);box.appendChild(line);
var x=new XMLHttpRequest();x.open("POST","/up?name="+encodeURIComponent(file.name));x.setRequestHeader("X-Pin",PIN);
x.upload.onprogress=function(e){if(e.lengthComputable)st.textContent=Math.round(e.loaded*100/e.total)+"%"};
x.onload=function(){st.textContent=x.status==200?"OK":"Failed"};x.onerror=function(){st.textContent="Failed"};x.send(file)}
function many(fs){for(var i=0;i<fs.length;i++)send(fs[i])}
document.getElementById("f").onchange=function(){many(this.files);this.value=""};
var dz=document.getElementById("drop");
dz.ondragover=function(e){e.preventDefault();dz.className="on"};dz.ondragleave=function(){dz.className=""};
dz.ondrop=function(e){e.preventDefault();dz.className="";many(e.dataTransfer.files)};
document.getElementById("pin").onkeydown=function(e){if(e.key=="Enter")go()};
</script></body></html>"""
    }
}
