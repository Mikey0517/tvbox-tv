package com.example.tvbox.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.compose.PlayerSurface
import androidx.tv.material3.Text
import com.example.tvbox.data.VodEpisode
import com.example.tvbox.net.splitUrlHeaders
import com.example.tvbox.ui.theme.TvBoxColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 解析出来的可播地址 + 需要随请求带上的头。 */
data class PlaybackSource(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
)

/**
 * 播放页：Media3 + PlayerSurface。
 *
 * 遥控器：
 *   OK 暂停/继续，← → 快退/快进 10 秒，↑ 进底部操作栏，返回键退出并释放播放器。
 * 底部：操作栏（上集/下集/选集/刷新/EXO/硬解）+ 进度条 + 当前时间/总时长。
 */
@Composable
fun PlayerScreen(
    title: String,
    url: String,
    onBack: () -> Unit,
    headers: Map<String, String> = emptyMap(),
    episodes: List<VodEpisode> = emptyList(),
    episodeIndex: Int = -1,
    resolvePlay: (suspend (VodEpisode) -> PlaybackSource)? = null,
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentUrl by remember(url) { mutableStateOf(url) }
    var currentHeaders by remember(url) { mutableStateOf(headers) }
    var currentIndex by remember(url) { mutableIntStateOf(episodeIndex) }
    var hardware by remember { mutableStateOf(true) }
    var restorePosition by remember { mutableLongStateOf(-1L) }

    var statusText by remember { mutableStateOf("准备播放…") }
    var osdVisible by remember { mutableStateOf(true) }
    // 每次按键都 +1：只有 key 变了，自动收起计时器才会重新开始
    var osdTick by remember { mutableIntStateOf(0) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var paused by remember { mutableStateOf(false) }
    var switching by remember { mutableStateOf(false) }
    var showEpisodes by remember { mutableStateOf(false) }

    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }

    // 硬解/软解切换时重建播放器；重建前把位置存下来
    val player = remember(hardware) {
        buildPlayer(context, currentHeaders, hardware)
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                statusText = when (playbackState) {
                    Player.STATE_BUFFERING -> "缓冲中…"
                    Player.STATE_READY -> "播放中"
                    Player.STATE_ENDED -> "播放结束"
                    else -> "准备播放…"
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                paused = !isPlaying
            }

            override fun onPlayerError(error: PlaybackException) {
                errorText = error.errorCodeName + " · " + (error.message ?: "")
            }
        }
        player.addListener(listener)
        onDispose {
            restorePosition = runCatching { player.currentPosition }.getOrDefault(-1L)
            player.removeListener(listener)
            player.release()
        }
    }

    // 地址变化（首播 / 切集 / 刷新）就重新装载
    LaunchedEffect(currentUrl, player) {
        runCatching {
            player.setMediaItem(MediaItem.fromUri(currentUrl))
            if (restorePosition > 0) {
                player.seekTo(restorePosition)
                restorePosition = -1L
            }
            player.prepare()
            player.playWhenReady = true
        }.onFailure { e -> errorText = e.message ?: e.toString() }
    }

    // 电视上的 OSD 不该常驻：任意按键唤出，4 秒后自动收起（暂停时不收）
    LaunchedEffect(osdTick, paused) {
        if (osdVisible && !paused) {
            delay(4000)
            osdVisible = false
        }
    }

    // 进度：OSD 展示期间每 500ms 刷新一次时间
    LaunchedEffect(player, osdVisible) {
        while (true) {
            positionMs = runCatching { player.currentPosition }.getOrDefault(0L)
            durationMs = runCatching { player.duration }.getOrDefault(0L).coerceAtLeast(0L)
            delay(if (osdVisible) 500 else 1000)
        }
    }

    val rootRequester = remember { FocusRequester() }
    val firstActionRequester = remember { FocusRequester() }
    val rootInteraction = remember { MutableInteractionSource() }
    val rootFocused by rootInteraction.collectIsFocusedAsState()
    LaunchedEffect(Unit) { requestFocusWhenReady(rootRequester) }

    /** 切到某一集：解析地址后重新装载。 */
    fun goEpisode(index: Int) {
        if (index < 0 || index >= episodes.size) return
        val target = episodes[index]
        currentIndex = index
        switching = true
        errorText = null
        osdVisible = true
        scope.launch {
            val result = runCatching {
                if (resolvePlay != null) {
                    resolvePlay(target)
                } else {
                    val parsed = splitUrlHeaders(target.url)
                    PlaybackSource(parsed.url, parsed.headers)
                }
            }
            switching = false
            result.onSuccess { source ->
                currentUrl = source.url
                currentHeaders = source.headers
            }.onFailure { e ->
                errorText = "解析失败：" + (e.message ?: e.toString())
            }
        }
    }

    fun refresh() {
        errorText = null
        osdVisible = true
        restorePosition = runCatching { player.currentPosition }.getOrDefault(-1L)
        // currentUrl 没变也要重新装载，这里靠一个哨兵触发
        currentUrl = currentUrl
        scope.launch {
            val result = runCatching {
                val target = episodes.getOrNull(currentIndex)
                if (target != null && resolvePlay != null) {
                    resolvePlay(target)
                } else {
                    PlaybackSource(currentUrl, currentHeaders)
                }
            }
            result.onSuccess { source ->
                currentUrl = source.url
                currentHeaders = source.headers
                runCatching {
                    player.setMediaItem(MediaItem.fromUri(source.url))
                    if (restorePosition > 0) player.seekTo(restorePosition)
                    restorePosition = -1L
                    player.prepare()
                    player.playWhenReady = true
                }
            }.onFailure { e -> errorText = "刷新失败：" + (e.message ?: e.toString()) }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootRequester)
            .focusable(interactionSource = rootInteraction)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) {
                    false
                } else {
                    osdVisible = true
                    osdTick += 1
                    // 焦点在底部操作栏上时，方向键归它们自己用（这里只负责把 OSD 亮起来）
                    if (!rootFocused) {
                        return@onPreviewKeyEvent false
                    }
                    when (event.key) {
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                            if (player.isPlaying) player.pause() else player.play()
                            true
                        }
                        Key.DirectionLeft -> {
                            player.seekTo((player.currentPosition - 10_000).coerceAtLeast(0))
                            true
                        }
                        Key.DirectionRight -> {
                            player.seekTo(player.currentPosition + 10_000)
                            true
                        }
                        Key.DirectionUp -> {
                            scope.launch { requestFocusWhenReady(firstActionRequester) }
                            true
                        }
                        else -> false
                    }
                }
            },
    ) {
        PlayerSurface(player = player, modifier = Modifier.fillMaxSize())

        // 顶部：标题 + 状态
        if (osdVisible || errorText != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 40.dp, top = 28.dp),
            ) {
                Text(text = title, fontSize = 22.sp, color = Color.White)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = (errorText ?: statusText) + if (paused) " · 已暂停" else "",
                    fontSize = 15.sp,
                    color = if (errorText != null) TvBoxColors.Error else TvBoxColors.TextSecondary,
                )
                if (errorText == null && !looksLikeMedia(currentUrl)) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "提示：该地址不是直链媒体，可能需要解析器（阶段 5 接入 parses）",
                        fontSize = 12.sp,
                        color = TvBoxColors.Accent,
                    )
                }
            }
        }

        if (osdVisible) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 40.dp, vertical = 24.dp),
            ) {
                // 操作栏：禁用项也保留焦点，否则遥控器会卡在播放器上不动
                val actions = listOf(
                    PlayerAction(
                        text = "上集",
                        enabled = episodes.isNotEmpty() && currentIndex > 0 && !switching,
                        onClick = { goEpisode(currentIndex - 1) },
                    ),
                    PlayerAction(
                        text = "下集",
                        enabled = episodes.isNotEmpty() && currentIndex in 0 until episodes.size - 1 && !switching,
                        onClick = { goEpisode(currentIndex + 1) },
                    ),
                    PlayerAction(
                        text = "选集",
                        enabled = episodes.isNotEmpty(),
                        onClick = { showEpisodes = true },
                    ),
                    PlayerAction(
                        text = if (switching) "刷新中…" else "刷新",
                        enabled = !switching,
                        onClick = { refresh() },
                    ),
                    PlayerAction(
                        text = "EXO",
                        enabled = true,
                        onClick = {
                            Toast.makeText(context, "播放内核：ExoPlayer（当前唯一内核）", Toast.LENGTH_SHORT).show()
                        },
                    ),
                    PlayerAction(
                        text = if (hardware) "硬解" else "软解",
                        enabled = true,
                        onClick = {
                            restorePosition = runCatching { player.currentPosition }.getOrDefault(-1L)
                            hardware = !hardware
                        },
                    ),
                )
                val firstEnabled = actions.indexOfFirst { it.enabled }.coerceAtLeast(0)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    actions.forEachIndexed { index, action ->
                        PlayerActionChip(
                            text = action.text,
                            enabled = action.enabled,
                            onClick = action.onClick,
                            onMoveDown = { scope.launch { requestFocusWhenReady(rootRequester) } },
                            requester = if (index == firstEnabled) firstActionRequester else null,
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                // 进度条 + 左右时间
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(text = formatTime(positionMs), fontSize = 14.sp, color = Color.White)
                    ProgressBar(
                        fraction = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f,
                        modifier = Modifier.weight(1f),
                    )
                    Text(text = formatTime(durationMs), fontSize = 14.sp, color = Color.White)
                }
            }
        }

        if (showEpisodes) {
            EpisodeOverlay(
                title = title,
                episodes = episodes,
                currentIndex = currentIndex,
                onPick = { index ->
                    showEpisodes = false
                    goEpisode(index)
                },
                onDismiss = { showEpisodes = false },
            )
        }
    }
}

