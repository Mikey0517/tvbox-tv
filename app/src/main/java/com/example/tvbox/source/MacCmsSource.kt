package com.example.tvbox.source

import com.example.tvbox.data.TvBoxSite
import com.example.tvbox.data.VodDetail
import com.example.tvbox.data.VodEpisode
import com.example.tvbox.data.VodFlag
import com.example.tvbox.data.VodItem
import com.example.tvbox.net.Http
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import android.util.Xml
import java.io.StringReader

/**
 * 苹果 CMS 系接口（TVBox 的 type 0 = XML，type 1 = JSON）。
 *
 * 这两个类型不需要任何运行时，直接 HTTP 拿数据：
 *   列表：{api}?ac=videolist&pg=1        或 {api}?ac=list
 *   详情：{api}?ac=detail&ids={id}
 * 返回字段是 vod_id / vod_name / vod_pic / vod_remarks / vod_play_from / vod_play_url 这一套。
 */
object MacCmsSource {

    private const val FLAG_SEPARATOR = "\$\$\$"
    private const val EPISODE_SEPARATOR = "#"
    private const val URL_SEPARATOR = "\$"

    // ---------------- type 1: JSON ----------------

    /** 首页原始 JSON（要同时拿 class 分类和 list 内容）。 */
    fun homeRaw(site: TvBoxSite): String = Http.getRetry(listUrl(site.api, page = 1))

    /** 从原始 JSON 里取 list。 */
    fun parseItems(body: String): List<VodItem> = parseJsonList(body)

    fun homeJson(site: TvBoxSite): List<VodItem> {
        val body = Http.getRetry(listUrl(site.api, page = 1))
        return parseJsonList(body)
    }

    fun categoryJson(
        site: TvBoxSite,
        typeId: String,
        page: Int,
        filters: Map<String, String> = emptyMap(),
    ): List<VodItem> {
        val body = Http.getRetry(listUrl(site.api, page = page, typeId = typeId, filters = filters))
        return parseJsonList(body)
    }

    fun detailJson(site: TvBoxSite, vodId: String): VodDetail {
        val body = Http.getRetry(detailUrl(site.api, vodId))
        val list = JSONObject(body).optJSONArray("list")
            ?: throw IllegalStateException("详情接口没有返回 list 字段")
        val item = list.optJSONObject(0) ?: throw IllegalStateException("详情接口 list 为空，vodId=" + vodId)
        return detailFromJsonObject(item)
    }

    private fun parseJsonList(body: String): List<VodItem> {
        val root = runCatching { JSONObject(body) }.getOrElse {
            throw IllegalStateException("接口返回的不是 JSON 对象：" + body.take(120))
        }
        val array = root.optJSONArray("list") ?: return emptyList()
        val result = ArrayList<VodItem>(array.length())
        for (index in 0 until array.length()) {
            val obj = array.optJSONObject(index) ?: continue
            val id = obj.optString("vod_id").ifBlank { obj.optString("id") }
            if (id.isBlank()) continue
            result.add(
                VodItem(
                    id = id,
                    name = obj.optString("vod_name"),
                    pic = obj.optString("vod_pic"),
                    remarks = obj.optString("vod_remarks"),
                    year = obj.optString("vod_year"),
                    area = obj.optString("vod_area"),
                    typeName = obj.optString("type_name"),
                    // 聚合后端会带 vod_src（非凡影视/百度影视/无尽影视），普通 CMS 没有就留空
                    sourceLabel = obj.optString("vod_src").takeIf { it.isNotBlank() },
                ),
            )
        }
        return result
    }

    fun detailFromJsonObject(obj: JSONObject): VodDetail {
        val from = obj.optString("vod_play_from")
        val url = obj.optString("vod_play_url")
        return VodDetail(
            id = obj.optString("vod_id"),
            name = obj.optString("vod_name"),
            pic = obj.optString("vod_pic"),
            content = obj.optString("vod_content").ifBlank { obj.optString("vod_blurb") },
            year = obj.optString("vod_year"),
            area = obj.optString("vod_area"),
            typeName = obj.optString("type_name"),
            flags = splitPlay(from, url),
            actors = obj.optString("vod_actor").ifBlank { obj.optString("vod_actors") },
        )
    }

