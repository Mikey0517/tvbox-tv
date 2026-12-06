package com.example.tvbox.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.compose.PlayerSurface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.example.tvbox.data.VodDetail
import com.example.tvbox.data.VodEpisode
import com.example.tvbox.data.VodFlag
import com.example.tvbox.net.splitUrlHeaders
import com.example.tvbox.ui.theme.TvBoxColors
import com.example.tvbox.ui.theme.TvBoxDimens
import kotlinx.coroutines.launch

/** 其它 spider 里的同名资源（详情页底部切换用）。 */
data class SiteHit(
    val siteKey: String,
    val siteName: String,
    val vodId: String,
    val vodName: String,
)

/**
 * 详情页。
 *
 * 版式（自上而下）：
 *   1. 左：16:9 内嵌预览播放器（静音循环，OK 进全屏）
 *      右：片名 · 年份，下面简介（高度不超过预览框，超出显示「更多」，点开弹窗）
 *   2. 线路小 tag，默认第一条
 *   3. 类型 tag（剧集=集数，电影=语言/版本）—— 只有这一块可以滚动
 *   4. 底部悬浮条：其它站点同名资源
 */
@Composable
fun DetailScreen(
    title: String,
    status: LoadStatus,
    detail: VodDetail?,
    siteHits: List<SiteHit>,
    isFavorite: Boolean = false,
    onToggleFavorite: () -> Unit = {},
    resolvePlay: suspend (VodFlag, VodEpisode) -> String,
    /**
     * 四个参数：线路、集、缩略播放已经到了的位置（0 = 从头播）、
     * 以及预览已经解析好的播放地址（非空就直接用，省掉进全屏前的一次解析，切换更快）
     */
    onPlay: (VodFlag, VodEpisode, Long, String?, androidx.media3.exoplayer.ExoPlayer?) -> Unit,
    /** 这一集上次看到哪儿（毫秒）：预览直接从这儿开始 */
    resumeMsOf: (Int) -> Long = { 0L },
    onSwitchSite: (SiteHit) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    val scope = rememberCoroutineScope()
    val flags = detail?.flags.orEmpty()

    var lineIndex by remember(detail?.id) { mutableIntStateOf(0) }
    var episodeIndex by remember(detail?.id) { mutableIntStateOf(0) }
    var previewUrl by remember(detail?.id) { mutableStateOf<String?>(null) }
    var previewError by remember(detail?.id) { mutableStateOf<String?>(null) }
    var showSynopsis by remember { mutableStateOf(false) }
    // 预览播放器交接给全屏之后，本页销毁时不能再 release 它
    var handedOverPlayer by remember { mutableStateOf<androidx.media3.exoplayer.ExoPlayer?>(null) }

    val line = flags.getOrNull(lineIndex)
    val episodes = line?.episodes.orEmpty()
    val episode = episodes.getOrNull(episodeIndex)

    val previewRequester = remember { FocusRequester() }
    val lineRequesters = remember { mutableMapOf<Int, FocusRequester>() }
    val episodeRequesters = remember { mutableMapOf<Int, FocusRequester>() }

    fun lineRequester(index: Int): FocusRequester =
        lineRequesters.getOrPut(index) { FocusRequester() }

    fun episodeRequester(index: Int): FocusRequester =
        episodeRequesters.getOrPut(index) { FocusRequester() }

    // 解析当前选中剧集的播放地址（预览用）。换线路/换集会重新解析。
    LaunchedEffect(detail?.id, lineIndex, episodeIndex) {
        previewUrl = null
        previewError = null
        val currentLine = line ?: return@LaunchedEffect
        val currentEpisode = episode ?: return@LaunchedEffect
        runCatching { resolvePlay(currentLine, currentEpisode) }
            .onSuccess { previewUrl = it }
            .onFailure { previewError = it.message ?: it.toString() }
    }

    LaunchedEffect(detail?.id, flags.size) {
        if (flags.isNotEmpty()) requestFocusWhenReady(previewRequester, maxFrames = 40)
    }

    val config = LocalConfiguration.current
    // 16:9 预览框：念心TV 是 0.50 屏高，但那样下面的剧集空间不够用，
    // 折中取 0.42（约 165dp）——比原来的 0.32 大一圈，又能留出两行剧集
    val previewHeight = config.screenHeightDp.dp * 0.42f
    val previewWidth = previewHeight * 16f / 9f

    val synopsis = plainText(detail?.content.orEmpty())
    // 演员表：CMS 给的 vod_actor 是逗号分隔的一串名字
    val actorNames = detail?.actors
        ?.split(',', '，', '/', '、', '|')
        ?.map { it.trim() }
        ?.filter { it.isNotEmpty() }
        ?.take(12)
        .orEmpty()

    // 简介最多占到预览框的高度（标题行约 34dp，有演员表再让出 30dp）
    val reservedTop = 46.dp + if (actorNames.isEmpty()) 0.dp else 30.dp
    val synopsisLines = ((previewHeight - reservedTop).value / 19f).toInt().coerceIn(2, 8)

    TvFocusScrolling {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(TvBoxColors.Background)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = TvBoxDimens.ScreenPadding,
                        end = TvBoxDimens.ScreenPadding,
                        top = 14.dp,
                        bottom = 14.dp,
                    ),
            ) {
                // 1. 预览 + 右侧标题/简介
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    if (detail == null) {
                        SkeletonBlock(width = previewWidth, height = previewHeight, radius = 12.dp)
                    } else {
                        PreviewBox(
                            width = previewWidth,
                            height = previewHeight,
                            url = previewUrl,
                            poster = detail.pic,
                            error = previewError,
                            requester = previewRequester,
                            onOpen = { previewMs, previewExo ->
                                val targetLine = line
                                val targetEpisode = episode
                                if (targetLine != null && targetEpisode != null) {
                                    // 缩略播放的实例 + 已解析地址 + 当前进度一起交给全屏：
                                    // 不再新建解码器、不再重新拉流，切过去就是接着播
                                    handedOverPlayer = previewExo
                                    onPlay(targetLine, targetEpisode, previewMs, previewUrl, previewExo)
                                }
                            },
                            onMoveDown = {
                                if (flags.isNotEmpty()) {
                                    scope.launch { requestFocusWhenReady(lineRequester(lineIndex.coerceAtLeast(0))) }
                                }
                            },
                            // 上次看到哪儿就从哪儿接着播（跨源共用同一份进度）
                            startMs = remember(episodeIndex, lineIndex, detail?.id) { resumeMsOf(episodeIndex) },
                            // 播放器交接给全屏后，本页销毁时不能 release 它
                            shouldRelease = { handedOverPlayer == null },

                        )
                    }

                    Column(modifier = Modifier.height(previewHeight)) {
                        if (detail == null) {
                            // 和真实片名（24sp Bold）等高
                            SkeletonBlock(width = 220.dp, height = 32.dp)
                        } else {
                          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Text(
                                    text = detail.name,
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TvBoxColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (detail.year.isNotBlank()) {
                                    Text(
                                        text = "·",
                                        fontSize = 16.sp,
                                        color = TvBoxColors.TextMuted,
                                        modifier = Modifier.padding(horizontal = 8.dp),
                                    )
                                    Text(
                                        text = detail.year,
                                        fontSize = 16.sp,
                                        color = TvBoxColors.TextMuted,
                                    )
                                }
                            }
                            // 收藏按钮放标题行右侧，把「线路」整行让给 label + chip
                            TvChip(
                                text = if (isFavorite) "已收藏" else "收藏",
                                selected = isFavorite,
                                requester = remember { FocusRequester() },
                                small = true,
                                onClick = onToggleFavorite,
                            )
                          }
                            if (actorNames.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                CastRow(names = actorNames)
                            }
                            Spacer(Modifier.height(8.dp))
                            SynopsisBlock(
                                text = synopsis.ifBlank { "暂无简介" },
                                maxLines = synopsisLines,
                                onClick = { showSynopsis = true },
                            )
                        }
                    }
                }

                if (status is LoadStatus.Error) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = status.message,
                        fontSize = 14.sp,
                        color = TvBoxColors.Error,
                        maxLines = 2,
                    )
                    Spacer(Modifier.height(6.dp))
                    TvChip(
                        text = "重试",
                        selected = false,
                        requester = remember { FocusRequester() },
                        small = true,
                        onClick = onRetry,
                    )
                }

                // 2. 线路：「线路」label 和线路 chip 在同一行，chip 多了自动换行
                if (flags.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    LabeledChipRow(label = "线路") {
                        flags.forEachIndexed { index, flag ->
                            TvChip(
                                text = flag.name,
                                selected = index == lineIndex,
                                requester = lineRequester(index),
                                small = true,
                                onClick = {
                                    lineIndex = index
                                    episodeIndex = 0
                                },
                                onMoveDown = {
                                    scope.launch { requestFocusWhenReady(episodeRequester(0)) }
                                },
                            )
                        }
                    }
                }

                // 3. 选集：label 固定「选集」，第一行 chip 和 label 同一行；只有这块滚动
                if (episodes.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    val isSeries = episodes.size > 1
                    val tagLabels = when {
                        isSeries -> episodes.map { it.name }
                        flags.size > 1 -> flags.map { it.name }
                        else -> listOf(episodes.firstOrNull()?.name ?: "正片")
                    }
                    val selectedTag = if (isSeries || flags.size <= 1) episodeIndex else lineIndex
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        LabeledChipRow(label = "选集") {
                            tagLabels.forEachIndexed { index, label ->
                                TvChip(
                                    text = label,
                                    selected = index == selectedTag,
                                    requester = episodeRequester(index),
                                    small = true,
                                    onClick = {
                                        if (isSeries) {
                                            episodeIndex = index
                                            val targetLine = flags.getOrNull(lineIndex)
                                            val targetEpisode = episodes.getOrNull(index)
                                            if (targetLine != null && targetEpisode != null) {
                                                onPlay(targetLine, targetEpisode, 0L, null, null)
                                            }
                                        } else if (flags.size > 1) {
                                            lineIndex = index
                                            episodeIndex = 0
                                        }
                                    },
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }

                // 4. 底部：只列「确实有这部片」的站点，横向排开，不加框（放在布局里，不压住集数）
                OtherSpidersBar(
                    hits = siteHits,
                    onPick = onSwitchSite,
                )
            }

            if (showSynopsis) {
                SynopsisOverlay(
                    title = detail?.name.orEmpty().ifBlank { title },
                    content = synopsis.ifBlank { "暂无简介" },
                    onDismiss = { showSynopsis = false },
                )
            }
        }
    }
}

