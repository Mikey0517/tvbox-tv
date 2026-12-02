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

private val Context.tvBoxDataStore: DataStore<Preferences> by preferencesDataStore(name = "tvbox_settings")

/**
 * 设置持久化。阶段 2 只有一个字段（配置 URL），用 DataStore 是为了后面加字段
 * （spider 缓存路径、播放器偏好、update ignore 版本）时不用换存储方案。
 */
class SettingsStore(context: Context) {

    private val dataStore = context.applicationContext.tvBoxDataStore

    val configUrl: Flow<String> = dataStore.data.map { it[KEY_CONFIG_URL].orEmpty() }

    val serverUrl: Flow<String> = dataStore.data.map { it[KEY_SERVER_URL].orEmpty() }

    /** 上次选中的 spider（站点 key），下次启动直接恢复。 */
    val spiderKey: Flow<String> = dataStore.data.map { it[KEY_SPIDER_KEY].orEmpty() }

    /** 用户手填的直播源地址 / 壁纸地址，覆盖配置里的值。 */
    val livesOverride: Flow<String> = dataStore.data.map { it[KEY_LIVES].orEmpty() }
    val wallpaperOverride: Flow<String> = dataStore.data.map { it[KEY_WALLPAPER].orEmpty() }

    suspend fun readConfigUrl(): String = configUrl.first()

    suspend fun readServerUrl(): String = serverUrl.first()

    suspend fun readSpiderKey(): String = spiderKey.first()

    suspend fun readLivesOverride(): String = livesOverride.first()

    suspend fun saveLivesOverride(url: String) {
        dataStore.edit { preferences -> preferences[KEY_LIVES] = url.trim() }
    }

    suspend fun readWallpaperOverride(): String = wallpaperOverride.first()

    suspend fun saveWallpaperOverride(url: String) {
        dataStore.edit { preferences -> preferences[KEY_WALLPAPER] = url.trim() }
    }

    suspend fun saveSpiderKey(key: String) {
        dataStore.edit { preferences ->
            preferences[KEY_SPIDER_KEY] = key
        }
    }

    suspend fun saveServerUrl(url: String) {
        dataStore.edit { preferences ->
            preferences[KEY_SERVER_URL] = url.trim()
        }
    }

    suspend fun saveConfigUrl(url: String) {
        dataStore.edit { preferences ->
            preferences[KEY_CONFIG_URL] = url.trim()
        }
    }

    private companion object {
        val KEY_CONFIG_URL = stringPreferencesKey("config_url")
        val KEY_SERVER_URL = stringPreferencesKey("server_url")
        val KEY_SPIDER_KEY = stringPreferencesKey("spider_key")
        val KEY_LIVES = stringPreferencesKey("lives_override")
        val KEY_WALLPAPER = stringPreferencesKey("wallpaper_override")
    }
}
