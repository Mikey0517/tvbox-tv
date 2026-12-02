package com.example.tvbox.net

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder

/**
 * 内置推送服务（和参考 App 一样跑在 9978）。
 *
 * 电视上敲长地址很难受，所以这里开一个极简 HTTP 服务：
 *   电视弹窗显示二维码 → 手机扫码打开网页 → 粘贴地址点「推送到电视」
 *   → 本机收到后再写进设置、界面立刻生效。
 *
 * 只处理两个请求：GET /（表单页）、POST /push（url=...），收到即回调，
 * 关掉弹窗就 stop()，不常驻端口。
 */
class PushServer(
    private val title: String,
    private val port: Int = 9978,
    private val onUrl: (String) -> Unit,
) {

    private var job: Job? = null

    /** 给二维码用的地址，形如 http://192.168.1.5:9978 */
    val address: String
        get() = "http://" + localIpv4() + ":" + port

    fun start(scope: CoroutineScope) {
        if (job != null) return
        job = scope.launch(Dispatchers.IO) {
            val server = runCatching { ServerSocket(port) }.getOrNull() ?: return@launch
            try {
                while (isActive) {
                    val socket = runCatching { server.accept() }.getOrNull() ?: break
                    launch { runCatching { handle(socket) } }
                }
            } finally {
                runCatching { server.close() }
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    private fun handle(socket: Socket) {
        socket.use { client ->
            client.soTimeout = 5000
            val reader = BufferedReader(InputStreamReader(client.getInputStream(), Charsets.UTF_8))
            val requestLine = reader.readLine().orEmpty()
            val method = requestLine.substringBefore(' ').uppercase()
            val headers = HashMap<String, String>()
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                val idx = line.indexOf(':')
                if (idx > 0) headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
            }

            val out = client.getOutputStream()
            if (method == "POST") {
                val length = headers["content-length"]?.toIntOrNull() ?: 0
                val buffer = CharArray(length.coerceAtLeast(0))
                var read = 0
                while (read < length) {
                    val step = reader.read(buffer, read, length - read)
                    if (step <= 0) break
                    read += step
                }
                val body = String(buffer, 0, read)
                val url = body.split('&')
                    .firstNotNullOfOrNull { pair ->
                        if (pair.substringBefore('=') == "url") {
                            URLDecoder.decode(pair.substringAfter('=', ""), "UTF-8")
                        } else {
                            null
                        }
                    }
                    .orEmpty()
                if (url.isNotBlank()) onUrl(url.trim())
                respond(out, "<h2>✅ 已推送到电视，可以关闭这个页面了</h2>")
            } else {
                respond(out, formHtml())
            }
        }
    }

    private fun respond(out: OutputStream, body: String) {
        val html = """<!doctype html><html><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>$title</title>
<style>
body{background:#1f1f1f;color:#eee;font-family:-apple-system,sans-serif;margin:0;padding:24px}
h1{font-size:18px;font-weight:600;margin:0 0 6px}
p{color:#aaa;font-size:13px;margin:0 0 16px}
textarea{width:100%;box-sizing:border-box;height:120px;border-radius:8px;border:1px solid #444;
background:#2b2b2b;color:#eee;padding:12px;font-size:15px}
button{margin-top:14px;width:100%;padding:14px;border:0;border-radius:8px;
background:#3aa0b8;color:#fff;font-size:16px;font-weight:600}
</style></head><body>
$body
</body></html>"""
        val bytes = html.toByteArray(Charsets.UTF_8)
        val head = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\n" +
            "Content-Length: " + bytes.size + "\r\nConnection: close\r\n\r\n"
        out.write(head.toByteArray(Charsets.UTF_8))
        out.write(bytes)
        out.flush()
    }

    private fun formHtml(): String = """
        <h1>推送到电视：$title</h1>
        <p>在下面粘贴地址，点按钮后电视端会立刻保存并生效。</p>
        <form method="post" action="/push">
          <textarea name="url" placeholder="http://..."></textarea>
          <button type="submit">推送到电视</button>
        </form>
    """.trimIndent()

    private fun localIpv4(): String {
        val fallback = "127.0.0.1"
        return runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<Inet4Address>()
                .firstOrNull { it.isSiteLocalAddress }
                ?.hostAddress
                ?: fallback
        }.getOrDefault(fallback)
    }
}
