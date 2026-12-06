package com.example.tvbox.data

import android.content.Context

/**
 * 播放进度记忆：按「归一化片名 + 第几集」存，**跨源通用**。
 *
 * 同一个片子在不同站点/源站里名字可能差几个标点、集数名字也不一样（第01集 / 01 / 正片），
 * 所以键只看「去掉标点空白的片名」和「这一集在该线路里的序号」，
 * 这样在自建源看到第 5 分钟，换别的源的同一部片也从第 5 分钟开始。
 *
 * 用 SharedPreferences 是为了能同步读：打开播放器时要立刻拿到续播位置。
 */
class PlayPosStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("tvbox_play_pos", Context.MODE_PRIVATE)

    /** 续播位置（毫秒）；没记录过返回 0。 */
    fun read(name: String, episodeIndex: Int): Long {
        if (name.isBlank()) return 0L
        return prefs.getLong(key(name, episodeIndex), 0L)
    }

    /** 记进度；传 0 表示这一集看完了，把记录清掉（下次从头播）。 */
    fun save(name: String, episodeIndex: Int, positionMs: Long) {
        if (name.isBlank()) return
        if (positionMs <= 0L) {
            prefs.edit().remove(key(name, episodeIndex)).apply()
            return
        }
        prefs.edit().putLong(key(name, episodeIndex), positionMs).apply()
    }

    private fun key(name: String, episodeIndex: Int): String =
        normalize(name) + "#" + episodeIndex.coerceAtLeast(0)

    /** 归一化：去空白、去常见标点、忽略大小写——不同源的名字常常只差这些。 */
    private fun normalize(name: String): String =
        name.lowercase()
            .replace(Regex("[\\s　]+"), "")
            .replace(Regex("[·:：,，.。!！?？'\"“”‘’()（）\\[\\]【】<>《》\\-—_/\\\\|]+"), "")
            .trim()
}
