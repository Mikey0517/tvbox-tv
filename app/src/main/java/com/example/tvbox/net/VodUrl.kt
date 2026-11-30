package com.example.tvbox.net

/**
 * TVBox 的 `url@Header=Value@Header2=Value2` 约定。
 *
 * 蜘蛛站返回的海报常见这种串：
 *   https://img2.doubanio.com/view/photo/s_ratio_poster/public/p2922758741.jpg@Referer=https://movie.douban.com/@User-Agent=Mozilla/5.0 ...
 * `@` 后面根本不是 URL，而是要随请求一起带上的请求头。
 * 原样丢给 Coil 就是 HTTP 400（豆瓣图床），海报只剩片名首字。
 * 播放地址同理：不把这个头透传给 ExoPlayer，m3u8 也会 403。
 */
data class UrlWithHeaders(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
)

fun splitUrlHeaders(raw: String): UrlWithHeaders {
    if (raw.isBlank()) return UrlWithHeaders("")
    val parts = raw.split("@")
    val url = parts.first().trim()
    if (parts.size == 1) return UrlWithHeaders(url)
    val headers = LinkedHashMap<String, String>()
    for (index in 1 until parts.size) {
        val segment = parts[index].trim()
        if (segment.isEmpty()) continue
        val equals = segment.indexOf('=')
        if (equals <= 0) continue
        val name = segment.substring(0, equals).trim()
        val value = segment.substring(equals + 1).trim()
        if (name.isNotEmpty() && value.isNotEmpty()) headers[name] = value
    }
    return UrlWithHeaders(url, headers)
}
