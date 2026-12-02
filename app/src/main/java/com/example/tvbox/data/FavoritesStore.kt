package com.example.tvbox.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

private val Context.favoriteDataStore: DataStore<Preferences> by preferencesDataStore(name = "tvbox_favorites")

/** 一条收藏。 */
data class FavoriteItem(
    val siteKey: String,
    val vodId: String,
    val name: String,
    val pic: String,
    val typeName: String = "",
    val remarks: String = "",
    val at: Long = 0L,
)

/** 收藏：JSON 数组存 DataStore，最多 300 条，新的在前。 */
class FavoritesStore(context: Context) {

    private val dataStore = context.applicationContext.favoriteDataStore

    suspend fun list(): List<FavoriteItem> {
        val raw = dataStore.data.first()[KEY].orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val obj = array.optJSONObject(index) ?: return@mapNotNull null
                FavoriteItem(
                    siteKey = obj.optString("siteKey"),
                    vodId = obj.optString("vodId"),
                    name = obj.optString("name"),
                    pic = obj.optString("pic"),
                    typeName = obj.optString("typeName"),
                    remarks = obj.optString("remarks"),
                    at = obj.optLong("at"),
                )
            }
        }.getOrDefault(emptyList())
    }

    suspend fun isFavorite(siteKey: String, vodId: String): Boolean =
        list().any { it.siteKey == siteKey && it.vodId == vodId }

    /** 已收藏就取消，未收藏就加。返回操作后是否处于收藏状态。 */
    suspend fun toggle(item: FavoriteItem): Boolean {
        val current = list()
        val exists = current.any { it.siteKey == item.siteKey && it.vodId == item.vodId }
        val next = if (exists) {
            current.filterNot { it.siteKey == item.siteKey && it.vodId == item.vodId }
        } else {
            (listOf(item) + current).take(MAX)
        }
        write(next)
        return !exists
    }

    suspend fun remove(item: FavoriteItem) {
        write(list().filterNot { it.siteKey == item.siteKey && it.vodId == item.vodId })
    }

    private suspend fun write(items: List<FavoriteItem>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("siteKey", item.siteKey)
                    put("vodId", item.vodId)
                    put("name", item.name)
                    put("pic", item.pic)
                    put("typeName", item.typeName)
                    put("remarks", item.remarks)
                    put("at", item.at)
                },
            )
        }
        dataStore.edit { preferences -> preferences[KEY] = array.toString() }
    }

    private companion object {
        const val MAX = 300
        val KEY = stringPreferencesKey("favorites")
    }
}
