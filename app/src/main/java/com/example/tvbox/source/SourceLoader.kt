package com.example.tvbox.source

import android.content.Context
import com.example.tvbox.data.TvBoxConfig
import com.example.tvbox.data.TvBoxSite
import com.example.tvbox.data.VodDetail
import com.example.tvbox.data.VodEpisode
import com.example.tvbox.data.VodFlag
import com.example.tvbox.data.SiteHome
import com.example.tvbox.data.VodCategory
import com.example.tvbox.data.VodItem
import com.example.tvbox.spider.SpiderClient
import com.example.tvbox.spider.SpiderProtocol
import com.example.tvbox.data.TvBoxConfigParser
import com.example.tvbox.data.parseFilterJson
import org.json.JSONObject

/**
 * 站点类型分发。type 0/1 直连，type 3 走 Spider 运行时。
 * 所有方法都是阻塞的，调用方负责放到 Dispatchers.IO。
 */
object SourceLoader {

    suspend fun home(context: Context, config: TvBoxConfig, site: TvBoxSite): List<VodItem> = when (site.type) {
        0 -> MacCmsSource.homeXml(site)
        1 -> MacCmsSource.homeJson(site)
        3 -> {
            val raw = callSpider(context, config, site, SpiderProtocol.OP_HOME)
            parseSpiderHome(raw)
        }
        else -> throw IllegalStateException("站点类型 " + site.type + " 暂不支持（WebHome 不在本项目范围内）")
    }

    /** 站点首页：分类 + 推荐内容（type 3 走 spider homeContent，type 0/1 走 CMS 列表接口）。 */
    suspend fun homeWithCategories(
        context: Context,
        config: TvBoxConfig,
        site: TvBoxSite,
    ): SiteHome = when (site.type) {
        0, 1 -> {
            val body = MacCmsSource.homeRaw(site)
            SiteHome(
                categories = MacCmsSource.categoriesFromJson(body),
                items = MacCmsSource.parseItems(body),
            )
        }
        3 -> {
            val raw = callSpider(context, config, site, SpiderProtocol.OP_HOME)
            val items = parseItems(raw)
            android.util.Log.d(
                "TvBoxHome",
                "spider home items=" + items.size + " blankPic=" + items.count { it.pic.isBlank() },
            )
            // TVBox 规范里是 filters，但个别加固包写成 filter，两个都认
            val root = runCatching { JSONObject(raw) }.getOrNull()
            val filters = parseFilterJson(root?.optJSONObject("filters"))
                .ifEmpty { parseFilterJson(root?.optJSONObject("filter")) }
            // 只有部分 spider 会在 homeContent 里返回 filters；没有就当这个站点不支持筛选
            android.util.Log.d(
                "TvBoxHome",
                "spider filters=" + filters.size + " keys=" + filters.keys +
                    " topKeys=" + runCatching { JSONObject(raw).keys().asSequence().toList() }.getOrNull() +
                    " rawHead=" + raw.take(120),
            )
            SiteHome(
                categories = parseCategories(raw),
                items = items,
                filters = filters,
            )
        }
        else -> throw IllegalStateException("站点类型 " + site.type + " 暂不支持")
    }

    /** 某个分类的一页内容。 */
    suspend fun category(
        context: Context,
        config: TvBoxConfig,
        site: TvBoxSite,
        typeId: String,
        page: Int = 1,
        /** 筛选：维度 key -> 选中的值（空 Map = 不筛选） */
        filters: Map<String, String> = emptyMap(),
    ): List<VodItem> = when (site.type) {
        0 -> MacCmsSource.categoryXml(site, typeId, page, filters)
        1 -> MacCmsSource.categoryJson(site, typeId, page, filters)
        3 -> parseItems(
            callSpider(
                context, config, site, SpiderProtocol.OP_CATEGORY,
                tid = typeId, pg = page.toString(), extend = filters,
            ),
        )
        else -> throw IllegalStateException("站点类型 " + site.type + " 暂不支持")
    }