/** 操作栏里的一项。 */
private data class PlayerAction(
    val text: String,
    val enabled: Boolean,
    val onClick: () -> Unit,
)

/** 播放页底部的操作按钮：可聚焦、OK 触发、下键交回播放器。 */
@Composable
private fun PlayerActionChip(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
    onMoveDown: () -> Unit,
    requester: FocusRequester? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(6.dp)

    Box(
        modifier = Modifier
            .let { if (requester != null) it.focusRequester(requester) else it }
            .focusable(interactionSource = interactionSource)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) {
                    false
                } else {
                    when (event.key) {
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                            if (enabled) onClick()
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
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .background(
                when {
                    !enabled -> Color(0x33FFFFFF)
                    focused -> TvBoxColors.Accent
                    else -> Color(0x66FFFFFF)
                },
                shape,
            )
            .then(
                if (focused) Modifier
                else Modifier.border(1.dp, Color(0x55FFFFFF), shape),
            )
            .padding(horizontal = 16.dp, vertical = 9.dp),
    ) {
        Text(
            text = text,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = when {
                !enabled -> Color(0x66FFFFFF)
                focused -> Color(0xFF10232E)
                else -> Color.White
            },
            maxLines = 1,
        )
    }
}

@Composable
private fun ProgressBar(fraction: Float, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(4.dp)
            .background(Color(0x55FFFFFF), RoundedCornerShape(2.dp)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .background(TvBoxColors.Accent, RoundedCornerShape(2.dp)),
        )
    }
}

