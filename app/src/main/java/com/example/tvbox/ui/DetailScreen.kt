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
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.example.tvbox.data.VodDetail
import com.example.tvbox.data.VodEpisode
import com.example.tvbox.data.VodFlag
import com.example.tvbox.ui.theme.TvBoxColors
import com.example.tvbox.ui.theme.TvBoxDimens
import kotlinx.coroutines.delay

/** 详情页：片名/简介 + 线路胶囊 + 剧集网格（4 列）。 */
@Composable
fun DetailScreen(
    title: String,
    status: LoadStatus,
    detail: VodDetail?,
    onPlay: (VodFlag, VodEpisode) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    var selectedFlagIndex by remember { mutableIntStateOf(0) }
    var statusText by remember { mutableStateOf("OK/点击 播放 · 返回键上一页") }
    var focusEpisodeToken by remember { mutableIntStateOf(0) }
    var focusChipToken by remember { mutableIntStateOf(0) }

    val chipRowState = rememberLazyListState()
    val episodeListState = rememberLazyListState()
    val chipRequesters = remember { mutableMapOf<String, FocusRequester>() }
    val episodeRequesters = remember { mutableMapOf<String, FocusRequester>() }
    fun chipRequester(id: String): FocusRequester = chipRequesters.getOrPut(id) { FocusRequester() }
    fun episodeRequester(id: String): FocusRequester = episodeRequesters.getOrPut(id) { FocusRequester() }

    val flags = detail?.flags.orEmpty()
    val episodes = flags.getOrNull(selectedFlagIndex)?.episodes.orEmpty()

    LaunchedEffect(flags.size) { if (flags.isNotEmpty()) requestFocusWhenReady(chipRequester("chip-0")) }

    LaunchedEffect(selectedFlagIndex, focusEpisodeToken) {
        if (focusEpisodeToken == 0) return@LaunchedEffect
        delay(120)
        episodeListState.scrollToItem(0)
        episodes.firstOrNull()?.let {
            requestFocusWhenReady(episodeRequester("ep-" + selectedFlagIndex + "-" + it.url), maxFrames = 40)
        }
    }

    LaunchedEffect(selectedFlagIndex, focusChipToken) {
        if (focusChipToken == 0) return@LaunchedEffect
        if (selectedFlagIndex >= 0) chipRowState.scrollToItem(selectedFlagIndex)
        requestFocusWhenReady(chipRequester("chip-" + selectedFlagIndex))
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
                title = detail?.name ?: title,
                subtitle = listOf(detail?.year.orEmpty(), detail?.area.orEmpty(), detail?.typeName.orEmpty())
                    .filter { it.isNotBlank() }
                    .joinToString(" · "),
                status = when (status) {
                    is LoadStatus.Loading -> "加载中…"
                    is LoadStatus.Error -> "加载失败"
                    else -> statusText
                },
                statusColor = if (status is LoadStatus.Error) TvBoxColors.Error else TvBoxColors.TextMuted,
            )

            if (detail?.content?.isNotBlank() == true) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = detail.content.replace(Regex("<[^>]+>"), " ").trim(),
                    fontSize = 14.sp,
                    color = TvBoxColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(14.dp))

            when {
                status is LoadStatus.Loading -> TvStateMessage("正在拉取详情…", Modifier.weight(1f))
                status is LoadStatus.Error -> TvStateMessage(status.message, Modifier.weight(1f), TvBoxColors.Error)
                detail == null -> TvStateMessage("没有详情数据", Modifier.weight(1f))
                else -> {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        state = chipRowState,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                    ) {
                        items(items = flags, key = { "flag-" + it.name }) { flag ->
                            val index = flags.indexOf(flag)
                            TvChip(
                                text = flag.name + " · " + flag.episodes.size + " 集",
                                selected = index == selectedFlagIndex,
                                requester = chipRequester("chip-" + index),
                                onClick = {
                                    selectedFlagIndex = index
                                    focusEpisodeToken += 1
                                },
                                onMoveDown = {
                                    selectedFlagIndex = index
                                    focusEpisodeToken += 1
                                },
                                onFocused = { statusText = "线路：" + flag.name },
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        state = episodeListState,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                    ) {
                        val rows = episodes.chunked(4)
                        items(items = rows, key = { row -> "row-" + selectedFlagIndex + "-" + row.first().url }) { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                row.forEach { episode ->
                                    TvChip(
                                        text = episode.name,
                                        selected = false,
                                        requester = episodeRequester("ep-" + selectedFlagIndex + "-" + episode.url),
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            statusText = "开始播放：" + episode.name
                                            onPlay(flags[selectedFlagIndex], episode)
                                        },
                                        onMoveDown = null,
                                        onFocused = { statusText = episode.name },
                                    )
                                }
                                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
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