    /** 搜索。 */
    suspend fun search(
        context: Context,
        config: TvBoxConfig,
        site: TvBoxSite,
        keyword: String,
    ): List<VodItem> = when (site.type) {
        0, 1 -> MacCmsSource.searchJson(site, keyword)
        3 -> parseItems(callSpider(context, config, site, SpiderProtocol.OP_SEARCH, name = keyword))
        else -> throw IllegalStateException("站点类型 " + site.type + " 暂不支持")
    }

    private fun parseCategories(raw: String): List<VodCategory> {
        if (raw.isBlank()) return emptyList()
        val array = runCatching { org.json.JSONObject(raw).optJSONArray("class") }.getOrNull() ?: return emptyList()
        val result = ArrayList<VodCategory>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val id = obj.optString("type_id")
            val name = obj.optString("type_name")
            if (id.isNotBlank() && name.isNotBlank()) result.add(VodCategory(id, name))
        }
        return result
    }

    private fun parseItems(raw: String): List<VodItem> {
        if (raw.isBlank()) return emptyList()
        val array = runCatching { org.json.JSONObject(raw).optJSONArray("list") }.getOrNull() ?: return emptyList()
        val result = ArrayList<VodItem>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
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
                ),
            )
        }
        return result
    }

    suspend fun detail(
        context: Context,
        config: TvBoxConfig,
        site: TvBoxSite,
        vodId: String,
        vodName: String = "",
    ): VodDetail =
        when (site.type) {
            0 -> MacCmsSource.detailXml(site, vodId)
            1 -> MacCmsSource.detailJson(site, vodId)
            3 -> {
                val raw = callSpider(
                    context,
                    config,
                    site,
                    SpiderProtocol.OP_DETAIL,
                    vodId = vodId,
                    name = vodName,
                )
                if (raw.isBlank()) {
                    throw IllegalStateException("这个 spider 没返回详情（加固包多半只支持首页列表）")
                }
                val list = JSONObject(raw).optJSONArray("list")
                    ?: throw IllegalStateException("spider detailContent 没有返回 list")
                val obj = list.optJSONObject(0)
                    ?: throw IllegalStateException("spider detailContent list 为空，vodId=" + vodId)
                MacCmsSource.detailFromJsonObject(obj)
            }
            else -> throw IllegalStateException("站点类型 " + site.type + " 暂不支持")
        }

    suspend fun playUrl(
        context: Context,
        config: TvBoxConfig,
        site: TvBoxSite,
        flag: VodFlag,
        episode: VodEpisode,
    ): String = when (site.type) {
        // 直连接口的剧集 url 本身就是播放地址
        0, 1 -> episode.url
        3 -> callSpider(context, config, site, SpiderProtocol.OP_PLAYER, flag = flag.name, url = episode.url)
        else -> throw IllegalStateException("站点类型 " + site.type + " 暂不支持")
    }

    /** 统一走 :spider 子进程；返回 spider 给的原始 JSON / 字符串。 */
    private suspend fun callSpider(
        context: Context,
        config: TvBoxConfig,
        site: TvBoxSite,
        op: String,
        vodId: String = "",
        name: String = "",
        tid: String = "",
        pg: String = "1",
        flag: String = "",
        url: String = "",
        extend: Map<String, String> = emptyMap(),
    ): String {
        val request = SpiderProtocol.request(
            op = op,
            spider = config.spider,
            siteKey = site.key,
            api = site.api,
            ext = site.ext,
            vodId = vodId,
            name = name,
            tid = tid,
            pg = pg,
            flag = flag,
            url = url,
            extend = extend,
        )
        return SpiderClient.call(context, request).getOrThrow()
    }

    private fun parseSpiderHome(raw: String): List<VodItem> {
        if (raw.isBlank()) return emptyList()
        val list = JSONObject(raw).optJSONArray("list") ?: return emptyList()
        val result = ArrayList<VodItem>(list.length())
        for (index in 0 until list.length()) {
            val obj = list.optJSONObject(index) ?: continue
            result.add(
                VodItem(
                    id = obj.optString("vod_id"),
                    name = obj.optString("vod_name"),
                    pic = obj.optString("vod_pic"),
                    remarks = obj.optString("vod_remarks"),
                    year = obj.optString("vod_year"),
                    area = obj.optString("vod_area"),
                    typeName = obj.optString("type_name"),
                ),
            )
        }
        return result
    }
}
