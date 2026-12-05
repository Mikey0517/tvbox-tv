package com.example.tvbox.data

import android.content.Context
import com.example.tvbox.ui.pinyinInitialsOf
import java.io.File

/**
 * 「片名 + 拼音首字母」索引的本地缓存。
 * 2600 多条片名在电视盒子上现算要好几秒，所以算一次落盘，重启直接读。
 */
object PinyinIndexCache {

    private const val FILE_NAME = "pinyin_index.tsv"
    /** 片子会一直新增，索引放太久就不新鲜了。 */
    private const val TTL_MS = 6L * 60 * 60 * 1000

    fun load(context: Context): List<Pair<String, String>> {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists()) return emptyList()
        if (System.currentTimeMillis() - file.lastModified() > TTL_MS) return emptyList()
        return runCatching {
            file.readLines().mapNotNull { line ->
                val tab = line.indexOf('\t')
                if (tab <= 0) null else line.take(tab) to line.substring(tab + 1)
            }.filter { it.first.isNotBlank() && it.second.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    fun save(context: Context, index: List<Pair<String, String>>) {
        runCatching {
            File(context.filesDir, FILE_NAME)
                .writeText(index.joinToString("\n") { it.first + "\t" + it.second })
        }
    }

    /** 片名 -> 首字母，丢掉算不出首字母的（纯英文/数字/符号）。 */
    fun build(names: List<String>): List<Pair<String, String>> {
        if (names.isEmpty()) return emptyList()
        val initials = pinyinInitialsOf(names)
        return names.mapIndexed { index, name -> name to initials.getOrElse(index) { "" } }
            .filter { it.first.isNotBlank() && it.second.isNotBlank() }
    }
}
