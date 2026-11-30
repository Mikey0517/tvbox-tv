package com.example.tvbox.source

import com.example.tvbox.data.LiveChannel
import com.example.tvbox.data.LivePlaylist

/**
 * 直播列表解析：m3u/m3u8 与 txt（diyp 风格）两种格式。
 *
 * m3u:
 *   #EXTM3U
 *   #EXTINF:-1 tvg-name="CCTV1" group-title="央视",CCTV-1 综合
 *   http://xxx/cctv1.m3u8
 *
 * txt:
 *   央视,#genre#
 *   CCTV-1 综合,http://xxx/cctv1.m3u8
 *   ...
 *   卫视,#genre#
 *   湖南卫视,http://xxx/hunan.m3u8
 */
object LiveParser {

    fun parse(text: String): LivePlaylist {
        val trimmed = text.trim()
        return when {
            trimmed.startsWith("#EXTM3U", ignoreCase = true) ||
                trimmed.contains("#EXTINF", ignoreCase = true) -> LivePlaylist(parseM3u(text), "m3u")
            else -> LivePlaylist(parseTxt(text), "txt")
        }
    }

    private fun parseM3u(text: String): List<LiveChannel> {
        val result = ArrayList<LiveChannel>()
        var pendingName = ""
        var pendingGroup = ""
        text.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            when {
                line.isEmpty() -> Unit
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    pendingGroup = attributeOf(line, "group-title").ifBlank { attributeOf(line, "tvg-group") }
                    pendingName = line.substringAfterLast(',').trim()
                }
                line.startsWith("#") -> Unit
                else -> {
                    if (pendingName.isNotBlank()) {
                        result.add(LiveChannel(name = pendingName, url = line, group = pendingGroup))
                        pendingName = ""
                        pendingGroup = ""
                    } else {
                        // 没有 EXTINF 的裸地址，用文件名兜底
                        result.add(LiveChannel(name = line.substringAfterLast('/'), url = line, group = ""))
                    }
                }
            }
        }
        return dedupe(result)
    }

    private fun parseTxt(text: String): List<LiveChannel> {
        val result = ArrayList<LiveChannel>()
        var currentGroup = ""
        text.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEach
            if (line.contains("#genre#", ignoreCase = true)) {
                currentGroup = line.substringBefore("#genre#").trim().trimEnd(',')
                return@forEach
            }
            // 频道行：名称,地址（地址里可能有多个备用，用 # 分隔）
            val commaIndex = line.indexOf(',')
            if (commaIndex <= 0) return@forEach
            val name = line.substring(0, commaIndex).trim()
            val urls = line.substring(commaIndex + 1).trim()
            if (name.isEmpty() || urls.isEmpty()) return@forEach
            urls.split('#')
                .map { it.trim() }
                .filter { it.startsWith("http", ignoreCase = true) || it.startsWith("rtp", ignoreCase = true) || it.startsWith("rtsp", ignoreCase = true) }
                .forEach { url ->
                    result.add(LiveChannel(name = name, url = url, group = currentGroup))
                }
        }
        return dedupe(result)
    }

    private fun attributeOf(extInf: String, key: String): String {
        val marker = key + "=\""
        val start = extInf.indexOf(marker, ignoreCase = true)
        if (start < 0) return ""
        val valueStart = start + marker.length
        val end = extInf.indexOf('"', valueStart)
        return if (end > valueStart) extInf.substring(valueStart, end) else ""
    }

    private fun dedupe(channels: List<LiveChannel>): List<LiveChannel> {
        val seen = HashSet<String>()
        return channels.filter { channel ->
            val key = channel.name + "|" + channel.url
            seen.add(key)
        }
    }
}
