package com.example.tvbox.source

import android.content.Context
import com.example.tvbox.data.TvBoxConfig
import com.example.tvbox.data.TvBoxSite
import com.example.tvbox.data.VodDetail
import com.example.tvbox.data.VodEpisode
import com.example.tvbox.data.VodFlag
import com.example.tvbox.data.VodItem
import com.example.tvbox.spider.SpiderClient
import com.example.tvbox.spider.SpiderProtocol
import com.example.tvbox.data.TvBoxConfigParser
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
        flag: String = "",
        url: String = "",
    ): String {
        val request = SpiderProtocol.request(
            op = op,
            spider = config.spider,
            siteKey = site.key,
            api = site.api,
            ext = site.ext,
            vodId = vodId,
            name = name,
            flag = flag,
            url = url,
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