/** 简介是 HTML 片段：去标签、解实体、压空白，否则会看到一堆 &nbsp;。 */
private fun plainText(raw: String): String {
    if (raw.isBlank()) return ""
    return raw
        .replace(Regex("<(?s)[^>]*>"), " ")
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&ldquo;", "\u201C")
        .replace("&rdquo;", "\u201D")
        .replace(Regex("\\s+"), " ")
        .trim()
}

/**
 * 详情页「label + chip」行：label 固定宽度放左边，chip 从同一行往右排，多了自动换行，
 * 换行后第二行仍然从 label 右边开始（和 label 竖直居中对齐第一行）。
 */
@Composable
private fun LabeledChipRow(
    label: String,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.FlowRowScope.() -> Unit,
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier.width(46.dp).height(36.dp),
            contentAlignment = Alignment.CenterStart,
        ) { DetailLabel(label) }
        Spacer(Modifier.width(8.dp))
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            maxItemsInEachRow = 10,
            content = content,
        )
    }
}

@Composable
private fun DetailLabel(text: String) {
    Text(
        text = text,
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
        color = TvBoxColors.TextSecondary,
        maxLines = 1,
    )
}

/** 演员表：横向一排名字，不抢标题和简介的位置。 */
@Composable
private fun CastRow(names: List<String>) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        itemsIndexed(items = names, key = { index, name -> "cast-" + index + "-" + name }) { _, name ->
            Text(
                text = name,
                fontSize = 12.sp,
                color = TvBoxColors.TextSecondary,
                maxLines = 1,
                modifier = Modifier
                    .background(TvBoxColors.Surface, RoundedCornerShape(4.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
    }
}

/**
 * 简介块：高度受预览框约束，放不下就在结尾「更多」，点一下弹完整简介。
 */
@Composable
private fun SynopsisBlock(
    text: String,
    maxLines: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var overflow by remember(text) { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .focusable(interactionSource = interactionSource)
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown &&
                    (event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.NumPadEnter)
                ) {
                    onClick()
                    true
                } else {
                    false
                }
            }
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
    ) {
        Text(
            text = text,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            color = if (focused) TvBoxColors.TextPrimary else TvBoxColors.TextSecondary,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { overflow = it.hasVisualOverflow },
        )
        if (overflow) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .background(TvBoxColors.Background)
                    .padding(start = 10.dp),
            ) {
                Text(text = "更多", fontSize = 13.sp, color = TvBoxColors.Accent)
            }
        }
    }
}

