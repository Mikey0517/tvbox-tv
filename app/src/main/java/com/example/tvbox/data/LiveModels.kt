package com.example.tvbox.data

/** 一个直播频道。 */
data class LiveChannel(
    val name: String,
    val url: String,
    val group: String,
)

/** 直播列表的解析结果。 */
data class LivePlaylist(
    val channels: List<LiveChannel>,
    val format: String,
) {
    val groups: List<String>
        get() {
            val set = LinkedHashSet<String>()
            channels.forEach { if (it.group.isNotBlank()) set.add(it.group) }
            return set.toList()
        }
}