/** 选集弹窗：和站点选择弹窗同一套外观。 */
@Composable
private fun EpisodeOverlay(
    title: String,
    episodes: List<VodEpisode>,
    currentIndex: Int,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler { onDismiss() }

    val requesters = remember { mutableMapOf<Int, FocusRequester>() }
    val currentRequester = remember { FocusRequester() }
    val innerSource = remember { MutableInteractionSource() }
    val scrimSource = remember { MutableInteractionSource() }

    LaunchedEffect(currentIndex) { requestFocusWhenReady(currentRequester) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xE6000000))
            .clickable(interactionSource = scrimSource, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .width(380.dp)
                .fillMaxHeight(0.8f)
                .background(TvBoxColors.Surface, RoundedCornerShape(14.dp))
                .clickable(interactionSource = innerSource, indication = null) {}
                .padding(vertical = 10.dp, horizontal = 8.dp),
        ) {
            Text(
                text = title,
                fontSize = 14.sp,
                color = TvBoxColors.TextMuted,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                contentPadding = PaddingValues(bottom = 6.dp),
            ) {
                itemsIndexed(items = episodes, key = { index, _ -> "ep-" + index }) { index, episode ->
                    val selected = index == currentIndex
                    val interactionSource = remember { MutableInteractionSource() }
                    val focused by interactionSource.collectIsFocusedAsState()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(
                                if (selected) currentRequester
                                else requesters.getOrPut(index) { FocusRequester() },
                            )
                            .focusable(interactionSource = interactionSource)
                            .onPreviewKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown &&
                                    (event.key == Key.DirectionCenter || event.key == Key.Enter ||
                                        event.key == Key.NumPadEnter)
                                ) {
                                    onPick(index)
                                    true
                                } else {
                                    false
                                }
                            }
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                onClick = { onPick(index) },
                            )
                            .background(
                                when {
                                    focused -> Color(0xFF383B45)
                                    selected -> TvBoxColors.SurfaceSelected
                                    else -> Color.Transparent
                                },
                                RoundedCornerShape(6.dp),
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = episode.name,
                            fontSize = 15.sp,
                            fontWeight = if (selected || focused) FontWeight.SemiBold else FontWeight.Normal,
                            color = when {
                                focused -> TvBoxColors.TextPrimary
                                selected -> TvBoxColors.Accent
                                else -> TvBoxColors.TextSecondary
                            },
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

private fun looksLikeMedia(url: String): Boolean =
    listOf(".m3u8", ".mp4", ".flv", ".ts", ".mkv", ".mpd", ".webm")
        .any { url.contains(it, ignoreCase = true) }

/** 把毫秒格式化成 分:秒 / 时:分:秒。 */
private fun formatTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val hours = total / 3600
    val minutes = (total % 3600) / 60
    val seconds = total % 60
    return if (hours > 0) {
        String.format("%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%02d:%02d", minutes, seconds)
    }
}

/**
 * 造播放器。
 * hardware=true 走系统硬解；false 时用软件解码器（c2.android.* / OMX.google.*）。
 */
private fun buildPlayer(
    context: android.content.Context,
    headers: Map<String, String>,
    hardware: Boolean,
): ExoPlayer {
    val httpFactory = DefaultHttpDataSource.Factory()
        .setUserAgent(headers["User-Agent"] ?: "okhttp/3.15")
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(15000)
        .setReadTimeoutMs(20000)
    if (headers.isNotEmpty()) httpFactory.setDefaultRequestProperties(headers)

    val renderersFactory = DefaultRenderersFactory(context).setEnableDecoderFallback(true)
    if (!hardware) {
        renderersFactory.setMediaCodecSelector(MediaCodecSelector.PREFER_SOFTWARE)
    }

    return ExoPlayer.Builder(context, renderersFactory)
        .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(context, httpFactory)))
        .build()
}