/** 内嵌预览：静音循环播放，进全屏后有声音。 */
@Composable
private fun PreviewBox(
    width: Dp,
    height: Dp,
    url: String?,
    poster: String,
    error: String?,
    requester: FocusRequester,
    /** 参数是缩略播放当前的播放位置（毫秒），全屏接着播 */
    onOpen: (Long, androidx.media3.exoplayer.ExoPlayer?) -> Unit,
    onMoveDown: () -> Unit,
    /** 预览左下角的「线路 · 集名」，用来确认切换生效 */
    caption: String = "",
    /** 续播位置：预览也接着上次的进度播 */
    startMs: Long = 0L,
    /** 播放器是否已经交接给全屏（交接后这里销毁不能 release） */
    shouldRelease: () -> Boolean = { true },
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    // 缩略播放的播放器：点 OK 时读它的 currentPosition
    var previewPlayer by remember { mutableStateOf<androidx.media3.exoplayer.ExoPlayer?>(null) }
    val openAtCurrentPosition = {
        val at = runCatching { previewPlayer?.currentPosition ?: 0L }.getOrDefault(0L)
        onOpen(if (at > 3_000L) at else 0L, previewPlayer)
    }

    Box(
        modifier = Modifier
            .size(width = width, height = height)
            .focusRequester(requester)
            .focusable(interactionSource = interactionSource)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) {
                    false
                } else {
                    when (event.key) {
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                            openAtCurrentPosition()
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
            .clickable(interactionSource = interactionSource, indication = null) { openAtCurrentPosition() }
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black)
            .then(
                if (focused) Modifier.border(2.dp, TvBoxColors.Accent, RoundedCornerShape(12.dp)) else Modifier,
            ),
    ) {
        val parsed = remember(url) { url?.let { splitUrlHeaders(it) } }

        when {
            parsed != null -> InlinePlayer(
                url = parsed.url,
                headers = parsed.headers,
                modifier = Modifier.fillMaxSize(),
                onPlayerReady = { previewPlayer = it },
                startMs = startMs,
                // 交给全屏之后这里不要再 release，否则全屏刚拿到就被释放
                shouldRelease = shouldRelease,
            )
            poster.isNotBlank() -> AsyncImage(
                model = poster,
                contentDescription = null,
                // 原始比例：留边也不裁切
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // 左下角：当前线路 · 集名（切完能确认真的换了源）
        if (caption.isNotBlank() && error == null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x99000000))))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    text = caption,
                    fontSize = 12.sp,
                    color = Color(0xCCFFFFFF),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // 正常播放时什么都不画；只有失败才提示一句，避免遮住画面
        if (error != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xC0000000))))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Text(
                    text = "预览失败：" + error.take(48),
                    fontSize = 12.sp,
                    color = TvBoxColors.Error,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun InlinePlayer(
    url: String,
    headers: Map<String, String>,
    modifier: Modifier = Modifier,
    /** 把内部播放器交给外面：点 OK 进全屏时要读 currentPosition 接着播 */
    onPlayerReady: (androidx.media3.exoplayer.ExoPlayer) -> Unit = {},
    /** 起播位置：续播用 */
    startMs: Long = 0L,
    /** 播放器是不是已经交给全屏了（交给之后这里销毁就不能 release） */
    shouldRelease: () -> Boolean = { true },
) {
    val context = LocalContext.current
    // headers 变了（换线路/换源）要重建，否则新地址还带着旧站点的 UA/Referer
    val player = remember(headers) {
        // 和播放页一致：把站点要求的 UA / Referer 透传给数据源，否则 m3u8 常被判 403
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(headers["User-Agent"] ?: "okhttp/3.15")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15000)
            .setReadTimeoutMs(20000)
        if (headers.isNotEmpty()) httpFactory.setDefaultRequestProperties(headers)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(DefaultDataSource.Factory(context, httpFactory)),
            )
            .build()
            .apply {
                volume = 0f // 预览静音：换线路/换集时不会一直有声音
                repeatMode = Player.REPEAT_MODE_ONE
                playWhenReady = true
            }
    }

    LaunchedEffect(player) { onPlayerReady(player) }

    var buffering by remember { mutableStateOf(true) }
    // 缩略播放按视频原始比例摆放（不裁切、不拉伸）
    var videoAspect by remember { androidx.compose.runtime.mutableFloatStateOf(16f / 9f) }
    val speedKb = rememberNetworkSpeedKb(active = buffering)

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                buffering = playbackState == Player.STATE_BUFFERING || playbackState == Player.STATE_IDLE
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                buffering = false
            }

            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoAspect = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            if (shouldRelease()) player.release()
        }
    }

    LaunchedEffect(url, startMs) {
        buffering = true
        runCatching {
            player.setMediaItem(MediaItem.fromUri(url))
            if (startMs > 5_000L) player.seekTo(startMs)
            player.prepare()
        }
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        PlayerSurface(player = player, modifier = Modifier.aspectRatio(videoAspect))
        // 缓冲中在画面中央显示网速；有画面了就只剩画面，不糊东西上去
        if (buffering) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(text = "缓冲中", fontSize = 12.sp, color = Color(0xCCFFFFFF))
                Spacer(Modifier.height(2.dp))
                Text(text = formatSpeed(speedKb), fontSize = 12.sp, color = Color(0x99FFFFFF))
            }
        }
    }
}

