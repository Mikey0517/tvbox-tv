package com.example.tvbox.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import java.io.File
import com.example.tvbox.data.SettingsStore
import com.example.tvbox.data.TvBoxConfig
import com.example.tvbox.data.TvBoxConfigParser
import com.example.tvbox.data.TvBoxSite
import com.example.tvbox.data.VodDetail
import com.example.tvbox.data.VodEpisode
import com.example.tvbox.data.VodFlag
import com.example.tvbox.data.LiveChannel
import com.example.tvbox.data.LivePlaylist
import com.example.tvbox.data.TvBoxLive
import com.example.tvbox.data.VodItem
import com.example.tvbox.source.LiveLoader
import com.example.tvbox.BuildConfig
import com.example.tvbox.net.ApkInstaller
import com.example.tvbox.net.Http
import com.example.tvbox.net.UpdateChecker
import com.example.tvbox.net.UpdateInfo
import com.example.tvbox.source.SourceLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 加载状态，所有页面共用。 */
sealed interface LoadStatus {
    data object Idle : LoadStatus
    data object Loading : LoadStatus
    data object Success : LoadStatus
    data class Error(val message: String) : LoadStatus
}

private sealed interface Screen {
    data object Home : Screen
    data object Settings : Screen
    data class Site(val siteKey: String) : Screen
    data class Detail(val siteKey: String, val vodId: String, val vodName: String = "") : Screen
    data class Player(
        val siteKey: String,
        val vodId: String,
        val title: String,
        val url: String,
        val headers: Map<String, String> = emptyMap(),
        val liveIndex: Int = -1,
    ) : Screen

    data class Live(val sourceIndex: Int) : Screen
}

