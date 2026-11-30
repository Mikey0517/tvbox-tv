package com.example.tvbox.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.example.tvbox.data.VodCategory
import com.example.tvbox.data.VodItem
import com.example.tvbox.ui.theme.TvBoxColors
import com.example.tvbox.ui.theme.TvBoxDimens
import kotlinx.coroutines.delay

/**
 * 首页（v2）：
 *   左上角 = 当前 spider 名（可点，弹出 spider 列表切换）
 *   其下   = 工具栏：直播 / 搜索 / 设置
 *   再下   = 当前 spider 的分类条（滚动时吸顶）
 *   内容   = 选中分类的竖排海报网格
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    spiderName: String,
    status: LoadStatus,
    categories: List<VodCategory>,
    selectedCategoryId: String,
    items: List<VodItem>,
    statusText: String,
    emptyText: String,
    onPickSpider: () -> Unit,
    onOpenLive: () -> Unit,
    onSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectCategory: (VodCategory) -> Unit,
    onOpenVod: (VodItem) -> Unit,
) {
    val spiderRequester = remember { FocusRequester() }
    val liveRequester = remember { FocusRequester() }
    val searchRequester = remember { FocusRequester() }
    val settingsRequester = remember { FocusRequester() }
    val categoryRequesters = remember { mutableMapOf<String, FocusRequester>() }
    val posterRequesters = remember { mutableMapOf<String, FocusRequester>() }
    val listState = rememberLazyListState()
    val firstPosterRequester = remember { FocusRequester() }

    var focusPosterToken by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) { requestFocusWhenReady(spiderRequester) }

    LaunchedEffect(selectedCategoryId, focusPosterToken) {
        if (focusPosterToken == 0) return@LaunchedEffect
        delay(80)
        listState.scrollToItem(0)
    }

    TvFocusScrolling {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(TvBoxColors.Background)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(
                    start = TvBoxDimens.ScreenPadding,
                    end = TvBoxDimens.ScreenPadding,
                    top = 16.dp,
                    bottom = 12.dp,
                ),
        ) {
            // 第一行：spider 标题（可点）+ 工具栏
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SpiderTitle(
                    name = spiderName,
                    requester = spiderRequester,
                    onClick = onPickSpider,
                    onFocused = { },
                )

                Spacer(Modifier.weight(1f))

                TvChip(
                    text = "直播",
                    selected = false,
                    requester = liveRequester,
                    onClick = onOpenLive,
                )
                TvChip(
                    text = "搜索",
                    selected = false,
                    requester = searchRequester,
                    onClick = onSearch,
                )
                TvChip(
                    text = "设置",
                    selected = false,
                    requester = settingsRequester,
                    onClick = onOpenSettings,
                )
            }

            Spacer(Modifier.height(8.dp))

            when {
                status is LoadStatus.Loading -> TvStateMessage("正在拉取 " + spiderName + " 的内容…", Modifier.weight(1f))
                status is LoadStatus.Error -> TvStateMessage(status.message, Modifier.weight(1f), TvBoxColors.Error)
                categories.isEmpty() -> TvStateMessage(emptyText, Modifier.weight(1f))
                else -> {
                    // 分类条固定在顶部（等价于吸顶效果，且不依赖实验 API）
                    CategoryBar(
                        categories = categories,
                        selectedId = selectedCategoryId,
                        requesters = categoryRequesters,
                        onSelect = onSelectCategory,
                        onFocused = { },
                    )

                    LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    state = listState,
                    contentPadding = PaddingValues(bottom = 8.dp),
                ) {
                    val rows = items.chunked(7)
                    items(items = rows, key = { row -> row.first().id }) { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            row.forEach { item ->
                                PosterCard(
                                    item = item,
                                    requester = if (item == items.first()) firstPosterRequester
                                    else posterRequesters.getOrPut(item.id) { FocusRequester() },
                                    modifier = Modifier.width(118.dp),
                                    onClick = { onOpenVod(item) },
                                    onFocused = { },
                                )
                            }
                            repeat(7 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                        Spacer(Modifier.height(14.dp))
                    }
                }
                }
            }

            Spacer(Modifier.height(8.dp))
            TvHintBar(
                text = statusText.ifBlank { "点左上角切换站点 · 方向键选片 · OK 进入详情" },
            )
        }
    }
}

/** 左上角的站点标题，点击弹出 spider 列表。 */
@Composable
private fun SpiderTitle(
    name: String,
    requester: FocusRequester,
    onClick: () -> Unit,
    onFocused: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    LaunchedEffect(focused) { if (focused) onFocused() }

    Row(
        modifier = Modifier
            .focusRequester(requester)
            .focusable(interactionSource = interactionSource)
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown &&
                    (event.key == Key.DirectionCenter || event.key == Key.Enter)
                ) {
                    onClick()
                    true
                } else {
                    false
                }
            }
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = name,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = TvBoxColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "▾",
            fontSize = 18.sp,
            color = if (focused) TvBoxColors.Accent else TvBoxColors.TextMuted,
        )
    }
}
