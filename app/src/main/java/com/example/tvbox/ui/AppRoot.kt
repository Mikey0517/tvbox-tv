package com.example.tvbox.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.tvbox.BuildConfig
import com.example.tvbox.data.ConfigCache
import com.example.tvbox.data.FavoriteItem
import com.example.tvbox.data.FilterGroup
import com.example.tvbox.data.FavoritesStore
import com.example.tvbox.data.HistoryStore
import com.example.tvbox.data.PinyinIndexCache
import com.example.tvbox.data.PlayPosStore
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
import com.example.tvbox.net.ServerEndpoint
import com.example.tvbox.net.splitUrlHeaders
import com.example.tvbox.net.UpdateInfo
import com.example.tvbox.source.LiveLoader
import com.example.tvbox.source.SourceLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withTimeoutOrNull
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
    data object Favorites : Screen
    data object History : Screen
    data object Site : Screen
    data class Detail(val siteKey: String, val vodId: String, val vodName: String = "") : Screen
    data class Player(
        val siteKey: String,
        val vodId: String,
        val title: String,
        val url: String,
        val headers: Map<String, String> = emptyMap(),
        val liveIndex: Int = -1,
        val flagName: String = "",
        val episodes: List<VodEpisode> = emptyList(),
        val episodeIndex: Int = -1,
        /** 详情页缩略播放的进度，全屏接着播 */
        val startPositionMs: Long = 0L,
        /** 进度记忆用的片名（跨源通用）和「第几集」 */
        val playName: String = "",
        val playOrdinal: Int = -1,
        /** 复用详情页预览的播放器实例（交接在 handoverPlayer 里） */
        val reusePlayer: Boolean = false,
    ) : Screen
    data class Live(val sourceIndex: Int) : Screen
}

