package com.example.tvbox.source

import com.example.tvbox.data.LiveChannel
import com.example.tvbox.data.LivePlaylist
import com.example.tvbox.data.TvBoxLive
import com.example.tvbox.net.Http

/**
 * 拉取并解析一路直播源。阻塞调用，调用方放 IO 线程。
 * 很多直播源按 UA 限流，配置里的 ua 字段要透传。
 */
object LiveLoader {

    fun load(source: TvBoxLive): LivePlaylist {
        if (source.url.isBlank()) throw IllegalArgumentException("这路直播源没有 url")
        val text = Http.get(source.url, headersFor(source))
        val playlist = LiveParser.parse(text)
        if (playlist.channels.isEmpty()) {
            throw IllegalStateException(
                "解析到 0 个频道（格式 " + playlist.format + "），返回内容开头：" + text.take(80),
            )
        }
        return playlist
    }

    fun headersFor(source: TvBoxLive): Map<String, String> =
        if (source.ua.isNotBlank()) mapOf("User-Agent" to source.ua) else emptyMap()

    fun headersFor(channel: LiveChannel, source: TvBoxLive?): Map<String, String> =
        if (source != null && source.ua.isNotBlank()) mapOf("User-Agent" to source.ua) else emptyMap()
}
