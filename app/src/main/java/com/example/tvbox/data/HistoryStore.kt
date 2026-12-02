package com.example.tvbox.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import org.json.JSONArray

private val Context.historyDataStore: DataStore<Preferences> by preferencesDataStore(name = "tvbox_history")

/**
 * 配置源 / 直播源的使用历史（设置页那两个「历史」按钮用）。
 *
 * 存成 JSON 数组字符串，最多 [MAX] 条，新的排前面、去重。
 */
class HistoryStore(context: Context) {

    private val dataStore = context.applicationContext.historyDataStore

    suspend fun configHistory(): List<String> = read(KEY_CONFIG)

    suspend fun addConfig(url: String) {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return
        write(KEY_CONFIG, listOf(trimmed) + read(KEY_CONFIG).filterNot { it == trimmed })
    }

    suspend fun liveHistory(): List<String> = read(KEY_LIVE)

    /** entries 形如 "名字|url"，按 url 去重。 */
    suspend fun addLives(entries: List<String>) {
        if (entries.isEmpty()) return
        val urls = entries.map { it.substringAfterLast('|') }.toSet()
        val kept = read(KEY_LIVE).filterNot { it.substringAfterLast('|') in urls }
        write(KEY_LIVE, (entries + kept).distinct().take(MAX))
    }

    private suspend fun read(key: Preferences.Key<String>): List<String> {
        val raw = dataStore.data.first()[key].orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map { array.optString(it) }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    private suspend fun write(key: Preferences.Key<String>, values: List<String>) {
        val array = JSONArray()
        values.take(MAX).forEach { array.put(it) }
        dataStore.edit { preferences -> preferences[key] = array.toString() }
    }

    private companion object {
        const val MAX = 12
        val KEY_CONFIG = stringPreferencesKey("config_history")
        val KEY_LIVE = stringPreferencesKey("live_history")
    }
}
