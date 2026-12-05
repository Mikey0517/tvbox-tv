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

    /** 播放设置：默认硬解、默认倍速、片头跳过秒数、片尾提前秒数。 */
    val playbackHardware: Flow<Boolean> = dataStore.data.map { it[KEY_PLAY_HW] != "0" }
    val playbackSpeed: Flow<String> = dataStore.data.map { it[KEY_PLAY_SPEED].orEmpty() }
    val skipIntroSec: Flow<String> = dataStore.data.map { it[KEY_SKIP_INTRO].orEmpty() }
    val skipOutroSec: Flow<String> = dataStore.data.map { it[KEY_SKIP_OUTRO].orEmpty() }

    /** 用户手填的直播源地址 / 壁纸地址，覆盖配置里的值。 */
    val livesOverride: Flow<String> = dataStore.data.map { it[KEY_LIVES].orEmpty() }
    val wallpaperOverride: Flow<String> = dataStore.data.map { it[KEY_WALLPAPER].orEmpty() }

    /** 搜索历史（换行分隔存一条字符串，最多 20 条；重启不丢）。 */
    val searchHistory: Flow<List<String>> = dataStore.data.map { prefs ->
        prefs[KEY_SEARCH_HISTORY].orEmpty()
            .split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }

    suspend fun readSearchHistory(): List<String> = searchHistory.first()

    suspend fun saveSearchHistory(items: List<String>) {
        dataStore.edit { prefs ->
            prefs[KEY_SEARCH_HISTORY] = items
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .take(20)
                .joinToString("\n")
        }
    }

    suspend fun readConfigUrl(): String = configUrl.first()

    suspend fun readServerUrl(): String = serverUrl.first()

    suspend fun readSpiderKey(): String = spiderKey.first()

    /** 缩放比例（原始/铺满）与隧道模式，播放页起播时读取。 */
    val playbackScaleOriginal: Flow<Boolean> = dataStore.data.map { it[KEY_SCALE_ORIGINAL] != "0" }
    val playbackTunnel: Flow<Boolean> = dataStore.data.map { it[KEY_TUNNEL] == "1" }

    suspend fun readScaleOriginal(): Boolean = playbackScaleOriginal.first()

    suspend fun saveScaleOriginal(value: Boolean) {
        dataStore.edit { preferences -> preferences[KEY_SCALE_ORIGINAL] = if (value) "1" else "0" }
    }

    suspend fun readTunnel(): Boolean = playbackTunnel.first()

    suspend fun saveTunnel(value: Boolean) {
        dataStore.edit { preferences -> preferences[KEY_TUNNEL] = if (value) "1" else "0" }
    }

    suspend fun readPlaybackHardware(): Boolean = playbackHardware.first()

    suspend fun savePlaybackHardware(value: Boolean) {
        dataStore.edit { preferences -> preferences[KEY_PLAY_HW] = if (value) "1" else "0" }
    }

    suspend fun readPlaybackSpeed(): String = playbackSpeed.first()

    suspend fun savePlaybackSpeed(value: String) {
        dataStore.edit { preferences -> preferences[KEY_PLAY_SPEED] = value }
    }

    suspend fun readSkipIntroSec(): String = skipIntroSec.first()

    suspend fun saveSkipIntroSec(value: String) {
        dataStore.edit { preferences -> preferences[KEY_SKIP_INTRO] = value }
    }

    suspend fun readSkipOutroSec(): String = skipOutroSec.first()

    suspend fun saveSkipOutroSec(value: String) {
        dataStore.edit { preferences -> preferences[KEY_SKIP_OUTRO] = value }
    }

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
        val KEY_SEARCH_HISTORY = stringPreferencesKey("search_history")
        val KEY_CONFIG_URL = stringPreferencesKey("config_url")
        val KEY_SERVER_URL = stringPreferencesKey("server_url")
        val KEY_SPIDER_KEY = stringPreferencesKey("spider_key")
        val KEY_PLAY_HW = stringPreferencesKey("play_hardware")
        val KEY_SCALE_ORIGINAL = stringPreferencesKey("play_scale_original")
        val KEY_TUNNEL = stringPreferencesKey("play_tunnel")
        val KEY_PLAY_SPEED = stringPreferencesKey("play_speed")
        val KEY_SKIP_INTRO = stringPreferencesKey("skip_intro_sec")
        val KEY_SKIP_OUTRO = stringPreferencesKey("skip_outro_sec")
        val KEY_LIVES = stringPreferencesKey("lives_override")
        val KEY_WALLPAPER = stringPreferencesKey("wallpaper_override")
    }
}
