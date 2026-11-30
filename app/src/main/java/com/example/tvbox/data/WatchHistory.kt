package com.example.tvbox.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

/** 一条观看记录。 */
data class WatchRecord(
    val siteKey: String,
    val vodId: String,
    val name: String,
    val pic: String,
    val episode: String,
    val at: Long,
)

private val Context.watchDataStore: DataStore<Preferences> by preferencesDataStore(name = "tvbox_watch")

/** 最近观看：存 DataStore（JSON 字符串），最多 20 条，按时间倒序。 */
class WatchHistoryStore(context: Context) {

    private val dataStore = context.applicationContext.watchDataStore

    val recentFlow: Flow<List<WatchRecord>> = dataStore.data.map { prefs -> parse(prefs[KEY]) }

    suspend fun recent(): List<WatchRecord> = recentFlow.first()

    suspend fun record(record: WatchRecord) {
        dataStore.edit { prefs ->
            val current = parse(prefs[KEY])
            val merged = listOf(record) + current.filterNot {
                it.siteKey == record.siteKey && it.vodId == record.vodId
            }
            prefs[KEY] = encode(merged.take(20))
        }
    }

    private fun parse(raw: String?): List<WatchRecord> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    add(
                        WatchRecord(
                            siteKey = obj.optString("siteKey"),
                            vodId = obj.optString("vodId"),
                            name = obj.optString("name"),
                            pic = obj.optString("pic"),
                            episode = obj.optString("episode"),
                            at = obj.optLong("at"),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encode(records: List<WatchRecord>): String {
        val array = JSONArray()
        records.forEach { r ->
            array.put(
                JSONObject().apply {
                    put("siteKey", r.siteKey)
                    put("vodId", r.vodId)
                    put("name", r.name)
                    put("pic", r.pic)
                    put("episode", r.episode)
                    put("at", r.at)
                },
            )
        }
        return array.toString()
    }

    private companion object {
        val KEY = stringPreferencesKey("recent")
    }
}
