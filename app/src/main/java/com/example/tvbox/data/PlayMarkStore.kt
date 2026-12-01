package com.example.tvbox.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.playMarkDataStore: DataStore<Preferences> by preferencesDataStore(name = "tvbox_playmarks")

/**
 * 一部片的片头/片尾标记（毫秒）。-1 表示还没记。
 *
 * 片头 = 每集从这儿开始播（跳过片头曲）；
 * 片尾 = 播到这儿直接跳下一集（跳过片尾曲）。
 * 同一部片的所有集数共用一套标记，所以按 siteKey|vodId 存。
 */
data class PlayMarks(
    val introMs: Long = -1L,
    val outroMs: Long = -1L,
)

class PlayMarkStore(context: Context) {

    private val dataStore = context.applicationContext.playMarkDataStore

    suspend fun read(key: String): PlayMarks {
        if (key.isBlank()) return PlayMarks()
        val raw = dataStore.data.first()[prefKey(key)].orEmpty()
        if (raw.isBlank()) return PlayMarks()
        val parts = raw.split(':')
        return PlayMarks(
            introMs = parts.getOrNull(0)?.toLongOrNull() ?: -1L,
            outroMs = parts.getOrNull(1)?.toLongOrNull() ?: -1L,
        )
    }

    suspend fun save(key: String, marks: PlayMarks) {
        if (key.isBlank()) return
        dataStore.edit { preferences ->
            preferences[prefKey(key)] = marks.introMs.toString() + ":" + marks.outroMs.toString()
        }
    }

    private fun prefKey(key: String) = stringPreferencesKey("mark_" + key)
}
