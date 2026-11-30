package com.example.tvbox.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import com.example.tvbox.data.TvBoxConfig
import com.example.tvbox.data.TvBoxLive
import com.example.tvbox.data.TvBoxSite
import com.example.tvbox.data.typeLabel
import com.example.tvbox.ui.theme.TvBoxColors
import com.example.tvbox.ui.theme.TvBoxDimens
import kotlinx.coroutines.delay

private sealed interface HomeTab {
    val id: String
    val label: String

    data object All : HomeTab {
        override val id = "all"
        override val label = "全部"
    }

    data object Direct : HomeTab {
        override val id = "direct"
        override val label = "直连"
    }

    data object Spider : HomeTab {
        override val id = "spider"
        override val label = "Spider"
    }

    data class Group(val name: String) : HomeTab {
        override val id = "group:" + name
        override val label = name
    }

    data object Lives : HomeTab {
        override val id = "lives"
        override val label = "直播"
    }

    data object Settings : HomeTab {
        override val id = "settings"
        override val label = "设置"
    }
}

private data class HomeRow(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val action: HomeRowAction = HomeRowAction.None,
    val liveIndex: Int = -1,
)

private enum class HomeRowAction { None, Retry, OpenSettings, OpenLive }

/**
 * 首页：顶部状态栏 + 筛选胶囊 + 两列站点卡片 + 底部按键提示。
 * 焦点与触摸都支持：点一下卡片就进站点，遥控器方向键也能走。
 */
@Composable
fun HomeScreen(
    configUrl: String,
    status: LoadStatus,
    config: TvBoxConfig?,
    onOpenSettings: () -> Unit,
    onRetry: () -> Unit,
    onOpenSite: (TvBoxSite) -> Unit,
    onOpenLive: (TvBoxLive) -> Unit,
) {
    TvFocusScrolling {
        HomeContent(
            configUrl = configUrl,
            status = status,
            config = config,
            onOpenSettings = onOpenSettings,
            onRetry = onRetry,
            onOpenSite = onOpenSite,
            onOpenLive = onOpenLive,
        )
    }
}