/**
 * 底部悬浮条：只列「搜到了这部片」的站点，横向排开，不套外框。
 * 一个都没有就整条不出现（没这部片的站点列出来没有意义）。
 */
@Composable
private fun OtherSpidersBar(
    hits: List<SiteHit>,
    onPick: (SiteHit) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (hits.isEmpty()) return

    val requesters = remember { mutableMapOf<String, FocusRequester>() }

    // 整条给一层比页面背景亮一档的底色，和内容区分开（不是给单个 chip 套框）
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .background(TvBoxColors.BackgroundElevated, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        // 「站点」label 和下面的站点 chip 第一行对齐
        Box(
            modifier = Modifier.width(46.dp).height(36.dp),
            contentAlignment = Alignment.CenterStart,
        ) { DetailLabel("站点") }
        Spacer(Modifier.width(8.dp))
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            maxItemsInEachRow = 10,
        ) {
            hits.forEach { hit ->
                SiteSwitchChip(
                    text = hit.siteName,
                    requester = requesters.getOrPut(hit.siteKey) { FocusRequester() },
                    onClick = { onPick(hit) },
                )
            }
        }
    }
}

/** 切站点用的高亮 chip：平时是半透明强调色，聚焦时整块填充强调色。 */
@Composable
private fun SiteSwitchChip(
    text: String,
    requester: FocusRequester,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(6.dp)

    Box(
        modifier = Modifier
            .focusRequester(requester)
            .focusable(interactionSource = interactionSource)
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown &&
                    (event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.NumPadEnter)
                ) {
                    onClick()
                    true
                } else {
                    false
                }
            }
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .background(
                if (focused) TvBoxColors.Accent else TvBoxColors.Accent.copy(alpha = 0.16f),
                shape,
            )
            .then(
                if (focused) Modifier
                else Modifier.border(1.dp, TvBoxColors.Accent.copy(alpha = 0.5f), shape),
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(
            text = text,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (focused) Color(0xFF10232E) else TvBoxColors.Accent,
            maxLines = 1,
        )
    }
}

/** 占位骨架块（呼吸动画），加载时不给用户看空路径/空盒子。 */
@Composable
private fun SkeletonBlock(
    width: Dp,
    height: Dp,
    radius: Dp = 8.dp,
) {
    val transition = rememberInfiniteTransition(label = "detail-skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.55f,
        animationSpec = infiniteRepeatable(animation = tween(900), repeatMode = RepeatMode.Reverse),
        label = "detail-skeleton-alpha",
    )
    Box(
        modifier = Modifier
            .size(width = width, height = height)
            .background(TvBoxColors.Border.copy(alpha = alpha), RoundedCornerShape(radius)),
    )
}