@Composable
fun TvBoxApp() {
    val context = LocalContext.current
    val settings = remember { SettingsStore(context.applicationContext) }
    val scope = rememberCoroutineScope()

    var screen by remember { mutableStateOf<Screen>(Screen.Home) }
    var configUrl by remember { mutableStateOf("") }
    var serverUrl by remember { mutableStateOf("") }
    var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
    var serverTestResult by remember { mutableStateOf<String?>(null) }
    var updateProgress by remember { mutableStateOf<String?>(null) }
    var config by remember { mutableStateOf<TvBoxConfig?>(null) }
    var status by remember { mutableStateOf<LoadStatus>(LoadStatus.Idle) }

    var siteItems by remember { mutableStateOf<List<VodItem>>(emptyList()) }
    var siteStatus by remember { mutableStateOf<LoadStatus>(LoadStatus.Idle) }
    var detail by remember { mutableStateOf<VodDetail?>(null) }
    var detailStatus by remember { mutableStateOf<LoadStatus>(LoadStatus.Idle) }
    var livePlaylist by remember { mutableStateOf<LivePlaylist?>(null) }
    var liveStatus by remember { mutableStateOf<LoadStatus>(LoadStatus.Idle) }

    fun siteOf(key: String): TvBoxSite? = config?.sites?.firstOrNull { it.key == key }

    suspend fun loadConfig(url: String) {
        if (url.isBlank()) {
            config = null
            status = LoadStatus.Error("还没有配置地址：进「设置」填一个 TVBox 配置 URL")
            return
        }
        status = LoadStatus.Loading
        runCatching { withContext(Dispatchers.IO) { TvBoxConfigParser.parse(Http.get(url)) } }
            .onSuccess {
                config = it
                status = LoadStatus.Success
            }
            .onFailure {
                config = null
                status = LoadStatus.Error(it.message ?: it.toString())
            }
    }

    fun openSite(site: TvBoxSite) {
        screen = Screen.Site(site.key)
        siteItems = emptyList()
        siteStatus = LoadStatus.Loading
        scope.launch {
            val current = config ?: return@launch
            runCatching { withContext(Dispatchers.IO) { SourceLoader.home(context, current, site) } }
                .onSuccess {
                    siteItems = it
                    siteStatus = LoadStatus.Success
                }
                .onFailure {
                    siteItems = emptyList()
                    siteStatus = LoadStatus.Error(it.message ?: it.toString())
                }
        }
    }

    fun openDetail(site: TvBoxSite, vodId: String, vodName: String = "") {
        screen = Screen.Detail(site.key, vodId, vodName)
        detail = null
        detailStatus = LoadStatus.Loading
        scope.launch {
            val current = config ?: return@launch
            runCatching {
                withContext(Dispatchers.IO) { SourceLoader.detail(context, current, site, vodId, vodName) }
            }
                .onSuccess {
                    detail = it
                    detailStatus = LoadStatus.Success
                }
                .onFailure {
                    detail = null
                    detailStatus = LoadStatus.Error(it.message ?: it.toString())
                }
        }
    }

    fun play(site: TvBoxSite, flag: VodFlag, episode: VodEpisode, title: String) {
        scope.launch {
            val current = config ?: return@launch
            runCatching { withContext(Dispatchers.IO) { SourceLoader.playUrl(context, current, site, flag, episode) } }
                .onSuccess { url ->
                    screen = Screen.Player(
                        siteKey = site.key,
                        vodId = detail?.id.orEmpty(),
                        title = title + " · " + flag.name + " · " + episode.name,
                        url = url,
                    )
                }
                .onFailure { e ->
                    screen = Screen.Detail(site.key, detail?.id.orEmpty(), detail?.name.orEmpty())
                    detailStatus = LoadStatus.Error(e.message ?: e.toString())
                }
        }
    }

    fun openLive(source: TvBoxLive, index: Int) {
        screen = Screen.Live(index)
        livePlaylist = null
        liveStatus = LoadStatus.Loading
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { LiveLoader.load(source) } }
                .onSuccess {
                    livePlaylist = it
                    liveStatus = LoadStatus.Success
                }
                .onFailure {
                    livePlaylist = null
                    liveStatus = LoadStatus.Error(it.message ?: it.toString())
                }
        }
    }

    fun playChannel(channel: LiveChannel, source: TvBoxLive?) {
        val headers = if (source != null) LiveLoader.headersFor(channel, source) else emptyMap()
        screen = Screen.Player(
            siteKey = "",
            vodId = "",
            title = channel.name,
            url = channel.url,
            headers = headers,
            liveIndex = config?.lives?.indexOf(source) ?: -1,
        )
    }

    fun installUpdate() {
        val info = updateInfo ?: return
        scope.launch {
            updateProgress = "开始下载…"
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val bytes = Http.getBytes(info.apkUrl)
                    val file = File(ApkInstaller.apkCacheDir(context), "app-" + info.versionCode + ".apk")
                    file.writeBytes(bytes)
                    file
                }
            }
            result.onSuccess { file ->
                updateProgress = null
                runCatching { ApkInstaller.install(context, file) }
                    .onFailure { e ->
                        updateProgress = "拉起安装器失败：" + (e.message ?: "")
                    }
            }.onFailure { e ->
                updateProgress = "下载失败：" + (e.message ?: "")
            }
        }
    }

    LaunchedEffect(Unit) {
        serverUrl = settings.readServerUrl()
        if (serverUrl.isNotBlank()) {
            runCatching {
                withContext(Dispatchers.IO) { UpdateChecker.check(serverUrl, BuildConfig.VERSION_CODE) }
            }.onSuccess { updateInfo = it }
                .onFailure { android.util.Log.w("TvBoxUpdate", "check failed: " + it.message) }
        }
        val saved = settings.readConfigUrl()
        configUrl = saved
        if (saved.isNotBlank()) {
            loadConfig(saved)
        } else {
            // 首次启动没有配置源，直接进设置页引导，而不是停在空首页
            screen = Screen.Settings
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    when (val current = screen) {
        Screen.Home -> HomeScreen(
            configUrl = configUrl,
            status = status,
            config = config,
            onOpenSettings = {
                android.util.Log.d("TvBoxNav", "openSettings clicked")
                screen = Screen.Settings
            },
            onRetry = { scope.launch { loadConfig(configUrl) } },
            onOpenSite = { site -> openSite(site) },
            onOpenLive = { live ->
                val index = config?.lives?.indexOf(live) ?: -1
                openLive(live, index)
            },
        )

        Screen.Settings -> SettingsScreen(
            initialUrl = configUrl,
            initialServerUrl = serverUrl,
            status = status,
            config = config,
            serverTestResult = serverTestResult,
            onTest = { server ->
                if (server.isBlank()) {
                    serverTestResult = "先填服务器地址，再点测试"
                } else {
                    serverTestResult = "正在测试 " + server + " …"
                    scope.launch {
                        runCatching {
                            withContext(Dispatchers.IO) {
                                UpdateChecker.check(server, BuildConfig.VERSION_CODE)
                            }
                        }.onSuccess { info ->
                            serverTestResult = if (info == null) {
                                "服务器 OK：当前已是最新版本（" + BuildConfig.VERSION_NAME + "）"
                            } else {
                                "服务器 OK：可更新到 " + info.versionName + "（versionCode " + info.versionCode + "）"
                            }
                        }.onFailure { e ->
                            serverTestResult = "服务器不可用：" + (e.message ?: e.toString())
                        }
                    }
                }
            },
            onSave = { url, server ->
                scope.launch {
                    settings.saveConfigUrl(url)
                    settings.saveServerUrl(server)
                    configUrl = url
                    serverUrl = server
                    serverTestResult = null
                    loadConfig(url)
                    if (server.isNotBlank()) {
                        runCatching {
                            withContext(Dispatchers.IO) { UpdateChecker.check(server, BuildConfig.VERSION_CODE) }
                        }.onSuccess { updateInfo = it }
                    }
                    screen = Screen.Home
                }
            },
            onBack = { screen = Screen.Home },
        )

        is Screen.Site -> {
            val site = siteOf(current.siteKey)
            SiteScreen(
                siteName = site?.name.orEmpty(),
                status = siteStatus,
                items = siteItems,
                onSelect = { item -> if (site != null) openDetail(site, item.id, item.name) },
                onRetry = { if (site != null) openSite(site) },
                onBack = { screen = Screen.Home },
            )
        }

        is Screen.Detail -> {
            val site = siteOf(current.siteKey)
            DetailScreen(
                title = detail?.name ?: current.vodId,
                status = detailStatus,
                detail = detail,
                onPlay = { flag, episode ->
                    if (site != null) play(site, flag, episode, detail?.name ?: "")
                },
                onRetry = { if (site != null) openDetail(site, current.vodId, current.vodName) },
                onBack = { screen = Screen.Site(current.siteKey) },
            )
        }

        is Screen.Live -> {
            val source = config?.lives?.getOrNull(current.sourceIndex)
            LiveScreen(
                title = source?.name.orEmpty(),
                status = liveStatus,
                playlist = livePlaylist,
                onPlay = { channel -> playChannel(channel, source) },
                onRetry = { if (source != null) openLive(source, current.sourceIndex) },
                onBack = { screen = Screen.Home },
            )
        }

        is Screen.Player -> PlayerScreen(
            title = current.title,
            url = current.url,
            headers = current.headers,
            onBack = {
                screen = if (current.siteKey.isBlank()) {
                    Screen.Live(current.liveIndex.coerceAtLeast(0))
                } else {
                    Screen.Detail(current.siteKey, current.vodId)
                }
            },
        )
    }

    updateInfo?.let { info ->
        UpdateOverlay(
            info = info,
            progressText = updateProgress,
            onInstall = { installUpdate() },
            onRetry = { installUpdate() },
            onLater = { updateInfo = null },
        )
    }
    }
}
