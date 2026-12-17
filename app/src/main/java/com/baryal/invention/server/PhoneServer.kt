package com.baryal.invention.server

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.os.Build
import android.os.Environment
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.baryal.invention.R
import com.baryal.invention.ai.Ai
import com.baryal.invention.core.Notifications
import com.baryal.invention.core.Perms
import com.baryal.invention.core.Prefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.net.URLConnection
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.Executors

/**
 * Turns the phone into a small web server on your Wi-Fi:
 *  - a file page to download and upload files from any browser
 *  - an OpenAI-compatible AI relay (/v1/chat/completions) so tools like opencode can use your AI key
 * Every request needs the access code shown in the app.
 */
class PhoneServer : Service() {
    companion object {
        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running
        val log = MutableStateFlow<List<String>>(emptyList())

        fun start(ctx: Context) = ContextCompat.startForegroundService(ctx, Intent(ctx, PhoneServer::class.java))
        fun stop(ctx: Context) = ctx.stopService(Intent(ctx, PhoneServer::class.java))

        fun token(): String {
            if (Prefs.serverToken.value.isBlank()) {
                val chars = "abcdefghjkmnpqrstuvwxyz23456789"
                Prefs.serverToken.value = (1..8).map { chars.random() }.joinToString("")
            }
            return Prefs.serverToken.value
        }

        fun ip(ctx: Context): String? {
            val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return null
            val lp = cm.getLinkProperties(cm.activeNetwork) ?: return null
            return lp.linkAddresses.map { it.address }.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }?.hostAddress
        }

