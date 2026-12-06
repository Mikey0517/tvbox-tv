package com.example.tvbox.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.FilterAlt
// 参考 App 用的是描边图标
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.RepeatMode
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.example.tvbox.data.VodCategory
import com.example.tvbox.data.VodItem
import com.example.tvbox.data.WatchRecord
import com.example.tvbox.ui.theme.TvBoxColors
import com.example.tvbox.ui.theme.TvBoxDimens

const val HOME_TAB_ID = "__home__"

/**
 * 首页：
 *   spider 标题 → 分类条（首页在第一位）→ 工具栏 → 内容
 *   「首页」内容 = 最近观看（横滑）+ 更新推荐（6 列竖排网格）
 *   向上滚动时收起标题与工具栏，分类条常驻。
 */
@Composable
fun HomeScreen(
    spiderName: String,
    categories: List<VodCategory>,
    selectedCategoryId: String,
    homeItems: List<VodItem>,
    categoryItems: List<VodItem>,
    recent: List<WatchRecord>,
    /** 站点 key -> 名字，最近观看卡片左上角的角标用。 */
    siteNames: Map<String, String> = emptyMap(),
    loading: Boolean,
    errorText: String? = null,
    onRetry: () -> Unit = {},
    onPickSpider: () -> Unit,
    onOpenLive: () -> Unit,
    onSearch: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenHistory: () -> Unit,
    onPush: () -> Unit,
    onOpenSettings: () -> Unit,
    /** 有筛选维度的分类 typeId（这些分类的 chip 才画漏斗图标） */
    filterableCategoryIds: Set<String> = emptySet(),
    /** 当前分类的筛选维度（选中分类后按行铺开，和参考 App 一致，不弹窗） */
    filterGroups: List<com.example.tvbox.data.FilterGroup> = emptyList(),
    /** 当前分类已生效的筛选：维度 key -> 值 */
    activeFilters: Map<String, String> = emptyMap(),
    /** 点某个筛选值：value 为空表示「全部」 */
    onFilterChange: (key: String, value: String) -> Unit = { _, _ -> },
    /** 筛选行是否展开：点同一个分类 chip 可以来回切 */
    showFilterRows: Boolean = true,
    onSelectCategory: (VodCategory) -> Unit,
    onOpenVod: (VodItem) -> Unit,
    onOpenRecent: (WatchRecord) -> Unit,
) {
    val spiderRequester = remember { FocusRequester() }
    val liveRequester = remember { FocusRequester() }
    // 工具栏占位块的呼吸动画（站点没加载完时用）
    val quickActionPulse by rememberInfiniteTransition(label = "quick-action-skeleton").animateFloat(
        initialValue = 0.35f,
        targetValue = 0.7f,
        animationSpec = infiniteRepeatable(animation = tween(800), repeatMode = RepeatMode.Reverse),
        label = "quick-action-alpha",
    )
    val searchRequester = remember { FocusRequester() }
    val settingsRequester = remember { FocusRequester() }
    val favoritesRequester = remember { FocusRequester() }
    val historyRequester = remember { FocusRequester() }
    val pushRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()
    val layoutScope = rememberCoroutineScope()
    val categoryRequesters = remember { mutableMapOf<String, FocusRequester>() }
    val posterRequesters = remember { mutableMapOf<String, FocusRequester>() }

    var collapsed by remember { mutableStateOf(false) }
    val shouldCollapse by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 24
        }
    }
    LaunchedEffect(shouldCollapse) { collapsed = shouldCollapse }

    LaunchedEffect(Unit) { requestFocusWhenReady(spiderRequester) }

    // 全 App 统一卡片宽度：屏幕宽度按 6 等分（减去左右留白与 5 个间距）
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    val cardWidth = (screenWidth - TvBoxDimens.ScreenPadding * 2 - 8.dp * 5) / 6

    val tabs = remember(categories) {
        listOf(VodCategory(HOME_TAB_ID, "首页")) + categories
    }
    val isHome = selectedCategoryId == HOME_TAB_ID
    val items = if (isHome) homeItems else categoryItems

    TvFocusScrolling {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(TvBoxColors.Background)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical))
                .padding(
                    start = TvBoxDimens.ScreenPadding,
                    end = TvBoxDimens.ScreenPadding,
                    top = 12.dp,
                    bottom = 10.dp,
                ),
        ) {
            // 只有「首页」才显示站点名 + 时钟；切到其它分类时整块收起，给内容腾地方
            AnimatedVisibility(
                visible = !collapsed && isHome,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 站点名没回来之前先给占位块，不要空一块
                    if (spiderName.isBlank() && loading) {
                        // 和真实站点名同高（SpiderTitle 的 Row 固定 26dp），加载完不会抖
                        Box(Modifier.height(26.dp), contentAlignment = Alignment.CenterStart) {
                            SkeletonBox(width = 148.dp, height = 18.dp, radius = 6.dp)
                        }
                    } else {
                        SpiderTitle(
                            name = spiderName.ifBlank { "选择站点" },
                            requester = spiderRequester,
                            onClick = onPickSpider,
                            // 下键直接落到分类条上的「首页」，别让焦点乱跳
                            onMoveDown = {
                                val target = categoryRequesters[selectedCategoryId]
                                    ?: categoryRequesters[tabs.firstOrNull()?.typeId.orEmpty()]
                                if (target != null) {
                                    layoutScope.launch { requestFocusWhenReady(target) }
                                }
                            },
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Clock()
                }
            }

            // 分类条：首页在最前，紧凑尺寸
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 6.dp),
            ) {
                if (tabs.size <= 1 && loading) {
                    // 分类还没回来：按 CategoryChipSkeletonWidths 呼吸占位
                    itemsIndexed(items = categorySkeletonWidths) { index, width ->
                        // 和真实分类 chip（small=true：14sp + 8dp 上下内边距，24dp 胶囊）同形同高
                        SkeletonBox(width = width, height = 35.dp, radius = 24.dp)
                    }
                } else {
                    items(items = tabs, key = { it.typeId }) { category ->
                        TvChip(
                            text = category.name,
                            selected = category.typeId == selectedCategoryId,
                            requester = categoryRequesters.getOrPut(category.typeId) { FocusRequester() },
                            onClick = { onSelectCategory(category) },
                            small = true,
                            radius = 24.dp,
                            // 首页不带漏斗图标；只有配置里真有筛选维度的分类才画（否则点了也没东西）
                            trailingIcon = if (category.typeId in filterableCategoryIds) {
                                Icons.Filled.FilterAlt
                            } else {
                                null
                            },
                        )
                    }
                }
            }

            // 筛选：选中分类后按维度一行一行铺开（电影筛选就是这样：类型/地区/排序/年代），
            // 点一下立刻按新条件重拉列表，没有"确定"按钮、没有弹窗。
            if (!isHome && showFilterRows && filterGroups.isNotEmpty()) {
                filterGroups.forEach { group ->
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 6.dp),
                    ) {
                        item(key = group.key + "/all") {
                            TvChip(
                                text = "全部" + group.name,
                                selected = activeFilters[group.key].isNullOrBlank(),
                                requester = remember { FocusRequester() },
                                radius = 18.dp,
                                small = true,
                                onClick = { onFilterChange(group.key, "") },
                            )
                        }
                        // spider 自己也会给一个「全部」，和上面那项重复，过滤掉
                        items(
                            group.values.filterNot { it.name.startsWith("全部") },
                            key = { group.key + "/" + it.value },
                        ) { value ->
                            TvChip(
                                text = value.name,
                                selected = activeFilters[group.key] == value.value,
                                requester = remember { FocusRequester() },
                                radius = 18.dp,
                                small = true,
                                onClick = { onFilterChange(group.key, value.value) },
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = !collapsed && isHome,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (loading && spiderName.isBlank()) {
                        // 站点还没加载出来：这一排先用同尺寸占位块，免得点了进到空站点里
                        repeat(6) {
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .alpha(quickActionPulse)
                                    .background(TvBoxColors.Surface, RoundedCornerShape(8.dp)),
                            )
                        }
                    } else {
                        QuickAction("直播", Icons.Outlined.LiveTv, liveRequester, onOpenLive, Modifier.weight(1f))
                        QuickAction("搜索", Icons.Outlined.Search, searchRequester, onSearch, Modifier.weight(1f))
                        QuickAction("收藏", Icons.Outlined.StarBorder, favoritesRequester, onOpenFavorites, Modifier.weight(1f))
                        QuickAction("推送", Icons.Outlined.CloudUpload, pushRequester, onPush, Modifier.weight(1f))
                        QuickAction("历史", Icons.Outlined.History, historyRequester, onOpenHistory, Modifier.weight(1f))
                        QuickAction("设置", Icons.Outlined.Settings, settingsRequester, onOpenSettings, Modifier.weight(1f))
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                state = listState,
                contentPadding = PaddingValues(bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // 最近观看是跨站点的历史，切 spider 也要在：只有换配置源时才可能没有
                if (isHome) {
                    item("recent") {
                        Column {
                            SectionLabel("最近观看")
                            if (recent.isEmpty()) {
                                Text(
                                    text = "看过的片子会出现在这里",
                                    fontSize = 13.sp,
                                    color = TvBoxColors.TextMuted,
                                    modifier = Modifier.padding(bottom = 6.dp),
                                )
                            } else {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(items = recent, key = { it.siteKey + it.vodId }) { record ->
                                        PosterCard(
                                            item = VodItem(
                                                id = record.vodId,
                                                name = record.name,
                                                pic = record.pic,
                                                remarks = record.episode,
                                                year = "",
                                                area = "",
                                                typeName = "",
                                            ),
                                            requester = posterRequesters.getOrPut("recent-" + record.vodId) { FocusRequester() },
                                            modifier = Modifier.width(cardWidth),
                                            siteLabel = siteNames[record.siteKey] ?: record.siteKey,
                                            progressLabel = record.episode.substringAfterLast("·").trim()
                                                .ifBlank { record.episode },
                                            onClick = { onOpenRecent(record) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 「更新推荐」这个标题一直在：加载中下面是骨架，空就一句提示
                if (isHome) {
                    item("update-label") { SectionLabel("更新推荐") }
                }

                if (errorText != null) {
                    // 配置拉不到 / 站点挂了：不能一直挂着骨架，要让用户能重试或去设置
                    item("error") {
                        Column(Modifier.padding(top = 24.dp)) {
                            TvStateMessage(errorText, color = TvBoxColors.Error)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TvChip(
                                    text = "重试",
                                    selected = false,
                                    requester = remember { FocusRequester() },
                                    radius = 8.dp,
                                    onClick = onRetry,
                                )
                                TvChip(
                                    text = "设置",
                                    selected = false,
                                    requester = remember { FocusRequester() },
                                    radius = 8.dp,
                                    onClick = onOpenSettings,
                                )
                            }
                        }
                    }
                    return@LazyColumn
                }

                if (loading) {
                    item("skeleton") { SkeletonGrid() }
                    return@LazyColumn
                }

                if (items.isEmpty()) {
                    // 有的站点（豆瓣推荐这类）首页本来就没有推荐内容，只有分类
                    item("empty") {
                        TvStateMessage(
                            if (isHome) "这个站点首页没有推荐内容，点上面的分类看看" else "这个分类没有内容",
                            Modifier.padding(top = 24.dp),
                        )
                    }
                    return@LazyColumn
                }

                if (isHome) {
                    val rows = homeItems.chunked(6)
                    items(items = rows, key = { row -> "home-" + row.first().id }) { row ->
                        PosterRow(row = row, cardWidth = cardWidth, requesters = posterRequesters, onOpenVod = onOpenVod)
                    }
                } else {
                    val rows = items.chunked(6)
                    items(items = rows, key = { row -> "cat-" + row.first().id }) { row ->
                        PosterRow(row = row, cardWidth = cardWidth, requesters = posterRequesters, onOpenVod = onOpenVod)
                    }
                }
            }
        }
    }
}

@Composable
private fun PosterRow(
    row: List<VodItem>,
    cardWidth: androidx.compose.ui.unit.Dp,
    requesters: MutableMap<String, FocusRequester>,
    onOpenVod: (VodItem) -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        row.forEach { item ->
            PosterCard(
                item = item,
                requester = requesters.getOrPut(item.id) { FocusRequester() },
                modifier = Modifier.width(cardWidth),
                onClick = { onOpenVod(item) },
            )
        }
        repeat(6 - row.size) { Spacer(Modifier.width(cardWidth)) }
    }
}

/** 右上角时钟（状态栏隐藏后由它显示时间）。 */
@Composable
private fun Clock() {
    val text by androidx.compose.runtime.produceState(initialValue = nowText()) {
        while (true) {
            value = nowText()
            kotlinx.coroutines.delay(1_000)
        }
    }
    // 参考 App 右上角是「月/日 时:分:秒」
    Text(text = text, fontSize = 15.sp, color = TvBoxColors.TextSecondary)
}

private fun nowText(): String {
    val calendar = java.util.Calendar.getInstance()
    return String.format(
        "%02d/%02d %02d:%02d:%02d",
        calendar.get(java.util.Calendar.MONTH) + 1,
        calendar.get(java.util.Calendar.DAY_OF_MONTH),
        calendar.get(java.util.Calendar.HOUR_OF_DAY),
        calendar.get(java.util.Calendar.MINUTE),
        calendar.get(java.util.Calendar.SECOND),
    )
}

/** 分类条占位宽度（按常见分类名字长度凑的，视觉上不整齐划一）。 */
private val categorySkeletonWidths = listOf(56.dp, 72.dp, 56.dp, 64.dp, 56.dp, 72.dp)

/** 通用骨架块：呼吸动画，尺寸自己给。 */
@Composable
private fun SkeletonBox(width: androidx.compose.ui.unit.Dp, height: androidx.compose.ui.unit.Dp, radius: androidx.compose.ui.unit.Dp) {
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "skeleton-box")
    val alpha by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.55f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(900),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "skeleton-box-alpha",
    )
    Box(
        modifier = Modifier
            .size(width = width, height = height)
            .background(TvBoxColors.Border.copy(alpha = alpha), RoundedCornerShape(radius)),
    )
}

/** 占位骨架：加载时按同样的 6 列网格呼吸，避免大片空白。 */
@Composable
private fun SkeletonGrid() {
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.55f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(900),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "skeleton-alpha",
    )

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        repeat(2) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(6) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(2f / 3f)
                            .background(TvBoxColors.Border.copy(alpha = alpha), RoundedCornerShape(12.dp)),
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        fontSize = 19.sp,
        fontWeight = FontWeight.SemiBold,
        color = TvBoxColors.TextSecondary,
        modifier = Modifier.padding(bottom = 8.dp),
    )
}

/** 工具栏上的一个大按钮：图标 + 文字（参考 App 的直播/搜索/收藏/推送/历史/设置）。 */
@Composable
private fun QuickAction(
    label: String,
    icon: ImageVector,
    requester: FocusRequester,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TvTile(
        // 6 个按钮等分屏幕宽度，图标+文字整体居中；
        // 分类 chip 是胶囊（左右很圆），工具栏按钮只留小圆角，两者分工明确
        modifier = modifier.height(52.dp),
        onClick = onClick,
        requester = requester,
        contentPadding = PaddingValues(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
        radius = 8.dp,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            androidx.tv.material3.Icon(
                imageVector = icon,
                contentDescription = null,
                tint = TvBoxColors.TextSecondary,
                modifier = Modifier.size(24.dp),
            )
            Text(text = label, fontSize = 16.sp, color = TvBoxColors.TextSecondary, maxLines = 1)
        }
    }
}

/** 左上角站点标题（点击弹出列表）。 */
@Composable
private fun SpiderTitle(
    name: String,
    requester: FocusRequester,
    onClick: () -> Unit,
    onMoveDown: () -> Unit = {},
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    Row(
        modifier = Modifier
            // 固定高度：骨架占位和真实标题必须一样高，否则加载完会抖一下
            .height(26.dp)
            .focusRequester(requester)
            .focusable(interactionSource = interactionSource)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) {
                    false
                } else {
                    when (event.key) {
                        Key.DirectionCenter, Key.Enter -> {
                            onClick()
                            true
                        }
                        Key.DirectionDown -> {
                            onMoveDown()
                            true
                        }
                        else -> false
                    }
                }
            }
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = name,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (focused) TvBoxColors.Accent else TvBoxColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(6.dp))
        Text(text = "▾", fontSize = 14.sp, color = TvBoxColors.TextMuted)
    }
}
