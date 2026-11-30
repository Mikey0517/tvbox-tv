package com.example.tvbox.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import com.example.tvbox.data.LiveChannel
import com.example.tvbox.data.LivePlaylist
import com.example.tvbox.ui.theme.TvBoxColors
import com.example.tvbox.ui.theme.TvBoxDimens
import kotlinx.coroutines.delay

private const val ALL_GROUPS = "全部"

/** 直播频道列表：分组胶囊 + 两列频道卡片。 */
@Composable
fun LiveScreen(
    title: String,
    status: LoadStatus,
    playlist: LivePlaylist?,
    onPlay: (LiveChannel) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    val groups = remember(playlist) { buildList { add(ALL_GROUPS); playlist?.groups?.forEach { add(it) } } }
    var selectedGroup by remember { mutableStateOf(ALL_GROUPS) }
    var statusText by remember { mutableStateOf("返回键回首页 · OK/点击 播放") }
    var focusChannelToken by remember { mutableIntStateOf(0) }
    var focusChipToken by remember { mutableIntStateOf(0) }

    val chipRowState = rememberLazyListState()
    val listState = rememberLazyListState()
    val chipRequesters = remember { mutableMapOf<String, FocusRequester>() }
    val channelRequesters = remember { mutableMapOf<String, FocusRequester>() }
    fun chipRequester(id: String): FocusRequester = chipRequesters.getOrPut(id) { FocusRequester() }
    fun channelRequester(id: String): FocusRequester = channelRequesters.getOrPut(id) { FocusRequester() }

    val channels = remember(playlist, selectedGroup) {
        val all = playlist?.channels.orEmpty()
        if (selectedGroup == ALL_GROUPS) all else all.filter { it.group == selectedGroup }
    }

    LaunchedEffect(Unit) { requestFocusWhenReady(chipRequester(ALL_GROUPS)) }

    LaunchedEffect(selectedGroup, focusChannelToken) {
        if (focusChannelToken == 0) return@LaunchedEffect
        delay(120)
        listState.scrollToItem(0)
        channels.firstOrNull()?.let {
            requestFocusWhenReady(channelRequester(it.name + "|" + it.url), maxFrames = 40)
        }
    }

    LaunchedEffect(selectedGroup, focusChipToken) {
        if (focusChipToken == 0) return@LaunchedEffect
        val index = groups.indexOf(selectedGroup)
        if (index >= 0) chipRowState.scrollToItem(index)
        requestFocusWhenReady(chipRequester(selectedGroup))
    }

    TvFocusScrolling {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(TvBoxColors.Background)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical))
                .padding(
                    start = TvBoxDimens.ScreenPadding,
                    end = TvBoxDimens.ScreenPadding,
                    top = 20.dp,
                    bottom = 14.dp,
                ),
        ) {
            TvTopBar(
                title = title.ifBlank { "直播" },
                subtitle = playlist?.let { it.channels.size.toString() + " 个频道 · " + it.format } ?: "",
                status = when (status) {
                    is LoadStatus.Loading -> "加载中…"
                    is LoadStatus.Error -> "加载失败"
                    else -> statusText
                },
                statusColor = if (status is LoadStatus.Error) TvBoxColors.Error else TvBoxColors.TextMuted,
            )

            Spacer(Modifier.height(12.dp))

            when {
                status is LoadStatus.Loading -> TvStateMessage("正在拉取直播列表…", Modifier.weight(1f))
                status is LoadStatus.Error -> TvStateMessage(status.message, Modifier.weight(1f), TvBoxColors.Error)
                playlist == null || channels.isEmpty() -> TvStateMessage("这个分组没有频道", Modifier.weight(1f))
                else -> {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        state = chipRowState,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                    ) {
                        items(items = groups, key = { it }) { group ->
                            TvChip(
                                text = group,
                                selected = group == selectedGroup,
                                requester = chipRequester(group),
                                onClick = {
                                    selectedGroup = group
                                    focusChannelToken += 1
                                },
                                onMoveDown = {
                                    selectedGroup = group
                                    focusChannelToken += 1
                                },
                                onFocused = { statusText = "分组：" + group },
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                    ) {
                        val pairs = channels.chunked(2)
                        items(items = pairs, key = { it.first().name + "|" + it.first().url }) { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                pair.forEach { channel ->
                                    TvItemCard(
                                        title = channel.name,
                                        subtitle = channel.url.take(70),
                                        badge = channel.group.ifBlank { "LIVE" }.take(6),
                                        requester = channelRequester(channel.name + "|" + channel.url),
                                        isFirstInList = channel == channels.first(),
                                        modifier = Modifier.weight(1f),
                                        badgeColor = TvBoxColors.Warning,
                                        onClick = { onPlay(channel) },
                                        onFocused = { statusText = channel.name },
                                        onMoveUp = { focusChipToken += 1 },
                                    )
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            TvHintBar(text = statusText)
        }
    }
}
