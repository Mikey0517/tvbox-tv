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
 * 详情页（阶段 3 重构版）。
 *
 * 版式自上而下：
 *   1. 片名（未加载完显示骨架占位，绝不显示 vodId 这类路径）
 *   2. 内嵌预览播放器（宽高各占屏幕 2/5，静音循环，选中后 OK 进全屏）
 *   3. 线路 tag（默认第一条）
 *   4. 类型 tag：剧集→每一集；电影→线路/语言（国语、粤语…）
 *   5. 底部悬浮：其它 spider 的同名资源，点一下就地切换
 */
@Composable
fun DetailScreen(
    title: String,
    status: LoadStatus,
    detail: VodDetail?,
    siteHits: List<SiteHit>,
    resolvePlay: suspend (VodFlag, VodEpisode) -> String,
    onPlay: (VodFlag, VodEpisode) -> Unit,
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

    val line = flags.getOrNull(lineIndex)
    val episodes = line?.episodes.orEmpty()
    val episode = episodes.getOrNull(episodeIndex)

    val previewRequester = remember { FocusRequester() }
    val lineRequesters = remember { mutableMapOf<Int, FocusRequester>() }
    val episodeRequesters = remember { mutableMapOf<Int, FocusRequester>() }
    val hitRequesters = remember { mutableMapOf<String, FocusRequester>() }

    fun lineRequester(index: Int): FocusRequester =
        lineRequesters.getOrPut(index) { FocusRequester() }

    fun episodeRequester(index: Int): FocusRequester =
        episodeRequesters.getOrPut(index) { FocusRequester() }

    fun hitRequester(key: String): FocusRequester =
        hitRequesters.getOrPut(key) { FocusRequester() }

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
    val previewWidth = config.screenWidthDp.dp * 0.4f
    val previewHeight = config.screenHeightDp.dp * 0.4f

    val metaText = listOf(detail?.year.orEmpty(), detail?.area.orEmpty(), detail?.typeName.orEmpty())
        .filter { it.isNotBlank() }
        .joinToString(" · ")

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
                    .verticalScroll(rememberScrollState())
                    .padding(
                        start = TvBoxDimens.ScreenPadding,
                        end = TvBoxDimens.ScreenPadding,
                        top = 14.dp,
                        bottom = 96.dp,
                    ),
            ) {
                // 1. 片名：加载中只有占位块，加载完才出字
                if (detail == null) {
                    SkeletonBlock(width = 240.dp, height = 30.dp)
                } else {
                    Text(
                        text = detail.name,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = TvBoxColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (metaText.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(text = metaText, fontSize = 14.sp, color = TvBoxColors.TextMuted, maxLines = 1)
                }

                Spacer(Modifier.height(12.dp))

                // 2. 预览播放器：2/5 宽 × 2/5 高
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
                        onOpen = {
                            val targetLine = line
                            val targetEpisode = episode
                            if (targetLine != null && targetEpisode != null) onPlay(targetLine, targetEpisode)
                        },
                        onMoveDown = {
                            if (flags.isNotEmpty()) {
                                scope.launch { requestFocusWhenReady(lineRequester(lineIndex.coerceAtLeast(0))) }
                            }
                        },
                    )
                }

                if (status is LoadStatus.Error) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = status.message,
                        fontSize = 14.sp,
                        color = TvBoxColors.Error,
                        maxLines = 3,
                    )
                    Spacer(Modifier.height(8.dp))
                    TvChip(text = "重试", selected = false, requester = remember { FocusRequester() }, small = true, onClick = onRetry)
                }

                // 3. 线路
                if (flags.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    DetailLabel("线路")
                    Spacer(Modifier.height(8.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 2.dp),
                    ) {
                        itemsIndexed(items = flags, key = { index, flag -> "line-" + index + "-" + flag.name }) { index, flag ->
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

                // 4. 类型：剧集挂集数 tag，电影挂线路/语言 tag
                if (episodes.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    val typeName = detail?.typeName?.takeIf { it.isNotBlank() }.orEmpty()
                    val label = when {
                        episodes.size > 1 -> if (typeName.isBlank()) "剧集" else typeName
                        typeName.isBlank() -> "版本"
                        else -> typeName
                    }
                    val isSeries = episodes.size > 1
                    DetailLabel(
                        if (isSeries) label + " · 共 " + episodes.size + " 集" else label,
                    )
                    Spacer(Modifier.height(8.dp))
                    // 剧集：一集一个 tag（点了直接播这一集）；电影：把线路当语言/版本 tag
                    val tagLabels = when {
                        isSeries -> episodes.map { it.name }
                        flags.size > 1 -> flags.map { it.name }
                        else -> listOf(episodes.firstOrNull()?.name ?: "正片")
                    }
                    val selectedTag = if (isSeries || flags.size <= 1) episodeIndex else lineIndex
                    TypeTags(
                        labels = tagLabels,
                        selectedIndex = selectedTag,
                        requesterFor = { index -> episodeRequester(index) },
                        onPick = { index ->
                            if (isSeries) {
                                episodeIndex = index
                                val targetLine = flags.getOrNull(lineIndex)
                                val targetEpisode = episodes.getOrNull(index)
                                if (targetLine != null && targetEpisode != null) onPlay(targetLine, targetEpisode)
                            } else if (flags.size > 1) {
                                lineIndex = index
                                episodeIndex = 0
                            }
                        },
                    )
                }

                // 简介放最后，两行封顶
                val content = detail?.content?.replace(Regex("<[^>]+>"), " ")?.trim().orEmpty()
                if (content.isNotBlank()) {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = content,
                        fontSize = 13.sp,
                        color = TvBoxColors.TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // 5. 底部悬浮：其它 spider 的同名资源
            OtherSpidersBar(
                hits = siteHits,
                requesterFor = { key -> hitRequester(key) },
                onPick = onSwitchSite,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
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

/** 类型 tag 区：一行行排开的小 tag，点了按上层给的语义处理。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TypeTags(
    labels: List<String>,
    selectedIndex: Int,
    requesterFor: (Int) -> FocusRequester,
    onPick: (Int) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        maxItemsInEachRow = 8,
    ) {
        labels.forEachIndexed { index, label ->
            TvChip(
                text = label,
                selected = index == selectedIndex,
                requester = requesterFor(index),
                small = true,
                onClick = { onPick(index) },
            )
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
    onOpen: () -> Unit,
    onMoveDown: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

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
                            onOpen()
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
            .clickable(interactionSource = interactionSource, indication = null, onClick = onOpen)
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
            )
            poster.isNotBlank() -> AsyncImage(
                model = poster,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xC0000000))))
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            Text(
                text = when {
                    error != null -> "预览失败：" + error.take(48)
                    url == null -> "解析中…"
                    else -> "OK 全屏播放"
                },
                fontSize = 12.sp,
                color = if (error != null) TvBoxColors.Error else TvBoxColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun InlinePlayer(
    url: String,
    headers: Map<String, String>,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val player = remember {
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

    DisposableEffect(Unit) {
        onDispose { player.release() }
    }

    LaunchedEffect(url) {
        runCatching {
            player.setMediaItem(MediaItem.fromUri(url))
            player.prepare()
        }
    }

    PlayerSurface(player = player, modifier = modifier)
}

/** 底部悬浮条：其它 spider 里有这部片就能一键切过去。 */
@Composable
private fun OtherSpidersBar(
    hits: List<SiteHit>,
    requesterFor: (String) -> FocusRequester,
    onPick: (SiteHit) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 只在真的找到其它站点时才浮出来：查找中不要盖住剧情/集数
    if (hits.isEmpty()) return

    Box(modifier = modifier.fillMaxWidth().padding(horizontal = TvBoxDimens.ScreenPadding, vertical = 10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(TvBoxColors.BackgroundElevated.copy(alpha = 0.96f), RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(text = "其它站点", fontSize = 13.sp, color = TvBoxColors.TextMuted)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(items = hits, key = { _, hit -> hit.siteKey }) { _, hit ->
                    TvChip(
                        text = hit.siteName,
                        selected = false,
                        requester = requesterFor(hit.siteKey),
                        small = true,
                        onClick = { onPick(hit) },
                    )
                }
            }
        }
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
            .background(TvBoxColors.Surface.copy(alpha = alpha), RoundedCornerShape(radius)),
    )
}