        fun root(ctx: Context): File =
            if (Perms.hasAllFiles(ctx)) Environment.getExternalStorageDirectory()
            else File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "Server").apply { mkdirs() }

        private fun addLog(s: String) {
            log.value = (log.value + s).takeLast(40)
        }
    }

    private var socket: ServerSocket? = null
    private val pool = Executors.newCachedThreadPool()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        val n = NotificationCompat.Builder(this, Notifications.CH_OVERLAY)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Phone Server is running")
            .setContentText("http://${ip(this) ?: "phone"}:${Prefs.serverPort.value}")
            .setOngoing(true)
            .setContentIntent(Notifications.openAppIntent(this))
            .build()
        ServiceCompat.startForeground(this, 80, n, if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
        token()
        try {
            val ss = ServerSocket()
            ss.reuseAddress = true
            ss.bind(InetSocketAddress(Prefs.serverPort.value))
            socket = ss
            _running.value = true
            addLog("Server started on port ${Prefs.serverPort.value}")
            Thread {
                while (!ss.isClosed) {
                    val client = try { ss.accept() } catch (_: Exception) { break }
                    pool.execute { handle(client) }
                }
            }.start()
        } catch (e: Exception) {
            addLog("Couldn't start: ${e.message}")
            stopSelf()
        }
    }

    override fun onDestroy() {
        try { socket?.close() } catch (_: Exception) {}
        pool.shutdownNow()
        _running.value = false
        addLog("Server stopped")
        super.onDestroy()
    }

    // ------------------------------------------------------------------ HTTP
    private class Req(val method: String, val path: String, val query: Map<String, String>, val headers: Map<String, String>, val body: InputStream)

    private fun readLine(input: InputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val b = input.read()
            if (b == -1) return if (sb.isEmpty()) null else sb.toString()
            if (b == '\n'.code) return sb.toString().trimEnd('\r')
            sb.append(b.toChar())
            if (sb.length > 8192) return null
        }
    }

    private fun parse(input: InputStream): Req? {
        val first = readLine(input) ?: return null
        val parts = first.split(" ")
        if (parts.size < 2) return null
        val headers = mutableMapOf<String, String>()
        while (true) {
            val l = readLine(input) ?: break
            if (l.isEmpty()) break
            val i = l.indexOf(':')
            if (i > 0) headers[l.substring(0, i).trim().lowercase()] = l.substring(i + 1).trim()
        }
        val full = parts[1]
        val path = URLDecoder.decode(full.substringBefore('?'), "UTF-8")
        val query = full.substringAfter('?', "").split('&').filter { it.contains('=') }
            .associate { URLDecoder.decode(it.substringBefore('='), "UTF-8") to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
        return Req(parts[0], path, query, headers, input)
    }

    private fun send(out: OutputStream, code: Int, type: String, body: ByteArray, extra: String = "") {
        val status = mapOf(200 to "OK", 302 to "Found", 400 to "Bad Request", 401 to "Unauthorized", 403 to "Forbidden", 404 to "Not Found", 500 to "Error")[code] ?: "OK"
        out.write("HTTP/1.1 $code $status\r\nContent-Type: $type\r\nContent-Length: ${body.size}\r\nConnection: close\r\nAccess-Control-Allow-Origin: *\r\n$extra\r\n".toByteArray())
        out.write(body)
        out.flush()
    }

    private fun handle(client: Socket) {
        client.use { s ->
            try {
                s.soTimeout = 60_000
                val input = BufferedInputStream(s.getInputStream())
                val out = s.getOutputStream()
                val req = parse(input) ?: return
                val token = token()
                val auth = req.query["k"] ?: req.headers["authorization"]?.removePrefix("Bearer ")?.trim() ?: req.headers["x-api-key"]
                addLog("${req.method} ${req.path.take(60)}")
                if (req.method == "OPTIONS") {
                    send(out, 200, "text/plain", ByteArray(0), "Access-Control-Allow-Headers: *\r\nAccess-Control-Allow-Methods: GET, POST, OPTIONS\r\n"); return
                }
                if (auth != token) {
                    send(out, 401, "text/html; charset=utf-8", page("Access code needed", "<p>Open the link shown in the Heros app (it includes <code>?k=…</code>).</p>").toByteArray())
                    return
                }
                when {
                    req.path.startsWith("/v1/") -> if (Prefs.serverAi.value) relay(req, out) else send(out, 403, "application/json", """{"error":{"message":"AI relay is off in Heros"}}""".toByteArray())
                    !Prefs.serverFiles.value -> send(out, 403, "text/html; charset=utf-8", page("Files are off", "<p>Turn on file sharing in Heros.</p>").toByteArray())
                    req.method == "POST" && req.path == "/upload" -> upload(req, out, token)
                    else -> browse(req, out, token)
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun page(title: String, body: String) = """<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>${esc(title)}</title>
<style>body{font-family:-apple-system,Segoe UI,Roboto,Inter,sans-serif;background:#000;color:#eee;margin:0;padding:24px;max-width:900px}a{color:#6cb4ff;text-decoration:none}
.row{display:flex;justify-content:space-between;padding:10px 12px;border-bottom:1px solid #1c1c1e}.row:hover{background:#111}.muted{color:#888;font-size:13px}
h1{font-weight:600;letter-spacing:-.5px}.box{background:#111;border:1px solid #222;border-radius:14px;padding:14px;margin:16px 0}button,input[type=file]{color:#eee}
button{background:#0a84ff;border:0;border-radius:10px;padding:9px 16px;color:#fff;font-weight:600}</style></head><body><h1>${esc(title)}</h1>$body<p class="muted">Served by Heros on your phone</p></body></html>"""

    private fun browse(req: Req, out: OutputStream, token: String) {
        val root = root(this).canonicalFile
        val target = File(root, req.path.removePrefix("/")).canonicalFile
        if (!target.path.startsWith(root.path)) { send(out, 403, "text/plain", "Forbidden".toByteArray()); return }
        if (!target.exists()) { send(out, 404, "text/plain", "Not found".toByteArray()); return }
        if (target.isFile) {
            val type = URLConnection.guessContentTypeFromName(target.name) ?: "application/octet-stream"
            out.write("HTTP/1.1 200 OK\r\nContent-Type: $type\r\nContent-Length: ${target.length()}\r\nContent-Disposition: inline; filename=\"${target.name.replace("\"", "")}\"\r\nConnection: close\r\n\r\n".toByteArray())
            target.inputStream().use { it.copyTo(out, 1 shl 16) }
            out.flush()
            return
        }
        val rel = target.path.removePrefix(root.path).trimStart('/')
        fun link(p: String) = "/" + p.split('/').filter { it.isNotEmpty() }.joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") } + "?k=$token"
        val items = (target.listFiles() ?: emptyArray()).filter { !it.name.startsWith(".") }.sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() })
        val sb = StringBuilder()
        if (rel.isNotEmpty()) sb.append("<div class=row><a href=\"${link(rel.substringBeforeLast('/', ""))}\">⬆ Up</a></div>")
        items.take(2000).forEach { f ->
            val p = if (rel.isEmpty()) f.name else "$rel/${f.name}"
            val size = if (f.isFile) String.format(java.util.Locale.US, "%.1f MB", f.length() / 1048576.0) else ""
            sb.append("<div class=row><a href=\"${link(p)}\">${if (f.isDirectory) "📁 " else ""}${esc(f.name)}</a><span class=muted>$size</span></div>")
        }
        val upload = """<div class=box><b>Upload to this folder</b><br><br><input type=file id=f multiple> <button onclick="up()">Upload</button> <span id=s class=muted></span></div>
<script>async function up(){const fs=document.getElementById('f').files;const s=document.getElementById('s');for(const f of fs){s.textContent='Uploading '+f.name+'…';
await fetch('/upload?k=$token&dir='+encodeURIComponent('${esc(rel)}')+'&name='+encodeURIComponent(f.name),{method:'POST',body:f});}s.textContent='Done';location.reload();}</script>"""
        send(out, 200, "text/html; charset=utf-8", page(if (rel.isEmpty()) "Your phone" else rel.substringAfterLast('/'), upload + sb.toString()).toByteArray())
    }

    private fun upload(req: Req, out: OutputStream, token: String) {
        val root = root(this).canonicalFile
        val dir = File(root, req.query["dir"].orEmpty()).canonicalFile
        val name = req.query["name"]?.substringAfterLast('/')?.ifBlank { null } ?: run { send(out, 400, "text/plain", "Missing name".toByteArray()); return }
        if (!dir.path.startsWith(root.path)) { send(out, 403, "text/plain", "Forbidden".toByteArray()); return }
        val len = req.headers["content-length"]?.toLongOrNull() ?: -1L
        dir.mkdirs()
        val f = File(dir, name)
        f.outputStream().use { o ->
            val buf = ByteArray(1 shl 16)
            var left = len
            while (left != 0L) {
                val n = req.body.read(buf, 0, if (left < 0) buf.size else minOf(buf.size.toLong(), left).toInt())
                if (n <= 0) break
                o.write(buf, 0, n)
                if (left > 0) left -= n
            }
        }
        addLog("Uploaded ${f.name}")
        send(out, 200, "text/plain", "OK".toByteArray())
    }

    /** Forwards OpenAI-style requests to the AI set up in Heros, streaming the answer back. */
    private fun relay(req: Req, out: OutputStream) {
        val base = Ai.baseUrl()
        if (req.path == "/v1/models") {
            val model = Prefs.aiModel.value
            send(out, 200, "application/json", """{"object":"list","data":[{"id":"$model","object":"model","owned_by":"heros"}]}""".toByteArray())
            return
        }
        val len = req.headers["content-length"]?.toIntOrNull() ?: 0
        val body = ByteArray(len)
        var read = 0
        while (read < len) { val n = req.body.read(body, read, len - read); if (n <= 0) break; read += n }
        val c = URL(base + req.path.removePrefix("/v1")).openConnection() as HttpURLConnection
        c.requestMethod = req.method
        c.connectTimeout = 15_000
        c.readTimeout = 180_000
        c.setRequestProperty("Content-Type", "application/json")
        Prefs.aiKey.value.trim().takeIf { it.isNotEmpty() }?.let { c.setRequestProperty("Authorization", "Bearer $it") }
        if (len > 0) { c.doOutput = true; c.outputStream.use { it.write(body, 0, read) } }
        val code = c.responseCode
        val type = c.contentType ?: "application/json"
        val stream = (if (code in 200..299) c.inputStream else c.errorStream) ?: run { send(out, 500, "text/plain", "No response".toByteArray()); return }
        out.write("HTTP/1.1 $code OK\r\nContent-Type: $type\r\nConnection: close\r\nCache-Control: no-cache\r\nAccess-Control-Allow-Origin: *\r\n\r\n".toByteArray())
        stream.use { input ->
            val buf = ByteArray(4096)
            while (true) { val n = input.read(buf); if (n <= 0) break; out.write(buf, 0, n); out.flush() }
        }
        c.disconnect()
        addLog("AI relay → $code")
    }
}