@Composable
private fun HomeContent(
    configUrl: String,
    status: LoadStatus,
    config: TvBoxConfig?,
    onOpenSettings: () -> Unit,
    onRetry: () -> Unit,
    onOpenSite: (TvBoxSite) -> Unit,
    onOpenLive: (TvBoxLive) -> Unit,
) {
    val tabs = remember(config) {
        buildList {
            add(HomeTab.All)
            if (config != null) {
                add(HomeTab.Direct)
                add(HomeTab.Spider)
            }
            config?.groups?.forEach { add(HomeTab.Group(it)) }
            if (config != null && (config.lives.isNotEmpty() || config.livesUrl.isNotBlank())) {
                add(HomeTab.Lives)
            }
        }
    }

    var selectedTabId by remember { mutableStateOf(HomeTab.All.id) }
    var focusListToken by remember { mutableIntStateOf(0) }
    var focusTabToken by remember { mutableIntStateOf(0) }
    var statusText by remember { mutableStateOf("方向键移动 · OK 进入 · 也可直接点击") }

    LaunchedEffect(tabs) {
        if (tabs.none { it.id == selectedTabId }) selectedTabId = HomeTab.All.id
    }

    val rows = remember(config, selectedTabId, status) { buildRows(config, selectedTabId, status) }
    val tabRowState = rememberLazyListState()
    val listState = rememberLazyListState()

    val settingsRequester = remember { FocusRequester() }
    val tabRequesters = remember { mutableMapOf<String, FocusRequester>() }
    val rowRequesters = remember { mutableMapOf<String, FocusRequester>() }
    fun tabRequester(id: String): FocusRequester = tabRequesters.getOrPut(id) { FocusRequester() }
    fun rowRequester(id: String): FocusRequester = rowRequesters.getOrPut(id) { FocusRequester() }

    LaunchedEffect(Unit) { requestFocusWhenReady(tabRequester(HomeTab.All.id)) }

    LaunchedEffect(selectedTabId, focusListToken) {
        if (focusListToken == 0) return@LaunchedEffect
        delay(120)
        listState.scrollToItem(0)
        rows.firstOrNull()?.let { first -> requestFocusWhenReady(rowRequester(first.id), maxFrames = 40) }
    }

    LaunchedEffect(selectedTabId, focusTabToken) {
        if (focusTabToken == 0) return@LaunchedEffect
        val index = tabs.indexOfFirst { it.id == selectedTabId }
        if (index >= 0) tabRowState.scrollToItem(index)
        requestFocusWhenReady(tabRequester(selectedTabId))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TvBoxColors.Background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(
                start = TvBoxDimens.ScreenPadding,
                end = TvBoxDimens.ScreenPadding,
                top = 20.dp,
                bottom = 14.dp,
            ),
    ) {
        TvTopBar(
            title = "TVBox TV",
            subtitle = if (configUrl.isBlank()) "未配置" else hostOf(configUrl),
            status = summaryLine(configPath = configUrl, config = config, status = status),
            statusColor = if (status is LoadStatus.Error) TvBoxColors.Error else TvBoxColors.TextMuted,
            trailing = {
                TvChip(
                    text = "设置",
                    selected = false,
                    requester = settingsRequester,
                    onClick = onOpenSettings,
                    onFocused = { statusText = "打开设置" },
                )
            },
        )

        Spacer(Modifier.height(14.dp))

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            state = tabRowState,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 4.dp),
        ) {
            items(items = tabs, key = { it.id }) { tab ->
                TvChip(
                    text = tab.label,
                    selected = tab.id == selectedTabId,
                    requester = tabRequester(tab.id),
                    onClick = {
                        selectedTabId = tab.id
                        focusListToken += 1
                    },
                    onMoveDown = {
                        selectedTabId = tab.id
                        focusListToken += 1
                    },
                    onFocused = { statusText = "筛选：" + tab.label },
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        if (rows.isEmpty()) {
            TvStateMessage(
                text = when {
                    config == null && status is LoadStatus.Loading -> "正在拉取配置…"
                    config == null -> "还没有配置源，先到「设置」填一个 TVBox 配置地址"
                    else -> "这个分组里没有内容"
                },
                modifier = Modifier.weight(1f),
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                state = listState,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                // 两列卡片：电视上横向空间大，两列比单列少翻一半的屏
                val pairs = rows.chunked(2)
                items(items = pairs, key = { pair -> pair.first().id }) { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        pair.forEach { row ->
                            TvItemCard(
                                title = row.title,
                                subtitle = row.subtitle,
                                badge = row.badge,
                                requester = rowRequester(row.id),
                                isFirstInList = row == rows.first(),
                                modifier = Modifier.weight(1f),
                                badgeColor = badgeColorOf(row.badge),
                                onClick = {
                                    when (row.action) {
                                        HomeRowAction.Retry -> onRetry()
                                        HomeRowAction.OpenSettings -> onOpenSettings()
                                        HomeRowAction.OpenLive -> {
                                            config?.lives?.getOrNull(row.liveIndex)?.let(onOpenLive)
                                        }
                                        HomeRowAction.None -> {
                                            val site = config?.sites?.firstOrNull { it.key == row.id }
                                            if (site != null) onOpenSite(site)
                                        }
                                    }
                                },
                                onFocused = { statusText = row.title },
                                onMoveUp = { focusTabToken += 1 },
                            )
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        TvHintBar(text = statusText)
    }
}

private fun badgeColorOf(badge: String) = when (badge) {
    "SPIDER" -> TvBoxColors.Accent
    "JSON", "XML" -> TvBoxColors.Success
    "HLS", "LIVE" -> TvBoxColors.Warning
    "RETRY" -> TvBoxColors.Error
    else -> TvBoxColors.TextSecondary
}

private fun buildRows(
    config: TvBoxConfig?,
    selectedTabId: String,
    status: LoadStatus,
): List<HomeRow> = buildList {
    if (config == null) {
        if (status is LoadStatus.Error) {
            add(HomeRow("__retry__", "重试加载", status.message.take(120), "RETRY", HomeRowAction.Retry))
            add(HomeRow("__settings__", "去设置里改地址", "重新拉取配置源", "SETUP", HomeRowAction.OpenSettings))
        }
        return@buildList
    }

    if (selectedTabId == HomeTab.Lives.id) {
        if (config.livesUrl.isNotBlank()) {
            add(HomeRow("lives-url", "远程直播列表", config.livesUrl, "URL"))
        }
        config.lives.forEachIndexed { index, live ->
            add(
                HomeRow(
                    id = "live-" + index,
                    title = live.name,
                    subtitle = listOf(hostOf(live.url), live.group).filter { it.isNotBlank() }.joinToString(" · "),
                    badge = if (live.api.isNotBlank()) "API" else "HLS",
                    action = HomeRowAction.OpenLive,
                    liveIndex = index,
                ),
            )
        }
        return@buildList
    }

    val sites: List<TvBoxSite> = when (selectedTabId) {
        HomeTab.All.id -> config.sites
        HomeTab.Direct.id -> config.sites.filter { it.type == 0 || it.type == 1 }
        HomeTab.Spider.id -> config.sites.filter { it.type == 3 }
        else -> {
            val groupName = selectedTabId.removePrefix("group:")
            config.sites.filter { site ->
                if (site.groups.isEmpty()) groupName == TvBoxConfig.UNGROUPED else site.groups.contains(groupName)
            }
        }
    }

    sites.forEach { site ->
        add(
            HomeRow(
                id = site.key,
                title = site.name,
                subtitle = listOf(hostOf(site.api), site.groups.firstOrNull().orEmpty())
                    .filter { it.isNotBlank() }
                    .joinToString(" · "),
                badge = site.typeLabel(),
            ),
        )
    }
}

private fun summaryLine(configPath: String, config: TvBoxConfig?, status: LoadStatus): String = when {
    configPath.isBlank() -> "未配置"
    status is LoadStatus.Loading -> "加载中…"
    status is LoadStatus.Error -> "加载失败"
    config != null -> config.sites.size.toString() + " 个站点 · " +
        config.groups.size + " 个分组 · 直播 " +
        (config.lives.size + if (config.livesUrl.isNotBlank()) 1 else 0) + " 路"
    else -> ""
}

internal fun hostOf(url: String): String {
    if (url.isBlank()) return ""
    val withoutScheme = url.substringAfter("://", url)
    val host = withoutScheme.substringBefore('/').substringBefore('?')
    return host.ifBlank { url.take(40) }
}
