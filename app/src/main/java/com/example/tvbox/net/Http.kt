package com.example.tvbox.net

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * 全站唯一的 HTTP 出口。
 *
 * 为什么从 HttpURLConnection 换成 OkHttp（阶段 3 实测结论）：
 * 同一台设备、同一个 URL，设备上的 curl 1.5 秒拿到 200，
 * 而 HttpURLConnection 直接 SocketTimeout —— 国内网络下 IPv6 先连、
 * Java 那套 HTTP 栈没有 Happy Eyeballs 回退，热点网络尤其容易卡死。
 * OkHttp 自带 IPv4/IPv6 竞速与连接池，且 spider jar 里的第三方代码本来
 * 就按 okhttp3 的类编译，宿主引 OkHttp 也是一举两得。
 */
object Http {

    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"

    /**
     * 只用 IPv4 解析。
     *
     * 家里宽带是动态 IPv6 前缀（RA 有效期 ~24 分钟就变），DDNS 写进 AAAA 的地址很快失效，
     * 客户端拿到过期 AAAA 会白等连接超时（真机上就是「浏览器能开、App 报无法解析」）。
     * 解析时优先取 A 记录；实在只有 AAAA 才退回系统结果。
     */
    private val ipv4FirstDns = object : okhttp3.Dns {
        override fun lookup(hostname: String): List<java.net.InetAddress> {
            val all = okhttp3.Dns.SYSTEM.lookup(hostname)
            val v4 = all.filterIsInstance<java.net.Inet4Address>()
            return if (v4.isNotEmpty()) v4 else all
        }
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(ipv4FirstDns)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .callTimeout(45, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    /**
     * 图片加载专用客户端（Coil 用它）。
     *
     * 豆瓣图床（`*.doubanio.com`）对没有 Referer 的请求直接返回 418，
     * 海报就只剩占位首字；这里统一补 UA + 豆瓣 Referer，其它图床不受影响。
     */
    val imageClient: OkHttpClient by lazy {
        client.newBuilder()
            .addInterceptor { chain ->
                val request = chain.request()
                val builder = request.newBuilder()
                if (request.header("User-Agent") == null) builder.header("User-Agent", USER_AGENT)
                if (request.header("Referer") == null) {
                    val host = request.url.host
                    if (host.endsWith("doubanio.com") || host.endsWith("douban.com")) {
                        builder.header("Referer", "https://movie.douban.com/")
                    }
                }
                chain.proceed(builder.build())
            }
            .build()
    }

    /**
     * 普通 GET。
     *
     * timeoutMs > 0 时走「短超时客户端」：服务器地址自动检测要逐个试候选地址，
     * 局域网不可达时必须几秒内失败，不能等默认的 45 秒 callTimeout。
     */
    fun get(
        url: String,
        headers: Map<String, String>? = null,
        userAgent: String? = null,
        timeoutMs: Long = 0L,
    ): String {
        val request = baseRequest(url, headers, "GET", null, null, userAgent).build()
        val httpClient = if (timeoutMs > 0) probeClient(timeoutMs) else client
        return callWith(httpClient, url, request) { it.string() }
    }

    /** 条件请求结果：304 时 body 为 null。 */
    data class Conditional(val code: Int, val body: String?, val etag: String?)

    /**
     * 条件 GET：带上上次的 ETag，服务端配置没变会回 304（不传 body）。
     * 这里不把 304 当错误，也不重试（配置拉取失败时上层有兜底）。
     */
    fun getConditional(url: String, etag: String?): Conditional {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json, text/plain, */*")
            .get()
        if (!etag.isNullOrBlank()) builder.header("If-None-Match", etag)
        return client.newCall(builder.build()).execute().use { response ->
            val body = if (response.code == 304) null else response.body.string()
            Conditional(response.code, body, response.header("ETag"))
        }
    }

    /**
     * 带重试的 GET：公网 + 家庭网络偶发解析/连接超时时重试几次，
     * 避免一次抖动就让配置加载直接失败（真机上出现过：浏览器能开、App 直接超时）。
     */
    fun getRetry(
        url: String,
        headers: Map<String, String>? = null,
        userAgent: String? = null,
        attempts: Int = 3,
        /** 单次请求上限（0 = 默认 45 秒）。搜索这种要卡时间的调用传它，别让阻塞调用拖过协程超时。 */
        timeoutMs: Long = 0L,
    ): String {
        var last: Exception? = null
        for (i in 1..attempts) {
            try {
                return get(url, headers, userAgent, timeoutMs)
            } catch (e: Exception) {
                last = e
                // 4xx/5xx 不重试；只有连不上/超时才重试
                if (e is HttpException && e.code > 0) throw e
                if (i < attempts) Thread.sleep(400L * i)
            }
        }
        throw last ?: IllegalStateException("请求失败：" + url)
    }

    /** 探测用短超时客户端：连接/读/整次调用压到同一个上限。 */
    private fun probeClient(timeoutMs: Long): OkHttpClient =
        client.newBuilder()
            .connectTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .build()

    fun getBytes(url: String, headers: Map<String, String>? = null): ByteArray {
        val request = baseRequest(url, headers, "GET", null).build()
        return call(url, request) { it.bytes() }
    }

    /**
     * 流式下载到文件，边下边回报进度（0f..1f）。
     * 更新弹窗的按钮要当进度条用，所以需要真实进度而不是一句"下载中"。
     */
    fun download(
        url: String,
        target: java.io.File,
        headers: Map<String, String>? = null,
        onProgress: (Float) -> Unit = {},
    ): java.io.File {
        val request = baseRequest(url, headers, "GET", null).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("下载失败：HTTP " + response.code)
            val total = response.body.contentLength()
            val buffer = ByteArray(64 * 1024)
            var done = 0L
            target.parentFile?.mkdirs()
            java.io.FileOutputStream(target).use { out ->
                response.body.byteStream().use { input ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        done += read
                        if (total > 0) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
                out.flush()
            }
        }
        return target
    }

    fun post(url: String, body: String?, contentType: String? = null): String {
        val mediaType = (contentType ?: "application/json; charset=utf-8").toMediaType()
        return execute(url, null, "POST", body ?: "", mediaType)
    }

    private fun execute(
        url: String,
        headers: Map<String, String>?,
        method: String,
        body: String?,
        mediaType: okhttp3.MediaType?,
        userAgent: String? = null,
    ): String {
        val request = baseRequest(url, headers, method, body, mediaType, userAgent).build()
        return call(url, request) { it.string() }
    }

    private fun baseRequest(
        url: String,
        headers: Map<String, String>?,
        method: String,
        body: String?,
        mediaType: okhttp3.MediaType? = null,
        userAgent: String? = null,
    ): Request.Builder {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent ?: USER_AGENT)
            .header("Accept", "application/json, text/plain, */*")
        headers?.forEach { (key, value) -> builder.header(key, value) }
        if (method == "POST") {
            builder.post((body ?: "").toRequestBody(mediaType))
        } else {
            builder.get()
        }
        return builder
    }

    private fun <T> call(url: String, request: Request, reader: (okhttp3.ResponseBody) -> T): T =
        callWith(client, url, request, reader)

    private fun <T> callWith(
        httpClient: OkHttpClient,
        url: String,
        request: Request,
        reader: (okhttp3.ResponseBody) -> T,
    ): T {
        try {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val snippet = runCatching { response.body.string().take(200) }.getOrDefault("")
                    // 4xx/5xx 必须把 URL 打出来：不然只看到 "HTTP 400" 根本不知道是哪个参数错了
                    android.util.Log.e("TvBoxHttp", url + " -> HTTP " + response.code + " " + snippet.take(160))
                    throw HttpException(response.code, snippet)
                }
                return reader(response.body)
            }
        } catch (e: HttpException) {
            throw e
        } catch (e: java.net.SocketTimeoutException) {
            throw logAndWrap(url, e, "连接超时，配置源没有响应（网络或源站太慢）")
        } catch (e: java.net.UnknownHostException) {
            throw logAndWrap(url, e, "域名解析失败，检查地址拼写")
        } catch (e: javax.net.ssl.SSLException) {
            throw logAndWrap(url, e, "TLS 握手失败（证书或协议不兼容）")
        } catch (e: java.io.IOException) {
            val raw = e.message.orEmpty()
            val friendly = when {
                raw.contains("unexpected end of stream") || e is java.io.EOFException ->
                    "连接被对端断开：目标端口没有服务，或被防火墙/代理拦截"
                raw.contains("Connection refused", ignoreCase = true) -> "连接被拒绝：目标端口没有服务"
                else -> "网络请求失败：" + raw.ifBlank { e.javaClass.simpleName }
            }
            throw logAndWrap(url, e, friendly)
        }
    }

    private fun logAndWrap(url: String, e: Throwable, friendly: String): HttpException {
        android.util.Log.e("TvBoxHttp", url + " -> " + e.javaClass.name + ": " + e.message, e)
        return HttpException(0, friendly)
    }
}

class HttpException(val code: Int, val detail: String) :
    Exception(
        // code <= 0 表示请求根本没走到 HTTP 层（DNS/超时/断连），此时不要再拼 "HTTP 0"
        if (code > 0) "HTTP " + code + " · " + detail else detail,
    )
