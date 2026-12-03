package com.example.tvbox.data

/**
 * TVBox 配置的本地模型。
 *
 * 原则：只解析当前阶段用得上的字段，但把「原始 JSON 片段」一并留着。
 * 阶段 3 的 Spider 运行时需要把站点原始对象（含 ext/filter 等）原样交给 csp_ 类，
 * 提前丢掉字段会让后面很难补。
 */
data class TvBoxSite(
    val key: String,
    val name: String,
    /** 0=XML 接口，1=JSON 接口，3=Spider，4=WebHome（本项目不支持） */
    val type: Int,
    val api: String,
    val groups: List<String>,
    val jar: String,
    val ext: String,
    val playerType: String,
    val searchable: Boolean,
    val quickSearch: Boolean,
    val filterable: Boolean,
    /** 原始站点 JSON，阶段 3 交给 spider */
    val rawJson: String,
    /** 分类筛选定义：typeId -> 维度列表（配置里没有 filter 就是空 Map） */
    val filters: Map<String, List<FilterGroup>> = emptyMap(),
)

/** 一个筛选维度（年代 / 地区 / 类型 …）。 */
data class FilterGroup(
    val key: String,
    val name: String,
    val values: List<FilterValue>,
)

/** 维度里的一个可选值：name 显示用，value 是请求里真正要传的值。 */
data class FilterValue(
    val name: String,
    val value: String,
)

data class TvBoxLive(
    val name: String,
    val url: String,
    val group: String,
    val api: String,
    val ext: String,
    val ua: String,
    val playerType: String,
)

data class TvBoxParse(
    val name: String,
    val type: Int?,
    val url: String,
    val ext: String,
)

data class TvBoxConfig(
    val sites: List<TvBoxSite>,
    val lives: List<TvBoxLive>,
    /** lives 为字符串时，它是一个远程直播列表地址（阶段 4 再去拉） */
    val livesUrl: String,
    val parses: List<TvBoxParse>,
    /** 形如 "http://host/spider.jar;md5;ABCDEF..." */
    val spider: String,
    val wallpaper: String,
    val logo: String,
    val flags: List<String>,
    val rawJson: String,
) {
    /** 站点分组，按出现顺序去重；空分组的站点归到「未分组」。 */
    val groups: List<String>
        get() {
            val result = LinkedHashSet<String>()
            sites.forEach { site ->
                if (site.groups.isEmpty()) {
                    result.add(UNGROUPED)
                } else {
                    site.groups.forEach { result.add(it) }
                }
            }
            return result.toList()
        }

    companion object {
        const val UNGROUPED = "未分组"
    }
}

/** 站点类型的中文标签，用于列表右侧的小角标。 */
fun TvBoxSite.typeLabel(): String = when (type) {
    0 -> "XML"
    1 -> "JSON"
    3 -> "SPIDER"
    4 -> "WEB"
    else -> "T" + type
}

/** 阶段 2 只区分「能直接请求」和「需要 spider」，用于给用户一个心理预期。 */
fun TvBoxSite.supportLabel(): String = when (type) {
    0, 1 -> "直连接口"
    3 -> "Spider 运行时（阶段 3）"
    4 -> "WebHome，本项目不支持"
    else -> "未知类型"
}