    // ---------------- type 0: XML ----------------

    fun homeXml(site: TvBoxSite): List<VodItem> {
        val body = Http.getRetry(listUrl(site.api, page = 1))
        return parseXmlList(body)
    }

    fun categoryXml(
        site: TvBoxSite,
        typeId: String,
        page: Int,
        filters: Map<String, String> = emptyMap(),
    ): List<VodItem> {
        val body = Http.getRetry(listUrl(site.api, page = page, typeId = typeId, filters = filters))
        return parseXmlList(body)
    }

    fun detailXml(site: TvBoxSite, vodId: String): VodDetail {
        val body = Http.getRetry(detailUrl(site.api, vodId))
        return parseXmlDetail(body)
    }

    private fun parseXmlList(body: String): List<VodItem> {
        val result = ArrayList<VodItem>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(body))
        var event = parser.eventType
        var id = ""
        var name = ""
        var pic = ""
        var remarks = ""
        var year = ""
        var area = ""
        var typeName = ""
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "video") {
                id = ""; name = ""; pic = ""; remarks = ""; year = ""; area = ""; typeName = ""
            }
            if (event == XmlPullParser.START_TAG) {
                val tag = parser.name
                if (tag == "id" || tag == "vod_id") id = parser.nextTextSafely()
                if (tag == "name" || tag == "vod_name") name = parser.nextTextSafely()
                if (tag == "pic" || tag == "vod_pic") pic = parser.nextTextSafely()
                if (tag == "note" || tag == "vod_remarks") remarks = parser.nextTextSafely()
                if (tag == "year" || tag == "vod_year") year = parser.nextTextSafely()
                if (tag == "area" || tag == "vod_area") area = parser.nextTextSafely()
                if (tag == "type" || tag == "type_name") typeName = parser.nextTextSafely()
            }
            if (event == XmlPullParser.END_TAG && parser.name == "video" && id.isNotBlank()) {
                result.add(VodItem(id, name, pic, remarks, year, area, typeName))
            }
            event = parser.next()
        }
        return result
    }

    private fun parseXmlDetail(body: String): VodDetail {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(body))
        var event = parser.eventType
        var id = ""; var name = ""; var pic = ""; var content = ""
        var year = ""; var area = ""; var typeName = ""; var actors = ""
        val flags = ArrayList<VodFlag>()
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "id", "vod_id" -> id = parser.nextTextSafely()
                    "name", "vod_name" -> name = parser.nextTextSafely()
                    "pic", "vod_pic" -> pic = parser.nextTextSafely()
                    "des", "vod_content" -> content = parser.nextTextSafely()
                    "year", "vod_year" -> year = parser.nextTextSafely()
                    "area", "vod_area" -> area = parser.nextTextSafely()
                    "type", "type_name" -> typeName = parser.nextTextSafely()
                    "actor", "vod_actor" -> actors = parser.nextTextSafely()
                    "dd" -> {
                        val flagName = parser.getAttributeValue(null, "flag").orEmpty()
                        flags.addAll(splitPlay(flagName, parser.nextTextSafely()))
                    }
                }
            }
            event = parser.next()
        }
        return VodDetail(id, name, pic, content, year, area, typeName, flags, actors)
    }

    private fun XmlPullParser.nextTextSafely(): String = try {
        nextText().trim()
    } catch (e: Exception) {
        ""
    }

    // ---------------- 公共 ----------------

    /** 解析接口返回里的 class 数组（分类）。 */
    fun categoriesFromJson(body: String): List<com.example.tvbox.data.VodCategory> {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
        val array = root.optJSONArray("class") ?: return emptyList()
        val result = ArrayList<com.example.tvbox.data.VodCategory>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val id = obj.optString("type_id").ifBlank { obj.optString("type_pid") }
            val name = obj.optString("type_name")
            if (id.isNotBlank() && name.isNotBlank()) {
                result.add(com.example.tvbox.data.VodCategory(id, name))
            }
        }
        return result
    }

    /** type 1 的搜索：多数 CMS 支持 ac=videolist&wd=关键词。 */
    /**
     * 搜索。主流 CMS 两种写法都认，但个别站只认其中一种：
     * 先 ac=videolist&wd=（老接口），空了再试 TVBox 规范的 ac=detail&wd=。
     */
    fun searchJson(site: TvBoxSite, keyword: String): List<VodItem> {
        val kw = java.net.URLEncoder.encode(keyword, "UTF-8")
        // 单次 8 秒 + 最多 2 次：搜索有整体预算，别让一次阻塞调用把协程超时拖穿
        val first = runCatching {
            parseJsonList(Http.getRetry(buildUrl(site.api, "ac=videolist&wd=" + kw), attempts = 2, timeoutMs = 12_000))
        }.getOrDefault(emptyList())
        if (first.isNotEmpty()) return first
        return runCatching {
            parseJsonList(Http.getRetry(buildUrl(site.api, "ac=detail&wd=" + kw), attempts = 1, timeoutMs = 12_000))
        }.getOrDefault(emptyList())
    }

    /** 把 vod_play_from / vod_play_url 拆成「线路 -> 集列表」。 */
    fun splitPlay(playFrom: String, playUrl: String): List<VodFlag> {
        if (playUrl.isBlank()) return emptyList()
        val fromParts = playFrom.split(FLAG_SEPARATOR)
        val urlParts = playUrl.split(FLAG_SEPARATOR)
        val flags = ArrayList<VodFlag>(urlParts.size)
        urlParts.forEachIndexed { index, part ->
            val episodes = part.split(EPISODE_SEPARATOR)
                .filter { it.isNotBlank() }
                .map { episode ->
                    val name = episode.substringBefore(URL_SEPARATOR)
                    val url = episode.substringAfter(URL_SEPARATOR, "")
                    VodEpisode(name = name.ifBlank { "正片" }, url = url)
                }
                .filter { it.url.isNotBlank() }
            if (episodes.isNotEmpty()) {
                val flagName = fromParts.getOrNull(index)?.takeIf { it.isNotBlank() } ?: ("线路" + (index + 1))
                flags.add(VodFlag(flagName, episodes))
            }
        }
        return flags
    }

    /** api 已经带 ? 时用 &，否则用 ?。 */
    fun buildUrl(api: String, query: String): String {
        val separator = if (api.contains('?')) '&' else '?'
        return api + separator + query
    }

    /**
     * 列表地址。
     * 坑：不少源本身就把 ac=list 写在 api 里（...?ac=list），
     * 再拼一个 ac=videolist 会出现两个 ac 参数，部分 CMS 只认第一个，直接返回空列表。
     * 所以只在 api 里没有 ac= 时才补 ac=videolist。
     */
    fun listUrl(
        api: String,
        page: Int,
        typeId: String? = null,
        filters: Map<String, String> = emptyMap(),
    ): String {
        val params = ArrayList<String>()
        if (!api.contains("ac=")) params.add("ac=videolist")
        if (!typeId.isNullOrBlank()) params.add("t=" + typeId)
        params.add("pg=" + page)
        // 筛选：TVBox 的约定就是按维度 key 直接当查询参数（如 &year=2024&area=大陆）
        filters.forEach { (key, value) ->
            if (value.isNotBlank()) {
                params.add(key + "=" + java.net.URLEncoder.encode(value, "UTF-8"))
            }
        }
        return buildUrl(api, params.joinToString("&"))
    }

    fun detailUrl(api: String, vodId: String): String {
        return if (api.contains("ac=")) {
            // api 里已有 ac=list 之类，那就只补 detail 相关参数；CMS 通常以最后一个 ac 为准，
            // 因此把 ac=detail 放在最前面，兼容"只认第一个"的实现。
            buildUrl(api, "ac=detail&ids=" + vodId)
        } else {
            buildUrl(api, "ac=detail&ids=" + vodId)
        }
    }

    fun parseJsonArrayToItems(json: JSONArray): List<VodItem> = buildList {
        for (i in 0 until json.length()) {
            val o = json.optJSONObject(i) ?: continue
            add(
                VodItem(
                    id = o.optString("vod_id"),
                    name = o.optString("vod_name"),
                    pic = o.optString("vod_pic"),
                    remarks = o.optString("vod_remarks"),
                    year = "",
                    area = "",
                    typeName = "",
                ),
            )
        }
    }
}
