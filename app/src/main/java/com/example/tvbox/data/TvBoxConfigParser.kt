package com.example.tvbox.data

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * TVBox 配置解析器。
 *
 * 用 org.json 而不是代码生成式反序列化，原因很实际：TVBox 生态的配置字段极不规范——
 * lives 可能是字符串也可能是数组、group 可能是 "电影,剧集" 这种逗号拼接、
 * 站点字段在不同作者手里叫法不一。手写容错解析比 dataclass 映射稳得多，
 * 而且 org.json 是 Android 平台自带，不额外引依赖。
 */
object TvBoxConfigParser {

    fun parse(text: String): TvBoxConfig {
        val cleaned = text.removePrefix("\uFEFF").trim()
        if (cleaned.isEmpty()) {
            throw IllegalArgumentException("配置内容为空，检查 URL 是否指向一个 JSON 文件")
        }
        val root = try {
            JSONObject(cleaned)
        } catch (e: JSONException) {
            throw IllegalArgumentException(
                "配置不是合法 JSON：" + (e.message ?: "解析失败") + "；开头内容 " + cleaned.take(80),
            )
        }

        val sites = parseSites(root)
        val livesElement = root.opt("lives")
        val livesUrl = if (livesElement is String) livesElement else ""
        val lives = if (livesElement is JSONArray) parseLives(livesElement) else emptyList()

        if (sites.isEmpty() && lives.isEmpty() && livesUrl.isBlank()) {
            throw IllegalArgumentException("JSON 解析成功，但没有任何 sites / lives，这个地址可能不是 TVBox 配置")
        }

        return TvBoxConfig(
            sites = sites,
            lives = lives,
            livesUrl = livesUrl,
            parses = parseParses(root),
            spider = root.optString("spider"),
            wallpaper = root.optString("wallpaper"),
            logo = root.optString("logo"),
            flags = parseStringArray(root.optJSONArray("flags")),
            rawJson = cleaned,
        )
    }

    private fun parseSites(root: JSONObject): List<TvBoxSite> {
        val array = root.optJSONArray("sites") ?: return emptyList()
        val result = ArrayList<TvBoxSite>(array.length())
        for (index in 0 until array.length()) {
            val obj = array.optJSONObject(index) ?: continue
            if (obj.optInt("hide", 0) == 1) continue
            val name = obj.optString("name").ifBlank { obj.optString("key") }
            if (name.isBlank()) continue

            val key = obj.optString("key").ifBlank { name }
            val groupRaw = obj.optString("group")
            val groups = groupRaw
                .split(',', '，', '|')
                .map { it.trim() }
                .filter { it.isNotEmpty() }

            result.add(
                TvBoxSite(
                    key = key,
                    name = name,
                    type = obj.optInt("type", 0),
                    api = obj.optString("api"),
                    groups = groups,
                    jar = obj.optString("jar"),
                    // ext 在不同配置里可能是字符串，也可能是 JSON 对象/数组（如 {"Cloud-drive":"tvfan"}），
                    // spider 的 init(context, ext) 一律按字符串收，所以对象要序列化回去
                    ext = jsonishString(obj.opt("ext")),
                    playerType = obj.optString("playerType"),
                    searchable = obj.optInt("searchable", 0) == 1,
                    quickSearch = obj.optInt("quickSearch", 1) == 1,
                    filterable = obj.optBoolean("filter", false) || obj.has("filter"),
                    rawJson = obj.toString(),
                    filters = parseFilterJson(obj.optJSONObject("filter")),
                ),
            )
        }
        return result
    }

    /** 把任意 JSON 值的 ext 变成 spider 需要的字符串形式。 */
    private fun jsonishString(value: Any?): String = when (value) {
        null, JSONObject.NULL -> ""
        is String -> value
        else -> value.toString()
    }

    private fun parseLives(array: JSONArray): List<TvBoxLive> {
        val result = ArrayList<TvBoxLive>(array.length())
        for (index in 0 until array.length()) {
            when (val item = array.opt(index)) {
                is JSONObject -> {
                    val name = item.optString("name").ifBlank { item.optString("group") }
                    val url = item.optString("url")
                    if (name.isBlank()) continue
                    result.add(
                        TvBoxLive(
                            name = name,
                            url = url,
                            group = item.optString("group"),
                            api = item.optString("api"),
                            ext = item.optString("ext"),
                            ua = item.optString("ua"),
                            playerType = item.optString("playerType"),
                        ),
                    )
                }
                // 少数配置里 lives 数组元素直接是 URL 字符串
                is String -> if (item.isNotBlank()) {
                    result.add(
                        TvBoxLive(
                            name = item.substringAfterLast('/').ifBlank { item },
                            url = item,
                            group = "",
                            api = "",
                            ext = "",
                            ua = "",
                            playerType = "",
                        ),
                    )
                }
                else -> Unit
            }
        }
        return result
    }

    private fun parseParses(root: JSONObject): List<TvBoxParse> {
        val array = root.optJSONArray("parses") ?: return emptyList()
        val result = ArrayList<TvBoxParse>(array.length())
        for (index in 0 until array.length()) {
            val obj = array.optJSONObject(index) ?: continue
            val url = obj.optString("url")
            if (url.isBlank()) continue
            // type 在不同配置里可能是 1 / "1" / 缺失，统一转成 Int? 就行，不用 when
            val typeElement = obj.opt("type")
            val type = (typeElement as? Number)?.toInt()
                ?: (typeElement as? String)?.toIntOrNull()
            result.add(
                TvBoxParse(
                    name = obj.optString("name"),
                    type = type,
                    url = url,
                    ext = obj.optString("ext"),
                ),
            )
        }
        return result
    }

    private fun parseStringArray(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val result = ArrayList<String>(array.length())
        for (index in 0 until array.length()) {
            val value = array.optString(index)
            if (value.isNotBlank()) result.add(value)
        }
        return result
    }
}