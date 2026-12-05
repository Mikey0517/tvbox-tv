package com.example.tvbox.data

/** 列表页的一条影片（对应 TVBox 的 vod_* 字段）。 */
data class VodItem(
    val id: String,
    val name: String,
    val pic: String,
    val remarks: String,
    val year: String,
    val area: String,
    val typeName: String,
    /** 数据来自哪个源站（后端 vod_src，例如「非凡影视」）；spider 源没有这个字段 */
    val sourceLabel: String? = null,
)

/** 详情页：一部片 + 多条播放线路。 */
data class VodDetail(
    val id: String,
    val name: String,
    val pic: String,
    val content: String,
    val year: String,
    val area: String,
    val typeName: String,
    val flags: List<VodFlag>,
    /** 演员表（CMS 的 vod_actor，逗号分隔）。 */
    val actors: String = "",
) {
    val firstEpisode: VodEpisode?
        get() = flags.firstOrNull()?.episodes?.firstOrNull()
}

/** 一条线路（TVBox 里的 vod_play_from 的一段）。 */
data class VodFlag(
    val name: String,
    val episodes: List<VodEpisode>,
)

/** 一集：name 用于列表显示，url 是播放地址或（解析型站点的）待解析字符串。 */
data class VodEpisode(
    val name: String,
    val url: String,
)


/** TVBox 的分类（homeContent 里的 class 数组）。 */
data class VodCategory(
    val typeId: String,
    val name: String,
)

/** 站点首页：分类列表 + 首页推荐内容 + 分类筛选定义（spider 的 homeContent 会带 filters）。 */
data class SiteHome(
    val categories: List<VodCategory>,
    val items: List<VodItem>,
    val filters: Map<String, List<FilterGroup>> = emptyMap(),
)