@Composable
fun TvBoxApp() {
    val context = LocalContext.current
    val settings = remember { SettingsStore(context.applicationContext) }
    val watchStore = remember { WatchHistoryStore(context.applicationContext) }
    val historyStore = remember { HistoryStore(context.applicationContext) }
    val favoritesStore = remember { FavoritesStore(context.applicationContext) }
    // 播放进度记忆：按「片名 + 第几集」存，换源也能接着播
    val playPosStore = remember { PlayPosStore(context.applicationContext) }
    val scope = rememberCoroutineScope()

    var screen by remember { mutableStateOf<Screen>(Screen.Home) }
    var configUrl by remember { mutableStateOf("") }
    var configHistory by remember { mutableStateOf<List<String>>(emptyList()) }
    var favorites by remember { mutableStateOf<List<FavoriteItem>>(emptyList()) }
    var showPush by remember { mutableStateOf(false) }
    // 扫码推送弹窗的目标：null=关闭，其余是 config / lives / wallpaper
    var pushLinkTarget by remember { mutableStateOf<String?>(null) }
    var playHardware by remember { mutableStateOf(true) }
    var playSpeed by remember { mutableStateOf("1.00") }
    var scaleOriginal by remember { mutableStateOf(true) }
    var tunnelMode by remember { mutableStateOf(false) }
    var skipIntroSec by remember { mutableStateOf("0") }
    var skipOutroSec by remember { mutableStateOf("0") }
    var livesOverride by remember { mutableStateOf("") }
    var wallpaperOverride by remember { mutableStateOf("") }
    var liveHistory by remember { mutableStateOf<List<String>>(emptyList()) }
    var serverUrl by remember { mutableStateOf("") }
    var config by remember { mutableStateOf<TvBoxConfig?>(null) }
    var configStatus by remember { mutableStateOf<LoadStatus>(LoadStatus.Idle) }
    // 服务器地址自动检测：serverUrl 是用户手填的（留空=纯自动），界面上不显示连接信息。
    var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
    // 下载进度（0f..1f，null = 没在下载）和错误/状态文字
    // 详情页预览交接过来的播放器（进全屏时复用，避免重建解码器/重新拉流）
    var handoverPlayer by remember { mutableStateOf<androidx.media3.exoplayer.ExoPlayer?>(null) }
    var updateFraction by remember { mutableStateOf<Float?>(null) }
    var updateProgress by remember { mutableStateOf<String?>(null) }

    // 首页状态
    var currentSpider by remember { mutableStateOf<TvBoxSite?>(null) }
    // 重载配置/换站点时会短暂没有 currentSpider，标题用上次的名字兜底，避免一直显示骨架
    var lastSpiderName by remember { mutableStateOf("") }
    var home by remember { mutableStateOf<SiteHome?>(null) }
    var homeStatus by remember { mutableStateOf<LoadStatus>(LoadStatus.Idle) }
    var selectedCategoryId by remember { mutableStateOf(HOME_TAB_ID) }
    var categoryItems by remember { mutableStateOf<List<VodItem>>(emptyList()) }
    // 分类筛选：每个分类已生效的选择（typeId -> 维度key -> 值），界面上的筛选行直接读它
    var categoryFilters by remember { mutableStateOf<Map<String, Map<String, String>>>(emptyMap()) }
    // 筛选行是否展开（点同一个分类 chip 来回切）
    var filterRowsVisible by remember { mutableStateOf(true) }
    // 切分类时的加载态：要在列表区显示骨架，而不是直接空一片
    var categoryLoading by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("") }
    var recent by remember { mutableStateOf<List<WatchRecord>>(emptyList()) }

    // 弹窗状态
    var showSpiderPicker by remember { mutableStateOf(false) }
    var showLivePicker by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    // 搜索页的「热搜」和「历史」
    var hotWords by remember { mutableStateOf<List<String>>(emptyList()) }
    var searchHistory by remember { mutableStateOf<List<String>>(emptyList()) }
    // 搜索结果里每条属于哪个站点（key = 站点名|vodId），结果页角标用
    var searchSites by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var searchQuery by remember { mutableStateOf("") }
    var searchStatus by remember { mutableStateOf<LoadStatus>(LoadStatus.Idle) }
    var searchResults by remember { mutableStateOf<List<VodItem>>(emptyList()) }
    // 每次搜索发一个号：用户中途返回/换词后，上一轮迟到的结果直接丢掉
    var searchToken by remember { mutableIntStateOf(0) }
    // 片名 + 拼音首字母索引（后端 /api/cms/names）：搜索建议、MHLS→猫和老鼠 都靠它
    var nameIndex by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    // 详情页是不是从「搜索结果」进去的（决定返回时回结果页还是主页）
    var detailFromSearch by remember { mutableStateOf(false) }
    // 加固 spider 的搜索在本机走不通（它们连 127.0.0.1:9996/9997/9998 这些本地代理，
    // 一次要卡 15 秒多才 ECONNREFUSED）：失败过的站点 10 分钟内不再参与搜索
    val spiderFailures = remember { mutableMapOf<String, Long>() }

    // 其它页面状态
    var siteItems by remember { mutableStateOf<List<VodItem>>(emptyList()) }
    var siteStatus by remember { mutableStateOf<LoadStatus>(LoadStatus.Idle) }
    var detail by remember { mutableStateOf<VodDetail?>(null) }
    var detailStatus by remember { mutableStateOf<LoadStatus>(LoadStatus.Idle) }
    // 详情页底部「其它站点」：跨 spider 搜同名资源
    var siteHits by remember { mutableStateOf<List<SiteHit>>(emptyList()) }
    var hitsLoading by remember { mutableStateOf(false) }
    var livePlaylist by remember { mutableStateOf<LivePlaylist?>(null) }
    var liveStatus by remember { mutableStateOf<LoadStatus>(LoadStatus.Idle) }

    fun siteOf(key: String): TvBoxSite? = config?.sites?.firstOrNull { it.key == key }

    fun siteNames(): Map<String, String> = config?.sites?.associate { it.key to it.name }.orEmpty()

    fun looksLikeJson(text: String): Boolean {
        val head = text.trimStart().firstOrNull() ?: return false
        return head == '{' || head == '['
    }

    fun toast(text: String) {
        runCatching {
            android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    // spider 解析一集要 6~10 秒（:spider 进程串行处理），进出详情页必须复用结果
    val playUrlCache = remember { mutableMapOf<String, String>() }
    val hitsCache = remember { mutableMapOf<String, List<SiteHit>>() }

    suspend fun playUrlFor(site: TvBoxSite, flag: VodFlag, episode: VodEpisode): String {
        val cfg = config ?: throw IllegalStateException("配置还没加载好")
        val key = site.key + "|" + flag.name + "|" + episode.url
        playUrlCache[key]?.let { return it }
        val resolved = withContext(Dispatchers.IO) { SourceLoader.playUrl(context, cfg, site, flag, episode) }
        if (playUrlCache.size > 60) playUrlCache.clear()
        playUrlCache[key] = resolved
        return resolved
    }

    /** 片名归一化后比：去掉空白/标点/「第N季」这类尾巴，跨站匹配才靠谱。 */
    fun sameName(a: String, b: String): Boolean {
        fun norm(raw: String): String =
            raw.replace(Regex("[\\s·・:：\\[\\]【】()（）!！?？,，.。'\"\u2018\u2019\u201c\u201d-]"), "").lowercase()
        val left = norm(a)
        val right = norm(b)
        if (left.isBlank() || right.isBlank()) return false
        return left == right || left.contains(right) || right.contains(left)
    }

    /**
     * 点播源统一用公网地址。
     * 老版本存过 http://192.168.x.x:8002/api/config 这种局域网地址，这里一次性迁到公网，
     * 免得「设置里看着还是局域网」。
     */
    fun migrateToPublicSource(url: String): String {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return trimmed
        val isLan = trimmed.startsWith("http://192.168.") ||
            trimmed.startsWith("http://10.") ||
            trimmed.startsWith("http://127.0.0.1") ||
            trimmed.startsWith("http://localhost") ||
            trimmed.startsWith("http://192.168.1.100:8002")
        return if (isLan) ServerEndpoint.PUBLIC_CONFIG else trimmed
    }

    suspend fun loadConfig(url: String) {
        if (url.isBlank()) {
            config = null
            configStatus = LoadStatus.Error("还没有配置地址：进「设置」填一个 TVBox 配置 URL")
            return
        }
        configStatus = LoadStatus.Loading
        // 1) 先用本地缓存秒开
        val cached = ConfigCache.load(context)
        if (cached != null) {
            runCatching { TvBoxConfigParser.parse(cached.first) }.onSuccess {
                config = it
                configStatus = LoadStatus.Success
            }
        }
        // 2) 带 ETag 回源校验：304 或内容没变就什么都不做
        runCatching {
            withContext(Dispatchers.IO) {
                val response = runCatching { Http.getConditional(url, cached?.second) }
                    .getOrElse {
                        if (url.trim() == ServerEndpoint.PUBLIC_CONFIG) throw it
                        Http.getConditional(ServerEndpoint.PUBLIC_CONFIG, cached?.second)
                    }
                when {
                    response.code == 304 -> null
                    response.code in 200..299 -> {
                        val body = response.body.orEmpty()
                        if (body.isBlank() || !looksLikeJson(body)) {
                            throw IllegalStateException("配置返回的不是 JSON：" + body.take(80))
                        }
                        if (cached != null && cached.first == body) {
                            // 内容一致（服务端没给 ETag 时的兜底）
                            null
                        } else {
                            val parsed = TvBoxConfigParser.parse(body)
                            ConfigCache.save(context, body, response.etag)
                            parsed
                        }
                    }
                    else -> throw IllegalStateException("配置加载失败：HTTP " + response.code)
                }
            }
        }
            .onSuccess { parsed ->
                if (parsed != null) {
                    config = parsed
                    configStatus = LoadStatus.Success
                    runCatching {
                        historyStore.addConfig(url)
                        configHistory = historyStore.configHistory()
                        historyStore.addLives(
                            parsed.lives.map { live -> live.name + "|" + live.url }.filter { entry -> entry.contains('|') },
                        )
                        liveHistory = historyStore.liveHistory()
                    }
                }
            }
            .onFailure {
                // 有缓存就继续用缓存，别因为一次网络失败把界面清空
                if (config == null) {
                    configStatus = LoadStatus.Error(it.message ?: it.toString())
                }
            }
    }

    suspend fun loadCategory(
        site: TvBoxSite,
        category: VodCategory,
        filters: Map<String, String> = categoryFilters[category.typeId].orEmpty(),
    ) {
        val current = config ?: return
        selectedCategoryId = category.typeId
        categoryItems = emptyList()
        categoryLoading = true
        statusText = "正在加载分类：" + category.name
        runCatching {
            withContext(Dispatchers.IO) {
                SourceLoader.category(context, current, site, category.typeId, filters = filters)
            }
        }.onSuccess {
            categoryItems = it
            statusText = category.name + " · " + it.size + " 部"
        }.onFailure {
            categoryItems = emptyList()
            statusText = "分类加载失败：" + (it.message ?: "")
        }
        categoryLoading = false
    }

    fun openHome(site: TvBoxSite) {
        val current = config ?: return
        currentSpider = site
        lastSpiderName = site.name
        // 记住这次选的 spider：下次冷启动直接恢复到它
        scope.launch { runCatching { settings.saveSpiderKey(site.key) } }
        home = null
        homeStatus = LoadStatus.Loading
        selectedCategoryId = HOME_TAB_ID
        categoryFilters = emptyMap()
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

    fun openDetail(site: TvBoxSite, vodId: String, vodName: String = "", fromSearch: Boolean = false) {
        // 记下来源：从搜索结果进来的，详情页按返回要回结果页，而不是退到主页
        detailFromSearch = fromSearch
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

    fun play(
        site: TvBoxSite,
        flag: VodFlag,
        episode: VodEpisode,
        title: String,
        startPositionMs: Long = 0L,
        /** 详情页预览已经解析好的地址：直接用，省掉一次解析（切换全屏更快） */
        readyUrl: String? = null,
        /** 详情页预览的播放器实例：能复用就不重建，切全屏不会黑屏缓冲 */
        handover: androidx.media3.exoplayer.ExoPlayer? = null,
    ) {
        // 「第几集」按在这条线路里的序号算：不同源的集名不一样，序号能对上
        val playName = (detail?.name ?: title).trim()
        val playOrdinal = flag.episodes.indexOfFirst { it.url == episode.url && it.name == episode.name }
            .let { if (it >= 0) it else 0 }
        // 详情页缩略播放已经播到一半就用它，否则用记下的进度
        handoverPlayer = handover
        val resumeMs = if (startPositionMs > 5_000L) {
            startPositionMs
        } else {
            playPosStore.read(playName, playOrdinal)
        }
        scope.launch {
            val resolved = readyUrl?.takeIf { it.isNotBlank() }
                ?.let { Result.success(it) }
                ?: runCatching { playUrlFor(site, flag, episode) }
            resolved.onSuccess { url ->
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
                // url 可能是 `地址@Referer=https://...@User-Agent=...`，头要单独交给播放器
                val parsed = splitUrlHeaders(url)
                screen = Screen.Player(
                    siteKey = site.key,
                    vodId = detail?.id.orEmpty(),
                    title = title + " · " + flag.name + " · " + episode.name,
                    url = parsed.url,
                    headers = parsed.headers,
                    flagName = flag.name,
                    episodes = flag.episodes,
                    episodeIndex = flag.episodes.indexOfFirst { it.url == episode.url && it.name == episode.name },
                    startPositionMs = resumeMs,
                    playName = playName,
                    playOrdinal = playOrdinal,
                    reusePlayer = handover != null,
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

    // 启动就把缓存里的片名索引读进来（没有就等搜索页那次去拉）
    LaunchedEffect(Unit) {
        if (nameIndex.isEmpty()) {
            val cached = withContext(Dispatchers.IO) {
                runCatching { PinyinIndexCache.load(context) }.getOrDefault(emptyList())
            }
            if (cached.isNotEmpty()) nameIndex = cached
        }
    }

    fun doSearch(site: TvBoxSite, keyword: String) {
        val current = config ?: return
        if (keyword.isBlank()) return
        searchStatus = LoadStatus.Loading
        searchResults = emptyList()
        searchSites = emptyMap()
        val token = ++searchToken
        // 纯字母/数字：当拼音首字母处理，把对得上的中文片名也一起搜（MHLS → 猫和老鼠）
        val keywordKey = keyword.trim()
        val asciiKeyword = keywordKey.isNotEmpty() && keywordKey.all { it.code < 128 && it.isLetterOrDigit() }
        val expanded = if (asciiKeyword && keywordKey.length >= 2) {
            nameIndex.asSequence()
                .filter { it.second.startsWith(keywordKey.lowercase()) }
                .map { it.first }
                .distinct()
                // 短的优先：「MHLS」先试「猫和老鼠」，再试那些带副标题的长名字
                .sortedBy { it.length }
                .take(2)
                .toList()
        } else {
            emptyList()
        }
        scope.launch {
            // 先查「一定靠谱」的那批：自建源 + 当前站点（CMS 类）+ 其它 CMS 站点，6 秒超时。
            // spider 站点（type=3）单独放到第二轮：加固包经常 8 秒都不回，混在第一轮里
            // 会把整个搜索拖到 8 秒还什么都搜不到。
            val self = current.sites.firstOrNull { it.key == "mikey" || it.api.contains("/api/cms/") }
            val firstRound = buildList {
                self?.let { add(it) }
                if (site.type != 3 && site.key != self?.key) add(site)
                current.sites
                    .filter { it.searchable && it.type != 3 && it.key != site.key && it.key != self?.key }
                    .take(4)
                    .forEach { add(it) }
            }.distinctBy { it.key }
            fun spiderCooling(key: String): Boolean {
                val at = spiderFailures[key] ?: return false
                return System.currentTimeMillis() - at < 10 * 60 * 1000L
            }
            val spiderRound = buildList {
                if (site.type == 3 && !spiderCooling(site.key)) add(site)
                current.sites
                    .filter { it.searchable && it.type == 3 && it.key != site.key && !spiderCooling(it.key) }
                    .take(2)
                    .forEach { add(it) }
            }.distinctBy { it.key }

            /** 关键词命中的中文片名（MHLS → 猫和老鼠），一起拿去搜。 */
            fun variantsOf(target: TvBoxSite): List<String> =
                if (target.key == self?.key) (listOf(keywordKey) + expanded).distinct() else listOf(keywordKey)

            suspend fun searchOne(target: TvBoxSite, timeoutMs: Long): Pair<String, List<VodItem>> {
                var timedOut = false
                var failed: Throwable? = null
                val beganAt = System.currentTimeMillis()
                val found = LinkedHashMap<String, VodItem>()
                val variants = variantsOf(target)
                try {
                    withTimeoutOrNull(timeoutMs) {
                        for (word in variants) {
                            val part = withContext(Dispatchers.IO) {
                                SourceLoader.search(context, current, target, word)
                            }
                            part.forEach { found.putIfAbsent(it.id, it) }
                            if (found.size >= 20) break
                        }
                    } ?: run { timedOut = true }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failed = e
                }
                if (target.type == 3 && (timedOut || failed != null)) {
                    spiderFailures[target.key] = System.currentTimeMillis()
                }
                android.util.Log.i(
                    "TvBoxSearch",
                    target.name + " type=" + target.type + " 词=" + variants + " -> " + found.size + " 条" +
                        " 耗时=" + (System.currentTimeMillis() - beganAt) + "ms" +
                        (if (timedOut) "（超时 " + timeoutMs + "ms）" else "") +
                        (failed?.let { "（异常 " + it + "）" } ?: ""),
                )
                return target.name to found.values.toList()
            }

            /** 合并各站结果 + 相关度排序（名字里带关键词/命中的片名排前面）。 */
            fun collect(list: List<Pair<String, List<VodItem>>>): Pair<List<VodItem>, Map<String, String>> {
                val merged = ArrayList<VodItem>()
                val labels = HashMap<String, String>()
                val seen = HashSet<String>()
                list.forEach { (name, items) ->
                    // 单个站点最多贡献 25 条，免得一个站把整页刷满
                    items.take(25).forEach { item ->
                        val key = name + "|" + item.id
                        if (seen.add(key)) {
                            merged.add(item)
                            // 角标和筛选 chip 用站点自己的名字（自建源就是「Mikey的资源库」），
                            // 不暴露后面聚合了哪几家源站
                            labels[key] = name
                        }
                    }
                }
                val keys = (listOf(keywordKey) + expanded).map { it.trim() }.filter { it.isNotBlank() }
                fun hit(name: String) = keys.any { name.contains(it, ignoreCase = true) }
                return (merged.filter { hit(it.name) } + merged.filterNot { hit(it.name) }) to labels
            }

            // 所有站点同时开跑，谁先回来就先显示；后回来的直接追加到后面。
            // 自建源给 12 秒（后端搜索会顺手抓一轮源站），其它站点 6 秒。
            // spider 子进程是单线程串行执行的（一次只跑一个），并发开多个只会互相排队
            val targets = firstRound.map { it to (if (it.key == self?.key) 25_000L else 6_000L) } +
                spiderRound.map { it to 8_000L }
            val arrivals = kotlinx.coroutines.channels.Channel<Pair<String, List<VodItem>>>(
                kotlinx.coroutines.channels.Channel.UNLIMITED,
            )
            targets.forEach { (target, timeoutMs) ->
                launch { arrivals.send(searchOne(target, timeoutMs)) }
            }

            val arrived = ArrayList<Pair<String, List<VodItem>>>()
            var stale = false
            repeat(targets.size) {
                val one = arrivals.receive()
                if (token != searchToken) {
                    stale = true
                    return@repeat
                }
                arrived.add(one)
                val (merged, labels) = collect(arrived)
                searchSites = labels
                searchResults = merged
                // 第一个站点回来就结束骨架；一个都没回来之前继续保持 loading
                if (merged.isNotEmpty()) searchStatus = LoadStatus.Success
            }
            arrivals.close()

            if (token != searchToken) {
                android.util.Log.i("TvBoxSearch", "结果已过期（用户返回/换词），丢弃: " + keyword)
                return@launch
            }
            if (!stale) {
                val (merged, labels) = collect(arrived)
                searchSites = labels
                searchResults = merged
                searchStatus = if (merged.isEmpty()) {
                    LoadStatus.Error("没有搜到「" + keyword + "」，换个词试试")
                } else {
                    LoadStatus.Success
                }
            }
        }
    }

    fun installUpdate() {
        val info = updateInfo ?: return
        scope.launch {
            updateProgress = null
            updateFraction = 0f
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val file = File(ApkInstaller.apkCacheDir(context), "app-" + info.versionCode + ".apk")
                    Http.download(info.apkUrl, file) { fraction -> updateFraction = fraction }
                    file
                }
            }
            result.onSuccess { file ->
                updateFraction = 1f
                runCatching { ApkInstaller.install(context, file) }
                    .onFailure { e ->
                        updateFraction = null
                        updateProgress = "拉起安装器失败：" + (e.message ?: "")
                    }
            }.onFailure { e ->
                updateFraction = null
                updateProgress = "下载失败：" + (e.message ?: "")
            }
        }
    }

    /**
     * 重新探测服务器地址并检查更新。
     * 依次试 [ServerEndpoint] 的候选地址：手填地址 → 上次可用 → 局域网 → 公网，
     * 谁先返回合法 /api/version 就用谁（家里的电视走局域网，出门自动落公网）。
     * 界面上不展示连接详情：有新版本就弹更新框，没有就一句提示。
     */
    fun refreshUpdate(manual: String = serverUrl) {
        scope.launch {
            val hit = ServerEndpoint.resolve(manual)
            if (hit == null) {
                updateInfo = null
                toast("检查更新失败")
                return@launch
            }
            val newer = hit.info.versionCode > BuildConfig.VERSION_CODE
            updateInfo = if (newer) hit.info else null
            if (!newer) toast("已是最新版本")
        }
    }

    LaunchedEffect(Unit) {
        recent = watchStore.recent()
        favorites = runCatching { favoritesStore.list() }.getOrDefault(emptyList())
        playHardware = runCatching { settings.readPlaybackHardware() }.getOrDefault(true)
        scaleOriginal = runCatching { settings.readScaleOriginal() }.getOrDefault(true)
        tunnelMode = runCatching { settings.readTunnel() }.getOrDefault(false)
        playSpeed = runCatching { settings.readPlaybackSpeed() }.getOrDefault("1.00").ifBlank { "1.00" }
        skipIntroSec = runCatching { settings.readSkipIntroSec() }.getOrDefault("0").ifBlank { "0" }
        skipOutroSec = runCatching { settings.readSkipOutroSec() }.getOrDefault("0").ifBlank { "0" }
        livesOverride = runCatching { settings.readLivesOverride() }.getOrDefault("")
        wallpaperOverride = runCatching { settings.readWallpaperOverride() }.getOrDefault("")
        configHistory = runCatching { historyStore.configHistory() }.getOrDefault(emptyList())
        liveHistory = runCatching { historyStore.liveHistory() }.getOrDefault(emptyList())
        searchHistory = runCatching { settings.readSearchHistory() }.getOrDefault(emptyList())
        serverUrl = settings.readServerUrl()
        // 更新用的服务器地址也不再保留局域网值：迁到公网
        if (serverUrl.isNotBlank() && ServerEndpoint.isLan(serverUrl)) {
            serverUrl = ServerEndpoint.WAN_BASE
            runCatching { settings.saveServerUrl(ServerEndpoint.WAN_BASE) }
        }
        // 地址是自动探测的：局域网能用就用局域网，不行再走公网
        refreshUpdate(serverUrl)
        val saved = settings.readConfigUrl()
        // 点播源统一走公网：把以前存下的局域网地址自动迁到 https://tvbox.mikeyxu.top:8443/api/config
        val migrated = migrateToPublicSource(saved)
        if (migrated != saved) {
            runCatching { settings.saveConfigUrl(migrated) }
        }
        configUrl = migrated
        if (migrated.isBlank()) {
            screen = Screen.Settings
        } else {
            loadConfig(migrated)
        }
    }

    // 配置就绪后恢复上次选中的 spider；没有记录（或记录已不在配置里）才回退到第一个 spider
    LaunchedEffect(config) {
        val cfg = config ?: return@LaunchedEffect
        if (currentSpider == null) {
            val savedKey = runCatching { settings.readSpiderKey() }.getOrDefault("")
            val restored = cfg.sites.firstOrNull { it.key == savedKey }
            val default = restored
                ?: cfg.sites.firstOrNull { it.type == 3 }
                ?: cfg.sites.firstOrNull()
            if (default != null) openHome(default)
        }
    }

    // 分类筛选定义：配置里写死的（type 0/1）+ spider homeContent 返回的（type 3）
    val filtersByCategory: Map<String, List<FilterGroup>> =
        currentSpider?.filters.orEmpty() + home?.filters.orEmpty()

    Box(modifier = Modifier.fillMaxSize()) {
        when (val current = screen) {
            Screen.Home -> HomeScreen(
                spiderName = currentSpider?.name?.takeIf { it.isNotBlank() } ?: lastSpiderName,
                categories = home?.categories.orEmpty(),
                selectedCategoryId = selectedCategoryId,
                homeItems = home?.items.orEmpty(),
                categoryItems = categoryItems,
                recent = recent,
                siteNames = siteNames(),
                // 冷启动时 config 还没回来也算 loading：否则站点名/分类会先闪一段空白或空提示
                loading = categoryLoading ||
                    configStatus is LoadStatus.Loading ||
                    (config == null && configStatus !is LoadStatus.Error) ||
                    homeStatus is LoadStatus.Loading ||
                    (config != null && (currentSpider == null || (home == null && homeStatus !is LoadStatus.Error))),
                errorText = when {
                    configStatus is LoadStatus.Error -> (configStatus as LoadStatus.Error).message
                    homeStatus is LoadStatus.Error -> (homeStatus as LoadStatus.Error).message
                    else -> null
                },
                onRetry = {
                    val saved = configUrl
                    if (config == null && saved.isNotBlank()) {
                        scope.launch { loadConfig(saved) }
                    } else {
                        currentSpider?.let { openHome(it) } ?: run {
                            currentSpider = null
                            if (saved.isNotBlank()) scope.launch { loadConfig(saved) }
                        }
                    }
                },
                onPickSpider = { showSpiderPicker = true },
                onOpenLive = { showLivePicker = true },
                onSearch = {
                    showSearch = true
                    // 热搜先用「首页推荐」的片名兜底（离线也有内容），再尝试从聚合库拿最新的
                    if (hotWords.isEmpty()) {
                        hotWords = home?.items.orEmpty().map { it.name }
                            .filter { it.isNotBlank() }.distinct().take(20)
                    }
                    if (nameIndex.isEmpty()) {
                        scope.launch {
                            // 先读本地缓存（重启后秒开），没有再拉片名清单现算并存盘
                            val cached = withContext(Dispatchers.IO) {
                                runCatching { PinyinIndexCache.load(context) }.getOrDefault(emptyList())
                            }
                            if (cached.isNotEmpty()) {
                                nameIndex = cached
                                return@launch
                            }
                            runCatching {
                                withContext(Dispatchers.IO) {
                                    val body = Http.getRetry(ServerEndpoint.WAN_BASE + "/api/cms/names?n=6000")
                                    val array = org.json.JSONObject(body).optJSONArray("names")
                                        ?: org.json.JSONArray()
                                    val names = (0 until array.length()).map { array.optString(it) }
                                        .filter { it.isNotBlank() }
                                        .distinct()
                                    PinyinIndexCache.build(names).also { PinyinIndexCache.save(context, it) }
                                }
                            }.onSuccess { loaded ->
                                if (loaded.isNotEmpty()) {
                                    nameIndex = loaded
                                    android.util.Log.i("TvBoxSearch", "片名拼音索引 " + loaded.size + " 条")
                                }
                            }
                        }
                    }
                    if (hotWords.isEmpty()) {
                        scope.launch {
                            hotWords = runCatching {
                                withContext(Dispatchers.IO) {
                                    // 手机侧公网偶尔抖（DNS/握手超时），热搜走带重试的 GET，失败别让右栏空着
                                    val body = Http.getRetry(ServerEndpoint.WAN_BASE + "/api/cms/hot")
                                    val array = org.json.JSONObject(body).optJSONArray("words")
                                        ?: return@withContext emptyList<String>()
                                    (0 until array.length()).map { array.optString(it) }
                                        .filter { it.isNotBlank() }.distinct()
                                }
                            }.onFailure { android.util.Log.w("TvBoxHot", "热搜拉取失败: " + it) }
                                .onSuccess { android.util.Log.i("TvBoxHot", "热搜 " + it.size + " 条") }
                                .getOrDefault(emptyList())
                        }
                    }
                },
                onOpenFavorites = { screen = Screen.Favorites },
                onOpenHistory = { screen = Screen.History },
                onPush = { showPush = true },
                onOpenSettings = { screen = Screen.Settings },
                filterableCategoryIds = filtersByCategory.keys,
                filterGroups = filtersByCategory[selectedCategoryId].orEmpty(),
                showFilterRows = filterRowsVisible,
                activeFilters = categoryFilters[selectedCategoryId].orEmpty(),
                onFilterChange = { key, value ->
                    val site = currentSpider
                    val categoryId = selectedCategoryId
                    if (site != null && categoryId != HOME_TAB_ID) {
                        val picked = categoryFilters[categoryId].orEmpty().toMutableMap()
                        if (value.isBlank()) picked.remove(key) else picked[key] = value
                        categoryFilters = categoryFilters + (categoryId to picked)
                        val category = (home?.categories.orEmpty()).firstOrNull { it.typeId == categoryId }
                            ?: VodCategory(categoryId, site.name)
                        scope.launch { loadCategory(site, category, picked) }
                    }
                },
                onSelectCategory = { category ->
                    if (category.typeId == HOME_TAB_ID) {
                        selectedCategoryId = HOME_TAB_ID
                    } else if (category.typeId == selectedCategoryId) {
                        // 同一个分类再点一次：显示/隐藏筛选行（不重新请求）
                        if (filtersByCategory[category.typeId].orEmpty().isNotEmpty()) {
                            filterRowsVisible = !filterRowsVisible
                        }
                    } else {
                        filterRowsVisible = true
                        currentSpider?.let { site -> scope.launch { loadCategory(site, category) } }
                    }
                },
                onOpenVod = { item -> currentSpider?.let { site -> openDetail(site, item.id, item.name) } },
                onOpenRecent = { record ->
                    // 记录里的站点可能已经不在当前配置里；这时拿它的 vodId 去别的站点查只会 400，
                    // 直接提示，不瞎猜
                    val site = config?.sites?.firstOrNull { it.key == record.siteKey }
                    if (site != null) {
                        openDetail(site, record.vodId, record.name)
                    } else {
                        toast("「" + record.name + "」来自别的配置源，用搜索重新找一次吧")
                    }
                },
            )

            Screen.Settings -> SettingsScreen(
                configUrl = configUrl,
                livesValue = livesOverride.ifBlank {
                    config?.livesUrl.orEmpty().ifBlank {
                        config?.lives?.firstOrNull()?.url.orEmpty()
                    }
                },
                wallpaperValue = wallpaperOverride.ifBlank { config?.wallpaper.orEmpty() },
                status = configStatus,
                configHistory = configHistory,
                liveHistory = liveHistory.map { it.substringBefore('|') }.filter { it.isNotBlank() },
                onPickConfigHistory = { url ->
                    scope.launch {
                        settings.saveConfigUrl(url)
                        configUrl = url
                        currentSpider = null
                        loadConfig(url)
                        toast("已切到历史配置源")
                    }
                },
                onPickLiveHistory = { name -> toast("直播源：「" + name + "」切换暂未实现") },
                onSaveConfigUrl = { url ->
                    if (url.trim() == configUrl.trim()) {
                        // 地址没变就别重载：重载会把 spider 全部重新拉一遍（十几秒骨架屏）
                        toast("配置源没有变化")
                    } else scope.launch {
                        settings.saveConfigUrl(url)
                        configUrl = url
                        currentSpider = null
                        loadConfig(url)
                        toast("已保存配置源，正在重新加载")
                    }
                },
                onSaveLives = { url ->
                    scope.launch {
                        settings.saveLivesOverride(url)
                        livesOverride = url.trim()
                        toast(if (url.isBlank()) "已恢复使用配置里的直播源" else "已保存直播源地址")
                    }
                },
                onSaveWallpaper = { url ->
                    scope.launch {
                        settings.saveWallpaperOverride(url)
                        wallpaperOverride = url.trim()
                        toast(if (url.isBlank()) "已清空壁纸地址" else "已保存壁纸地址")
                    }
                },
                onPushLink = { target -> pushLinkTarget = target },
                onNotImplemented = { name -> toast("「" + name + "」暂未实现，先保留入口") },
                onCheckUpdate = { refreshUpdate() },
                onBack = { screen = Screen.Home },
            )

            Screen.Favorites -> LibraryScreen(
                title = "收藏（" + favorites.size + "）",
                emptyText = "还没有收藏，进详情页点一下「收藏」",
                cards = favorites.map { it.toLibraryCard(siteNames()) },
                onOpen = { card ->
                    val site = siteOf(card.siteKey)
                    if (site != null) openDetail(site, card.vodId, card.item.name) else toast("该站点不在当前配置里")
                },
                onBack = { screen = Screen.Home },
            )

            Screen.History -> LibraryScreen(
                title = "历史（" + recent.size + "）",
                emptyText = "还没有观看记录",
                cards = recent.map { it.toLibraryCard(siteNames()) },
                onOpen = { card ->
                    val site = siteOf(card.siteKey)
                    if (site != null) openDetail(site, card.vodId, card.item.name) else toast("该站点不在当前配置里")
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
                // 加载完用真实片名；没加载完不要再把 vodId 当标题显示
                val vodTitle = detail?.name?.takeIf { it.isNotBlank() } ?: current.vodName

                // 后台到其它站点找同名片，找到就挂到底部悬浮条；最多 6 个站点 / 5 条结果
                LaunchedEffect(current.siteKey, current.vodId, vodTitle) {
                    val cacheKey = current.siteKey + "|" + current.vodId
                    hitsCache[cacheKey]?.let {
                        siteHits = it
                        return@LaunchedEffect
                    }
                    siteHits = emptyList()
                    hitsLoading = false
                    val cfg = config ?: return@LaunchedEffect
                    if (vodTitle.isBlank()) return@LaunchedEffect
                    // 先等预览地址解析完，别跟它抢 :spider 进程（SpiderService 是串行的）
                    kotlinx.coroutines.delay(3_000)
                    // CMS 站点（type 1）搜索又快又准；spider 站点（type 3）大多超时，只试 2 个。
                    // 全部并发 + 总预算 10 秒，避免串行把「站点」行拖到几十秒才出来。
                    val cms = cfg.sites.filter { it.key != current.siteKey && it.type == 1 }.take(6)
                    val spiders = cfg.sites.filter { it.key != current.siteKey && it.type == 3 }.take(2)
                    val candidates = cms + spiders
                    if (candidates.isEmpty()) return@LaunchedEffect
                    hitsLoading = true
                    kotlinx.coroutines.withTimeoutOrNull(10_000) {
                        coroutineScope {
                            val jobs = candidates.map { candidate ->
                                async {
                                    val results = withContext(Dispatchers.IO) {
                                        runCatching {
                                            kotlinx.coroutines.withTimeout(if (candidate.type == 3) 9_000L else 6_000L) {
                                                SourceLoader.search(context, cfg, candidate, vodTitle)
                                            }
                                        }.getOrNull().orEmpty()
                                    }
                                    // 先要片名完全一致的，没有再退回「包含」匹配（避免把综艺/花絮当成正片）
                                    val exact = results.firstOrNull {
                                        it.name.isNotBlank() && it.name.trim() == vodTitle.trim()
                                    }
                                    candidate to (exact ?: results.firstOrNull {
                                        it.name.isNotBlank() && sameName(it.name, vodTitle)
                                    })
                                }
                            }
                            for (job in jobs) {
                                if (siteHits.size >= 5) break
                                val (candidate, hit) = job.await()
                                if (hit != null && siteHits.none { it.siteKey == candidate.key }) {
                                    siteHits = siteHits + SiteHit(candidate.key, candidate.name, hit.id, hit.name)
                                }
                            }
                        }
                    }
                    hitsCache[cacheKey] = siteHits
                    hitsLoading = false
                }

                DetailScreen(
                    title = vodTitle,
                    status = detailStatus,
                    detail = detail,
                    siteHits = siteHits,
                    isFavorite = favorites.any { it.siteKey == current.siteKey && it.vodId == current.vodId },
                    onToggleFavorite = {
                        val name = detail?.name.orEmpty()
                        if (name.isBlank()) {
                            toast("详情还没加载完")
                        } else {
                            scope.launch {
                                val added = favoritesStore.toggle(
                                    FavoriteItem(
                                        siteKey = current.siteKey,
                                        vodId = current.vodId,
                                        name = name,
                                        pic = detail?.pic.orEmpty(),
                                        typeName = detail?.typeName.orEmpty(),
                                        remarks = detail?.year.orEmpty(),
                                        at = System.currentTimeMillis(),
                                    ),
                                )
                                favorites = favoritesStore.list()
                                toast(if (added) "已收藏「" + name + "」" else "已取消收藏")
                            }
                        }
                    },
                    resolvePlay = { flag, episode ->
                        val target = site ?: throw IllegalStateException("站点已失效，回首页重进")
                        playUrlFor(target, flag, episode)
                    },
                    onPlay = { flag, episode, fromPreviewMs, readyUrl, handover ->
                        if (site != null) play(site, flag, episode, vodTitle, fromPreviewMs, readyUrl, handover)
                    },
                    // 详情页预览也接着上次的进度播（片名归一化，换源通用）
                    resumeMsOf = { ordinal ->
                        val name = (detail?.name ?: vodTitle).trim()
                        if (name.isBlank()) 0L else playPosStore.read(name, ordinal)
                    },
                    onSwitchSite = { hit ->
                        siteOf(hit.siteKey)?.let { openDetail(it, hit.vodId, hit.vodName) }
                    },
                    onRetry = { if (site != null) openDetail(site, current.vodId, current.vodName) },
                    onBack = {
                        if (detailFromSearch) {
                            // 从搜索结果进来的：退回收索结果页，别跳回主页
                            detailFromSearch = false
                            screen = Screen.Home
                            showSearch = true
                        } else {
                            screen = Screen.Home
                        }
                    },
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
                episodes = current.episodes,
                episodeIndex = current.episodeIndex,
                // 片头/片尾按「这部片」存，所有集数共用
                markKey = current.siteKey + "|" + current.vodId,
                defaultHardware = playHardware,
                defaultScaleOriginal = scaleOriginal,
                defaultTunnel = tunnelMode,
                defaultSpeed = playSpeed.toFloatOrNull() ?: 1f,
                skipIntroSec = skipIntroSec.toIntOrNull() ?: 0,
                skipOutroSec = skipOutroSec.toIntOrNull() ?: 0,
                // 播放页左上角只显示片名（线路/集数不上屏）
                baseTitle = detail?.name.orEmpty(),
                // 详情页缩略播放的进度：进来接着播
                startPositionMs = current.startPositionMs,
                // 从缩略播放进来时复用那个已经解码好的播放器
                sharedPlayer = if (current.reusePlayer) handoverPlayer else null,
                onSavePosition = { at ->
                    if (current.playName.isNotBlank()) {
                        playPosStore.save(current.playName, current.playOrdinal, at)
                    }
                },
                resolvePlay = { episode ->
                    val target = siteOf(current.siteKey) ?: currentSpider
                        ?: throw IllegalStateException("站点已失效，返回详情页重进")
                    val flag = detail?.flags?.firstOrNull { it.name == current.flagName }
                        ?: throw IllegalStateException("线路已不存在：" + current.flagName)
                    val resolved = playUrlFor(target, flag, episode)
                    val parsed = splitUrlHeaders(resolved)
                    runCatching {
                        watchStore.record(
                            WatchRecord(
                                siteKey = target.key,
                                vodId = detail?.id.orEmpty(),
                                name = detail?.name.orEmpty(),
                                pic = detail?.pic.orEmpty(),
                                episode = flag.name + " · " + episode.name,
                                at = System.currentTimeMillis(),
                            ),
                        )
                        recent = watchStore.recent()
                    }
                    PlaybackSource(parsed.url, parsed.headers)
                },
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
                    // 只有切换 spider 时才给一句提示（加固包自己的 Toast 已被包名沙盒挡掉）
                    toast("已切换到「" + site.name + "」")
                    openHome(site)
                },
                onDismiss = { showSpiderPicker = false },
            )
        }


        if (showPush) {
            PushOverlay(
                onApply = { url ->
                    showPush = false
                    scope.launch {
                        settings.saveConfigUrl(url)
                        configUrl = url
                        currentSpider = null
                        loadConfig(url)
                        toast("已推送配置：" + url.take(40))
                    }
                },
                onDismiss = { showPush = false },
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
            SearchPage(
                query = searchQuery,
                status = searchStatus,
                results = searchResults,
                hotWords = hotWords,
                history = searchHistory,
                onQueryChange = { searchQuery = it },
                onSubmit = { typed ->
                    val word = typed.trim().ifBlank { searchQuery.trim() }
                    if (word.isNotBlank()) {
                        searchHistory = (listOf(word) + searchHistory.filter { it != word }).take(20)
                        scope.launch { runCatching { settings.saveSearchHistory(searchHistory) } }
                        currentSpider?.let { site -> doSearch(site, word) }
                    }
                },
                onPick = { item ->
                    showSearch = false
                    currentSpider?.let { site -> openDetail(site, item.id, item.name, fromSearch = true) }
                },
                // 退出搜索页：关页面 + 清空关键词和结果（下次进来是干净的）
                onDismiss = {
                    searchToken += 1
                    showSearch = false
                    searchQuery = ""
                    searchResults = emptyList()
                    searchStatus = LoadStatus.Idle
                },
                // 功能键里的二维码：直接在搜索页上弹扫码推送（弹窗层级已排到搜索页之后）
                onScan = { pushLinkTarget = "search" },
                siteName = currentSpider?.name.orEmpty(),
                resultSites = searchSites,
                nameIndex = nameIndex,
                onBackToSearch = {
                    // 返回输入页：让还在跑的搜索作废，别等结果回来又把结果页顶出来
                    searchToken += 1
                    searchResults = emptyList()
                    searchStatus = LoadStatus.Idle
                },
            )
        }

        pushLinkTarget?.let { target ->
            val label = when (target) {
                "config" -> "点播"
                "lives" -> "直播"
                "search" -> "搜索关键词"
                else -> "壁纸"
            }
            val current = when (target) {
                "config" -> configUrl
                "lives" -> livesOverride
                "search" -> searchQuery
                else -> wallpaperOverride
            }
            PushLinkOverlay(
                title = label,
                initial = current,
                onConfirm = { url ->
                    pushLinkTarget = null
                    when (target) {
                        "config" -> if (url.trim() == configUrl.trim()) {
                            toast("点播地址没有变化")
                        } else scope.launch {
                            settings.saveConfigUrl(url)
                            configUrl = url
                            currentSpider = null
                            loadConfig(url)
                            toast("已保存点播地址，正在重新加载")
                        }
                        "search" -> {
                            searchQuery = url.trim()
                            toast("已填入搜索词，按搜索继续")
                        }
                        "lives" -> {
                            livesOverride = url.trim()
                            scope.launch { settings.saveLivesOverride(url) }
                            toast("已保存直播源")
                        }
                        else -> {
                            wallpaperOverride = url.trim()
                            scope.launch { settings.saveWallpaperOverride(url) }
                            toast("已保存壁纸地址")
                        }
                    }
                },
                onDismiss = { pushLinkTarget = null },
            )
        }

        updateInfo?.let { info ->
            UpdateOverlay(
                info = info,
                progress = updateFraction,
                statusText = updateProgress,
                onInstall = { installUpdate() },
                onRetry = { installUpdate() },
                onLater = { updateInfo = null },
            )
        }
    }
}