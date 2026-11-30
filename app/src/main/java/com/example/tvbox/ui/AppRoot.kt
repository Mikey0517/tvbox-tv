package com.example.tvbox.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.tvbox.BuildConfig
import com.example.tvbox.data.LiveChannel
import com.example.tvbox.data.LivePlaylist
import com.example.tvbox.data.SettingsStore
import com.example.tvbox.data.SiteHome
import com.example.tvbox.data.TvBoxConfig
import com.example.tvbox.data.TvBoxConfigParser
import com.example.tvbox.data.TvBoxLive
import com.example.tvbox.data.TvBoxSite
import com.example.tvbox.data.VodCategory
import com.example.tvbox.data.VodDetail
import com.example.tvbox.data.VodEpisode
import com.example.tvbox.data.VodFlag
import com.example.tvbox.data.VodItem
import com.example.tvbox.data.WatchHistoryStore
import com.example.tvbox.data.WatchRecord
import com.example.tvbox.net.ApkInstaller
import com.example.tvbox.net.Http
import com.example.tvbox.net.UpdateChecker
import com.example.tvbox.net.UpdateInfo
import com.example.tvbox.source.LiveLoader
import com.example.tvbox.source.SourceLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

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
    data object Site : Screen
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
    val watchStore = remember { WatchHistoryStore(context.applicationContext) }
    val scope = rememberCoroutineScope()

    var screen by remember { mutableStateOf<Screen>(Screen.Home) }
    var configUrl by remember { mutableStateOf("") }
    var serverUrl by remember { mutableStateOf("") }
    var config by remember { mutableStateOf<TvBoxConfig?>(null) }
    var configStatus by remember { mutableStateOf<LoadStatus>(LoadStatus.Idle) }
    var serverTestResult by remember { mutableStateOf<String?>(null) }
    var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
    var updateProgress by remember { mutableStateOf<String?>(null) }

    // 首页状态
    var currentSpider by remember { mutableStateOf<TvBoxSite?>(null) }
    var home by remember { mutableStateOf<SiteHome?>(null) }
    var homeStatus by remember { mutableStateOf<LoadStatus>(LoadStatus.Idle) }
    var selectedCategoryId by remember { mutableStateOf(HOME_TAB_ID) }
    var categoryItems by remember { mutableStateOf<List<VodItem>>(emptyList()) }
    var statusText by remember { mutableStateOf("") }
    var recent by remember { mutableStateOf<List<WatchRecord>>(emptyList()) }

    // 弹窗状态
    var showSpiderPicker by remember { mutableStateOf(false) }
    var showLivePicker by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchStatus by remember { mutableStateOf<LoadStatus>(LoadStatus.Idle) }
    var searchResults by remember { mutableStateOf<List<VodItem>>(emptyList()) }

    // 其它页面状态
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
            configStatus = LoadStatus.Error("还没有配置地址：进「设置」填一个 TVBox 配置 URL")
            return
        }
        configStatus = LoadStatus.Loading
        runCatching { withContext(Dispatchers.IO) { TvBoxConfigParser.parse(Http.get(url)) } }
            .onSuccess {
                config = it
                configStatus = LoadStatus.Success
            }
            .onFailure {
                config = null
                configStatus = LoadStatus.Error(it.message ?: it.toString())
            }
    }

    suspend fun loadCategory(site: TvBoxSite, category: VodCategory) {
        val current = config ?: return
        selectedCategoryId = category.typeId
        categoryItems = emptyList()
        statusText = "正在加载分类：" + category.name
        runCatching {
            withContext(Dispatchers.IO) { SourceLoader.category(context, current, site, category.typeId) }
        }.onSuccess {
            categoryItems = it
            statusText = category.name + " · " + it.size + " 部"
        }.onFailure {
            categoryItems = emptyList()
            statusText = "分类加载失败：" + (it.message ?: "")
        }
    }

    fun openHome(site: TvBoxSite) {
        val current = config ?: return
        currentSpider = site
        home = null
        homeStatus = LoadStatus.Loading
        selectedCategoryId = HOME_TAB_ID
        categoryItems = emptyList()
        statusText = "正在加载 " + site.name + " …"
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { SourceLoader.homeWithCategories(context, current, site) }
            }.onSuccess { payload ->
                home = payload
                homeStatus = LoadStatus.Success
                statusText = ""
            }.onFailure {
                home = null
                homeStatus = LoadStatus.Error(it.message ?: it.toString())
                statusText = "站点加载失败"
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
            }.onSuccess {
                detail = it
                detailStatus = LoadStatus.Success
            }.onFailure {
                detail = null
                detailStatus = LoadStatus.Error(it.message ?: it.toString())
            }
        }
    }

    fun play(site: TvBoxSite, flag: VodFlag, episode: VodEpisode, title: String) {
        scope.launch {
            val current = config ?: return@launch
            runCatching {
                withContext(Dispatchers.IO) { SourceLoader.playUrl(context, current, site, flag, episode) }
            }.onSuccess { url ->
                runCatching {
                    watchStore.record(
                        WatchRecord(
                            siteKey = site.key,
                            vodId = detail?.id.orEmpty(),
                            name = detail?.name ?: title,
                            pic = detail?.pic.orEmpty(),
                            episode = flag.name + " · " + episode.name,
                            at = System.currentTimeMillis(),
                        ),
                    )
                }
                recent = watchStore.recent()
                screen = Screen.Player(
                    siteKey = site.key,
                    vodId = detail?.id.orEmpty(),
                    title = title + " · " + flag.name + " · " + episode.name,
                    url = url,
                )
            }.onFailure { e ->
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

    fun doSearch(site: TvBoxSite, keyword: String) {
        val current = config ?: return
        if (keyword.isBlank()) return
        searchStatus = LoadStatus.Loading
        searchResults = emptyList()
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { SourceLoader.search(context, current, site, keyword) }
            }.onSuccess {
                searchResults = it
                searchStatus = LoadStatus.Success
            }.onFailure {
                searchResults = emptyList()
                searchStatus = LoadStatus.Error(it.message ?: it.toString())
            }
        }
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
                    .onFailure { e -> updateProgress = "拉起安装器失败：" + (e.message ?: "") }
            }.onFailure { e -> updateProgress = "下载失败：" + (e.message ?: "") }
        }
    }

    LaunchedEffect(Unit) {
        recent = watchStore.recent()
        serverUrl = settings.readServerUrl()
        if (serverUrl.isNotBlank()) {
            runCatching {
                withContext(Dispatchers.IO) { UpdateChecker.check(serverUrl, BuildConfig.VERSION_CODE) }
            }.onSuccess { updateInfo = it }
        }
        val saved = settings.readConfigUrl()
        configUrl = saved
        if (saved.isBlank()) {
            screen = Screen.Settings
        } else {
            loadConfig(saved)
        }
    }

    // 配置就绪后默认打开第一个 spider（没有 spider 就第一个站点）
    LaunchedEffect(config) {
        val cfg = config ?: return@LaunchedEffect
        if (currentSpider == null) {
            val default = cfg.sites.firstOrNull { it.type == 3 } ?: cfg.sites.firstOrNull()
            if (default != null) openHome(default)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (val current = screen) {
            Screen.Home -> HomeScreen(
                spiderName = currentSpider?.name ?: "",
                categories = home?.categories.orEmpty(),
                selectedCategoryId = selectedCategoryId,
                homeItems = home?.items.orEmpty(),
                categoryItems = categoryItems,
                recent = recent,
                loading = homeStatus is LoadStatus.Loading ||
                    (currentSpider != null && home == null && homeStatus !is LoadStatus.Error),
                onPickSpider = { showSpiderPicker = true },
                onOpenLive = { showLivePicker = true },
                onSearch = { showSearch = true },
                onOpenSettings = { screen = Screen.Settings },
                onSelectCategory = { category ->
                    if (category.typeId == HOME_TAB_ID) {
                        selectedCategoryId = HOME_TAB_ID
                    } else {
                        currentSpider?.let { site -> scope.launch { loadCategory(site, category) } }
                    }
                },
                onOpenVod = { item -> currentSpider?.let { site -> openDetail(site, item.id, item.name) } },
                onOpenRecent = { record ->
                    val site = config?.sites?.firstOrNull { it.key == record.siteKey } ?: currentSpider
                    if (site != null) openDetail(site, record.vodId, record.name)
                },
            )

            Screen.Settings -> SettingsScreen(
                initialUrl = configUrl,
                initialServerUrl = serverUrl,
                status = configStatus,
                config = config,
                serverTestResult = serverTestResult,
                onTest = { server ->
                    if (server.isBlank()) {
                        serverTestResult = "先填服务器地址，再点测试"
                    } else {
                        serverTestResult = "正在测试 " + server + " …"
                        scope.launch {
                            runCatching {
                                withContext(Dispatchers.IO) { UpdateChecker.check(server, BuildConfig.VERSION_CODE) }
                            }.onSuccess { info ->
                                serverTestResult = if (info == null) {
                                    "服务器 OK：当前已是最新版本（" + BuildConfig.VERSION_NAME + "）"
                                } else {
                                    "服务器 OK：可更新到 " + info.versionName + "（" + info.versionCode + "）"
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
                        currentSpider = null
                        loadConfig(url)
                        if (server.isNotBlank()) {
                            runCatching {
                                withContext(Dispatchers.IO) {
                                    UpdateChecker.check(server, BuildConfig.VERSION_CODE)
                                }
                            }.onSuccess { updateInfo = it }
                        }
                        screen = Screen.Home
                    }
                },
                onBack = { screen = Screen.Home },
            )

            Screen.Site -> {
                val site = currentSpider
                SiteScreen(
                    siteName = site?.name.orEmpty(),
                    status = siteStatus,
                    items = siteItems,
                    onSelect = { item -> if (site != null) openDetail(site, item.id, item.name) },
                    onRetry = { if (site != null) openHome(site) },
                    onBack = { screen = Screen.Home },
                )
            }

            is Screen.Detail -> {
                val site = siteOf(current.siteKey) ?: currentSpider
                DetailScreen(
                    title = detail?.name ?: current.vodId,
                    status = detailStatus,
                    detail = detail,
                    onPlay = { flag, episode ->
                        if (site != null) play(site, flag, episode, detail?.name ?: "")
                    },
                    onRetry = { if (site != null) openDetail(site, current.vodId, current.vodName) },
                    onBack = { screen = Screen.Home },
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

        if (showSpiderPicker) {
            SpiderPickerOverlay(
                sites = config?.sites.orEmpty(),
                currentKey = currentSpider?.key.orEmpty(),
                onPick = { site ->
                    showSpiderPicker = false
                    openHome(site)
                },
                onDismiss = { showSpiderPicker = false },
            )
        }

        if (showLivePicker) {
            LivePickerOverlay(
                lives = config?.lives.orEmpty(),
                currentIndex = -1,
                onPick = { live, index ->
                    showLivePicker = false
                    openLive(live, index)
                },
                onDismiss = { showLivePicker = false },
            )
        }

        if (showSearch) {
            SearchOverlay(
                query = searchQuery,
                status = searchStatus,
                results = searchResults,
                onQueryChange = { searchQuery = it },
                onSubmit = { currentSpider?.let { site -> doSearch(site, searchQuery) } },
                onPick = { item ->
                    showSearch = false
                    currentSpider?.let { site -> openDetail(site, item.id, item.name) }
                },
                onDismiss = { showSearch = false },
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
