package com.example.tvbox.ui

import android.content.pm.PackageManager
import android.content.res.Configuration
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.compose.PlayerSurface
import androidx.tv.material3.Text
import com.example.tvbox.data.PlayMarkStore
import com.example.tvbox.data.PlayMarks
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

/** 操作栏里的一项。 */
private data class PlayerAction(
    val text: String,
    val enabled: Boolean,
    // onClick 必须放最后：调用处大量用尾随 lambda
    val marked: Boolean = false,
    val onClick: () -> Unit,
)

/** 轨道弹窗里的一项。 */
private data class TrackOption(
    val label: String,
    val selected: Boolean,
    val tracks: Tracks.Group? = null,
    val trackIndex: Int = 0,
    val disable: Boolean = false,
)

private val SPEED_STEPS = listOf(1.0f, 1.25f, 1.5f, 2.0f, 0.75f)

/**
 * 播放页：Media3 + PlayerSurface。
 *
 * 遥控器：OK 暂停/继续，← → 快退/快进 10 秒，↑ 进底部操作栏。
 * 底部：操作栏（上集/下集/选集/刷新/倍速/原始/字幕/音轨/视轨/片头/片尾/循环/EXO/硬解）
 *       + 进度条（蓝点可拖拽）+ 左当前时间 / 右总时长。
 * 画面：缓冲中在中央显示网速，播放中在右下角显示网速；左上角只有标题。
 */
@Composable
fun PlayerScreen(
    title: String,
    url: String,
    onBack: () -> Unit,
    headers: Map<String, String> = emptyMap(),
    episodes: List<VodEpisode> = emptyList(),
    episodeIndex: Int = -1,
    markKey: String = "",
    defaultHardware: Boolean = true,
    defaultScaleOriginal: Boolean = true,
    defaultTunnel: Boolean = false,
    defaultSpeed: Float = 1f,
    skipIntroSec: Int = 0,
    skipOutroSec: Int = 0,
    /** 切集时左上角标题要跟着变：片名 · 线路，后面自动补当前集名。 */
    baseTitle: String = "",
    resolvePlay: (suspend (VodEpisode) -> PlaybackSource)? = null,
    /** 从详情页缩略播放进来时带上播放进度：全屏接着播，不是从头开始。 */
    startPositionMs: Long = 0L,
    /** 播放位置上报：上层按「片名 + 第几集」存起来，下次接着播 */
    onSavePosition: (Long) -> Unit = {},
    /**
     * 详情页缩略播放已经解码好的播放器实例。
     * 传进来就复用它：切全屏不再重新建解码器、重新拉流，画面是接着走的（不会黑屏"缓冲中"）。
     */
    sharedPlayer: androidx.media3.exoplayer.ExoPlayer? = null,
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentUrl by remember(url) { mutableStateOf(url) }
    var currentHeaders by remember(url) { mutableStateOf(headers) }
    // 播放器建一次就复用，必须用一个不随重组变身的容器把最新请求头传给它
    val headersRef = remember { java.util.concurrent.atomic.AtomicReference(headers) }
    LaunchedEffect(currentHeaders) { headersRef.set(currentHeaders) }
    var currentIndex by remember(url) { mutableIntStateOf(episodeIndex) }
    var hardware by remember { mutableStateOf(defaultHardware) }
    var restorePosition by remember { mutableLongStateOf(-1L) }
    // 首帧起播位置：缩略播放的进度；用掉一次就清空
    var startMs by remember(url) { mutableLongStateOf(startPositionMs) }

    // 进全屏先干净画面：菜单要按遥控器的菜单键才出来
    var osdVisible by remember { mutableStateOf(false) }
    var osdTick by remember { mutableIntStateOf(0) }
    val isTv = remember(context) { isTelevision(context) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var paused by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(true) }
    var switching by remember { mutableStateOf(false) }
    var showEpisodes by remember { mutableStateOf(false) }

    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var videoAspect by remember { mutableFloatStateOf(16f / 9f) }
    // 默认按视频原始比例显示（不裁切）
    var originalSize by remember { mutableStateOf(defaultScaleOriginal) }
    var speed by remember { mutableFloatStateOf(defaultSpeed) }
    var repeatOne by remember { mutableStateOf(false) }
    var scrubMs by remember { mutableStateOf<Long?>(null) }
    // scrubMs 是按键 seek 造成的（拖拽时为 false），用来决定要不要自动清掉
    var keySeek by remember { mutableStateOf(false) }

    // 片头/片尾标记：一部片所有集数共用；-1 表示还没记
    val markStore = remember { PlayMarkStore(context) }
    var introMs by remember(markKey) { mutableLongStateOf(-1L) }
    var outroMs by remember(markKey) { mutableLongStateOf(-1L) }
    var outroSkippedFor by remember { mutableIntStateOf(-1) }
    var outroSkipTarget by remember { mutableIntStateOf(-1) }

    var trackDialog by remember { mutableStateOf<Int?>(null) } // C.TRACK_TYPE_*，null = 关闭

    // 硬解/软解切换时重建播放器；重建前把位置存下来
    // 请求头每次现取：切线路/切集、刷新之后地址可能换源，头也得跟着换
    // 有交接过来的实例就不新建播放器（省一次解码器初始化，也少一个实例要释放）
    val ownedPlayer = remember(hardware, sharedPlayer) {
        if (sharedPlayer == null) buildPlayer(context, hardware, defaultTunnel) { headersRef.get() } else null
    }
    val player = sharedPlayer ?: ownedPlayer!!
    // 预览是静音的，进全屏要出声
    LaunchedEffect(player) {
        if (sharedPlayer != null) {
            runCatching { player.volume = 1f }
            runCatching { player.playWhenReady = true }
        }
    }

    val speedKb = rememberNetworkSpeedKb(active = true)
    val clock = rememberClockText()

    // 全屏左上角只显示片名：线路、集数这些不用堆在画面上
    val displayTitle = if (baseTitle.isNotBlank()) baseTitle else title

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                buffering = playbackState == Player.STATE_BUFFERING || playbackState == Player.STATE_IDLE
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                paused = !isPlaying
            }

            override fun onPlayerError(error: PlaybackException) {
                errorText = error.errorCodeName + " · " + (error.message ?: "")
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
            restorePosition = runCatching { player.currentPosition }.getOrDefault(-1L)
            player.removeListener(listener)
            // 共享来的实例也要在这里释放：详情页返回后会重建自己的预览播放器
            player.release()
        }
    }

    // 地址变化（首播 / 切集 / 刷新）就重新装载
    // 等标记读出来再起播，避免"先从头播一帧再跳片头"
    var marksLoaded by remember(markKey) { mutableStateOf(false) }

    LaunchedEffect(currentUrl, player, marksLoaded) {
        if (!marksLoaded) return@LaunchedEffect
        buffering = true
        runCatching {
            // 从缩略播放接管过来的播放器：地址一样就别重新装载，否则会黑屏缓冲一下再跳进度
            val currentUri = player.currentMediaItem?.localConfiguration?.uri?.toString()
            val alreadyLoaded = sharedPlayer != null && currentUri == currentUrl
            if (!alreadyLoaded) player.setMediaItem(MediaItem.fromUri(currentUrl))
            if (restorePosition > 0) {
                player.seekTo(restorePosition)
                restorePosition = -1L
            } else if (startMs > 0) {
                // 详情页缩略播放看到哪儿，全屏就从哪儿接上
                val drift = kotlin.math.abs(runCatching { player.currentPosition }.getOrDefault(0L) - startMs)
                if (!alreadyLoaded || drift > 1_500L) player.seekTo(startMs)
                startMs = -1L
            } else if (introMs > 0) {
                // 片头标记：每集都从这个位置开始
                player.seekTo(introMs)
            } else if (skipIntroSec > 0) {
                // 没记过标记时，用播放设置里的默认片头跳过
                player.seekTo(skipIntroSec * 1000L)
            }
            if (!alreadyLoaded) player.prepare()
            player.playWhenReady = true
        }.onFailure { e -> errorText = e.message ?: e.toString() }
    }

    LaunchedEffect(markKey) {
        val marks = runCatching { markStore.read(markKey) }.getOrDefault(PlayMarks())
        introMs = marks.introMs
        outroMs = marks.outroMs
        marksLoaded = true
    }

    // 换集时清掉"本集已跳片尾"的标记
    LaunchedEffect(currentIndex) { outroSkippedFor = -1 }

    // 倍速 / 循环跟随状态
    LaunchedEffect(speed) { runCatching { player.setPlaybackSpeed(speed) } }
    LaunchedEffect(repeatOne) {
        runCatching { player.repeatMode = if (repeatOne) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF }
    }

    // 进度：OSD 展示期间每 500ms 刷新
    LaunchedEffect(player, osdVisible) {
        while (true) {
            positionMs = runCatching { player.currentPosition }.getOrDefault(0L)
            durationMs = runCatching { player.duration }.getOrDefault(0L).coerceAtLeast(0L)
            // 片尾标记：播到这个点就直接进下一集（只在有下一集时跳，避免最后一集死循环）
            val outroLimit = when {
                outroMs > 0 -> outroMs
                skipOutroSec > 0 && durationMs > 0 -> durationMs - skipOutroSec * 1000L
                else -> -1L
            }
            if (outroLimit > 0 && positionMs >= outroLimit &&
                currentIndex in 0 until episodes.size - 1 &&
                outroSkippedFor != currentIndex
            ) {
                outroSkippedFor = currentIndex
                // 真正的切集放在 goEpisode 定义之后执行（局部函数只能后向引用）
                outroSkipTarget = currentIndex + 1
            }
            delay(if (osdVisible) 500 else 1000)
        }
    }

    /** 上报进度：看完了（离结尾不到 30 秒）就上报 0，让记录清空、下次从头播。 */
    fun reportPosition() {
        val at = runCatching { player.currentPosition }.getOrDefault(0L)
        val total = runCatching { player.duration }.getOrDefault(0L)
        when {
            at > 10_000L && total > 0 && at >= total - 30_000L -> onSavePosition(0L)
            at > 10_000L -> onSavePosition(at)
        }
    }

    // 每 5 秒记一次进度
    LaunchedEffect(player) {
        while (true) {
            delay(5_000)
            reportPosition()
        }
    }

    // 退出播放页时补记一次
    DisposableEffect(player) {
        onDispose { reportPosition() }
    }

    // 按左右键 seek 之后，时间标签短暂停在目标位置，0.8 秒后回到实时进度（拖拽不受影响）
    LaunchedEffect(scrubMs, keySeek) {
        if (keySeek && scrubMs != null) {
            delay(800)
            scrubMs = null
            keySeek = false
        }
    }

    val rootRequester = remember { FocusRequester() }
    val firstActionRequester = remember { FocusRequester() }
    val scrubberRequester = remember { FocusRequester() }
    val rootInteraction = remember { MutableInteractionSource() }
    val rootFocused by rootInteraction.collectIsFocusedAsState()
    LaunchedEffect(Unit) { requestFocusWhenReady(rootRequester) }

    // 画面裸奔（菜单收起）时保证根节点拿着焦点：焦点丢了的话遥控器方向键会整个失效
    LaunchedEffect(osdVisible, showEpisodes, trackDialog) {
        if (!osdVisible && !showEpisodes && trackDialog == null) {
            requestFocusWhenReady(rootRequester)
        }
    }

    // 菜单一出现就把焦点放到「第一个可用按钮」上。
    // 放在这里而不是按键回调里：按键那一刻 OSD 还没组合出来，FocusRequester 还没 attach，请求必然失败。
    LaunchedEffect(osdVisible) {
        if (osdVisible) {
            requestFocusWhenReady(firstActionRequester, maxFrames = 90)
        }
    }

    // 菜单 5 秒没人操作就收起来（焦点在菜单/进度条上也收，收起时把焦点还给播放器根节点，
    // 否则摇控器会对着一个已经消失的按钮发呆）
    LaunchedEffect(osdTick, osdVisible, showEpisodes, trackDialog) {
        if (osdVisible && !showEpisodes && trackDialog == null) {
            delay(5000)
            osdVisible = false
            scrubMs = null
            requestFocusWhenReady(rootRequester)
        }
    }

    fun commitScrub() {
        val target = scrubMs
        scrubMs = null
        keySeek = false
        if (target != null) runCatching { player.seekTo(target) }
    }

    /** 进度条上按左右键：直接跳过去（长按由调用方给更大的步长）。 */
    fun seekTo(target: Long) {
        val clamped = target.coerceIn(0L, if (durationMs > 0) durationMs else Long.MAX_VALUE)
        keySeek = true
        scrubMs = clamped
        runCatching { player.seekTo(clamped) }
    }

    // 播放中不让系统进屏保/休眠
    val screenView = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(screenView) {
        screenView.keepScreenOn = true
        onDispose { screenView.keepScreenOn = false }
    }

    /**
     * 兜底：万一 Compose 这边没拿到焦点（遥控器事件被 Surface / 系统吃掉），
     * 直接在宿主 View 上接管方向键，保证全屏里 ←/→ 一定能快退快进。
     * Compose 正常消费掉的事件不会走到这里，不会重复 seek。
     */
    val hostView = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(hostView) {
        hostView.setOnKeyListener { _, keyCode, event ->
            if (event.action != android.view.KeyEvent.ACTION_DOWN) {
                false
            } else {
                val step = holdStepKeyCode(event.repeatCount)
                when (keyCode) {
                    android.view.KeyEvent.KEYCODE_DPAD_LEFT,
                    android.view.KeyEvent.KEYCODE_MEDIA_REWIND,
                    -> {
                        val at = runCatching { player.currentPosition }.getOrDefault(0L)
                        seekTo(at - step)
                        true
                    }
                    android.view.KeyEvent.KEYCODE_DPAD_RIGHT,
                    android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
                    -> {
                        val at = runCatching { player.currentPosition }.getOrDefault(0L)
                        seekTo(at + step)
                        true
                    }
                    android.view.KeyEvent.KEYCODE_MENU -> {
                        osdVisible = true
                        osdTick += 1
                        scope.launch { requestFocusWhenReady(firstActionRequester) }
                        true
                    }
                    else -> false
                }
            }
        }
        onDispose { hostView.setOnKeyListener(null) }
    }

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
            }.onFailure { e -> errorText = "解析失败：" + (e.message ?: e.toString()) }
        }
    }

    // 片尾到点后真正跳下一集（这里能引用到 goEpisode）
    LaunchedEffect(outroSkipTarget) {
        val target = outroSkipTarget
        if (target >= 0) {
            outroSkipTarget = -1
            goEpisode(target)
        }
    }

    fun refresh() {
        errorText = null
        osdVisible = true
        restorePosition = runCatching { player.currentPosition }.getOrDefault(-1L)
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
            // 手机：第一次点显示操作栏，再点暂停并露出中央播放键，再点继续播放
            // 电视：不挂这层触摸处理，走菜单键 + OK 键
            .then(
                if (isTv) {
                    Modifier
                } else {
                    Modifier.pointerInput(player) {
                        detectTapGestures(
                            onTap = {
                                when {
                                    !osdVisible -> {
                                        osdVisible = true
                                        osdTick += 1
                                    }
                                    player.isPlaying -> {
                                        player.pause()
                                        osdVisible = true
                                        osdTick += 1
                                    }
                                    else -> {
                                        player.play()
                                        osdTick += 1
                                    }
                                }
                            },
                        )
                    }
                },
            )
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) {
                    false
                } else {
                    // 只有遥控器的「菜单键」才唤出菜单：OK 只管暂停/继续，左右只管快进快退
                    if (event.key == Key.Menu) {
                        osdVisible = true
                        osdTick += 1
                    }
                    // 焦点在操作栏/进度条上时，方向键归它们自己用
                    if (!rootFocused) {
                        return@onPreviewKeyEvent false
                    }
                    when (event.key) {
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                            // 用 playWhenReady 判断：刚进播放页/正在缓冲时 isPlaying 还是 false，
                            // 拿 isPlaying 判断会出现"按 OK 没反应"（它去执行 play 了）
                            if (player.playWhenReady) player.pause() else player.play()
                            true
                        }
                        Key.DirectionLeft -> {
                            // 逐次累加 + 长按加速（和进度条上的行为一致）
                            seekTo(
                                runCatching { player.currentPosition }.getOrDefault(positionMs) -
                                    holdStepMs(event),
                            )
                            true
                        }
                        Key.DirectionRight -> {
                            seekTo(
                                runCatching { player.currentPosition }.getOrDefault(positionMs) +
                                    holdStepMs(event),
                            )
                            true
                        }
                        Key.DirectionUp -> {
                            scope.launch { requestFocusWhenReady(firstActionRequester) }
                            true
                        }
                        Key.DirectionDown -> {
                            // 下键直接进进度条，拖拽/微调不用先按一串键
                            scope.launch { requestFocusWhenReady(scrubberRequester) }
                            true
                        }
                        Key.Menu -> {
                            // 电视遥控器的菜单键：打开操作栏并把焦点放进去
                            osdVisible = true
                            osdTick += 1
                            scope.launch { requestFocusWhenReady(firstActionRequester) }
                            true
                        }
                        else -> false
                    }
                }
            },
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            PlayerSurface(
                player = player,
                modifier = if (originalSize) {
                    // 原始比例：不拉伸不裁切，按视频真实宽高比摆放
                    Modifier.aspectRatio(videoAspect)
                } else {
                    Modifier.fillMaxSize()
                },
            )
        }

        // 右上角：当前时间（只在菜单显示时出现）
        if (osdVisible) {
            Text(
                text = clock,
                fontSize = 13.sp,
                color = Color(0xCCFFFFFF),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 20.dp, top = 28.dp),
            )
        }

        // 左上角：只有标题
        if (osdVisible || errorText != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 40.dp, top = 28.dp),
            ) {
                Text(text = displayTitle, fontSize = 17.sp, color = Color.White)
                if (errorText != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(text = errorText!!, fontSize = 14.sp, color = TvBoxColors.Error)
                }
            }
        }

        // 中央播放键：暂停时出现，画一个三个角都是圆角的半透明三角（不套圆圈）
        if (paused && scrubMs == null) {
            androidx.compose.foundation.Canvas(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(112.dp)
                    .clickable { player.play() },
            ) {
                // 三个尖角用 CornerPathEffect 磨圆，填充色再淡一档
                val paint = android.graphics.Paint().apply {
                    isAntiAlias = true
                    color = android.graphics.Color.argb(0x66, 255, 255, 255)
                    pathEffect = android.graphics.CornerPathEffect(size.height * 0.18f)
                }
                val triangle = android.graphics.Path().apply {
                    moveTo(size.width * 0.30f, size.height * 0.17f)
                    lineTo(size.width * 0.82f, size.height * 0.5f)
                    lineTo(size.width * 0.30f, size.height * 0.83f)
                    close()
                }
                drawIntoCanvas { canvas -> canvas.nativeCanvas.drawPath(triangle, paint) }
            }
        }

        // 中央：缓冲网速 / 拖拽时间点
        val scrubTarget = scrubMs
        when {
            scrubTarget != null -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .background(Color(0xCC000000), RoundedCornerShape(10.dp))
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(text = formatTime(scrubTarget), fontSize = 30.sp, color = Color.White)
                    Text(
                        text = formatTime(durationMs),
                        fontSize = 13.sp,
                        color = Color(0x99FFFFFF),
                    )
                }
            }
            buffering && errorText == null -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .background(Color(0x88000000), RoundedCornerShape(10.dp))
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(text = "缓冲中", fontSize = 14.sp, color = Color.White)
                    Spacer(Modifier.height(3.dp))
                    Text(text = formatSpeed(speedKb), fontSize = 13.sp, color = Color(0xCCFFFFFF))
                }
            }
        }

        // 右下角网速：菜单显示时让位给进度条，只在菜单收起时出现
        if (!osdVisible) {
            Text(
                text = formatSpeed(speedKb),
                fontSize = 12.sp,
                color = Color(0x99FFFFFF),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 14.dp),
            )

            // 菜单收起时，底部贴边显示一条纯进度线（没有圆点）
            val lineFraction = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(Color(0x33FFFFFF)),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(lineFraction)
                    .height(3.dp)
                    .background(TvBoxColors.Accent),
            )
        }

        if (osdVisible) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 18.dp),
            ) {
                val actions = listOf(
                    PlayerAction("上集", episodes.isNotEmpty() && currentIndex > 0 && !switching) { goEpisode(currentIndex - 1) },
                    PlayerAction("下集", episodes.isNotEmpty() && currentIndex in 0 until episodes.size - 1 && !switching) { goEpisode(currentIndex + 1) },
                    PlayerAction("选集", episodes.isNotEmpty()) { showEpisodes = true },
                    PlayerAction(if (switching) "刷新中…" else "刷新", !switching) { refresh() },
                    PlayerAction("EXO", true) {
                        Toast.makeText(context, "播放内核：ExoPlayer（当前唯一内核）", Toast.LENGTH_SHORT).show()
                    },
                    PlayerAction(if (hardware) "硬解" else "软解", true) {
                        restorePosition = runCatching { player.currentPosition }.getOrDefault(-1L)
                        hardware = !hardware
                    },
                    PlayerAction(String.format("%.2f", speed), true) {
                        val next = SPEED_STEPS[(SPEED_STEPS.indexOf(speed).coerceAtLeast(0) + 1) % SPEED_STEPS.size]
                        speed = next
                        Toast.makeText(context, "倍速 " + String.format("%.2f", next), Toast.LENGTH_SHORT).show()
                    },
                    PlayerAction(if (originalSize) "原始" else "铺满", true) { originalSize = !originalSize },
                    PlayerAction("字幕", true) { trackDialog = C.TRACK_TYPE_TEXT },
                    PlayerAction("音轨", true) { trackDialog = C.TRACK_TYPE_AUDIO },
                    PlayerAction("视轨", true) { trackDialog = C.TRACK_TYPE_VIDEO },
                    PlayerAction(
                        text = markLabel("片头", introMs),
                        enabled = true,
                        marked = introMs > 0,
                        onClick = {
                            val at = runCatching { player.currentPosition }.getOrDefault(0L)
                            introMs = at
                            scope.launch { markStore.save(markKey, PlayMarks(introMs, outroMs)) }
                            Toast.makeText(context, "片头记为 " + formatTime(at) + "，以后每集从这儿播", Toast.LENGTH_SHORT).show()
                        },
                    ),
                    PlayerAction(
                        text = markLabel("片尾", outroMs),
                        enabled = true,
                        marked = outroMs > 0,
                        onClick = {
                            val at = runCatching { player.currentPosition }.getOrDefault(0L)
                            outroMs = at
                            scope.launch { markStore.save(markKey, PlayMarks(introMs, outroMs)) }
                            Toast.makeText(context, "片尾记为 " + formatTime(at) + "，播到这儿自动下一集", Toast.LENGTH_SHORT).show()
                        },
                    ),
                    PlayerAction(if (repeatOne) "循环中" else "循环", true) {
                        repeatOne = !repeatOne
                        Toast.makeText(context, if (repeatOne) "单集循环：开" else "单集循环：关", Toast.LENGTH_SHORT).show()
                    },
                )
                val firstEnabled = actions.indexOfFirst { it.enabled }.coerceAtLeast(0)

                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    itemsIndexed(items = actions) { index, action ->
                        PlayerActionChip(
                            text = action.text,
                            enabled = action.enabled,
                            onClick = action.onClick,
                            // 按钮下键进进度条（不是回根节点），这样进度条用摇控器也够得着
                            onMoveDown = { scope.launch { requestFocusWhenReady(scrubberRequester) } },
                            requester = if (index == firstEnabled) firstActionRequester else null,
                            marked = action.marked,
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                // 进度条（蓝点可拖拽）+ 左右时间
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(text = formatTime(scrubMs ?: positionMs), fontSize = 14.sp, color = Color.White)
                    ProgressScrubber(
                        positionMs = positionMs,
                        durationMs = durationMs,
                        scrubMs = scrubMs,
                        onScrub = { scrubMs = it },
                        onCommit = { commitScrub() },
                        onSeek = { seekTo(it) },
                        currentMs = { runCatching { player.currentPosition }.getOrDefault(positionMs) },
                        onMoveUp = { scope.launch { requestFocusWhenReady(firstActionRequester) } },
                        onMoveDown = { scope.launch { requestFocusWhenReady(rootRequester) } },
                        requester = scrubberRequester,
                        modifier = Modifier.weight(1f),
                    )
                    Text(text = formatTime(durationMs), fontSize = 14.sp, color = Color.White)
                }
            }
        }

        if (showEpisodes) {
            ListOverlay(
                title = title,
                items = episodes.map { it.name },
                selectedIndex = currentIndex,
                onPick = { index ->
                    showEpisodes = false
                    goEpisode(index)
                },
                onDismiss = { showEpisodes = false },
            )
        }

        trackDialog?.let { type ->
            val options = buildTrackOptions(player, type)
            ListOverlay(
                title = when (type) {
                    C.TRACK_TYPE_TEXT -> "字幕"
                    C.TRACK_TYPE_AUDIO -> "音轨"
                    else -> "视轨"
                },
                items = options.map { it.label },
                selectedIndex = options.indexOfFirst { it.selected }.coerceAtLeast(0),
                onPick = { index ->
                    trackDialog = null
                    applyTrackOption(player, type, options[index])
                },
                onDismiss = { trackDialog = null },
            )
        }
    }
}

/** 播放页的操作按钮：未聚焦灰底白字，聚焦蓝底白字。 */
@Composable
private fun PlayerActionChip(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
    onMoveDown: () -> Unit,
    requester: FocusRequester? = null,
    /** 片头/片尾记过时间时标橙，和普通按钮区分开。 */
    marked: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(6.dp)

    Box(
        modifier = Modifier
            // 固定高度：不同字数/倍速值的按钮（1.00 / 刷新中… / 上集）高度要一样齐
            .height(34.dp)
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
                    !enabled -> Color(0x333A3E45)
                    marked && focused -> Color(0xFFFF9A4D)
                    marked -> Color(0xE6EF7D2A)
                    focused -> TvBoxColors.Accent
                    else -> Color(0xCC3A3E45)
                },
                shape,
            )
            // 聚焦白框：和设置页/分类 chip 一致，电视上一眼能看出焦点在哪
            .then(
                if (focused) {
                    Modifier.border(2.dp, Color.White, shape)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (!enabled) Color(0x66FFFFFF) else Color.White,
            maxLines = 1,
        )
    }
}

/**
 * 进度条：蓝点在当前位置；聚焦后 ←/→ 按 10 秒步进，左右拖拽连续调节。
 * 拖拽过程只更新 scrubMs，松手/OK 才真正 seek。
 */
@Composable
private fun ProgressScrubber(
    positionMs: Long,
    durationMs: Long,
    scrubMs: Long?,
    onScrub: (Long) -> Unit,
    onCommit: () -> Unit,
    /** 左右键：直接跳过去，不等 OK 确认 */
    onSeek: (Long) -> Unit,
    /** 当前真实播放位置（连按/长按时要基于它累加，不能基于 500ms 刷新一次的 positionMs） */
    currentMs: () -> Long,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    requester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    var widthPx by remember { mutableIntStateOf(1) }

    val shown = scrubMs ?: positionMs
    val fraction = if (durationMs > 0) (shown.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

    fun timeAt(x: Float): Long {
        if (durationMs <= 0 || widthPx <= 0) return 0L
        return ((x / widthPx) * durationMs).toLong().coerceIn(0L, durationMs)
    }

    Box(
        modifier = modifier
            .height(28.dp)
            .focusRequester(requester)
            .focusable(interactionSource = interactionSource)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) {
                    false
                } else {
                    when (event.key) {
                        Key.DirectionLeft -> {
                            onSeek(currentMs() - holdStepMs(event))
                            true
                        }
                        Key.DirectionRight -> {
                            onSeek(currentMs() + holdStepMs(event))
                            true
                        }
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                            onCommit()
                            true
                        }
                        Key.DirectionUp -> {
                            onMoveUp()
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
            .onSizeChanged { widthPx = it.width }
            .pointerInput(durationMs, widthPx) {
                detectHorizontalDragGestures(
                    onDragStart = { offset -> onScrub(timeAt(offset.x)) },
                    onHorizontalDrag = { change, _ -> onScrub(timeAt(change.position.x)) },
                    onDragEnd = { onCommit() },
                    onDragCancel = { onCommit() },
                )
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        // 轨道
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (focused) 6.dp else 4.dp)
                .background(Color(0x55FFFFFF), RoundedCornerShape(3.dp)),
        )
        // 已播放
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .height(if (focused) 6.dp else 4.dp)
                .background(TvBoxColors.Accent, RoundedCornerShape(3.dp)),
        )
        // 蓝色小圆点（拖拽/聚焦时放大）
        val active = focused || scrubMs != null
        val thumbSize = if (active) 14.dp else 10.dp
        val density = androidx.compose.ui.platform.LocalDensity.current
        val offsetX = with(density) { (widthPx * fraction).toDp() } - thumbSize / 2
        Box(
            modifier = Modifier
                .offset(x = if (offsetX.value < 0f) 0.dp else offsetX)
                .width(thumbSize)
                .height(thumbSize)
                .background(
                    if (active) TvBoxColors.Accent else Color(0xCC4CC2FF),
                    RoundedCornerShape(50),
                ),
        )
    }
}

/**
 * 按住不放时步长逐级变大：10s → 30s → 1min → 3min → 10min。
 * 遥控器的重复事件带 repeatCount，按得越久它越大，正好拿来当加速档位。
 */
private fun holdStepMs(event: androidx.compose.ui.input.key.KeyEvent): Long =
    holdStepKeyCode(event.nativeKeyEvent.repeatCount)

/** 按住不放的加速档：按得越久，一次跳得越远。 */
private fun holdStepKeyCode(repeat: Int): Long = when {
    repeat < 2 -> 10_000L
    repeat < 5 -> 30_000L
    repeat < 10 -> 60_000L
    repeat < 20 -> 180_000L
    else -> 600_000L
}

private fun buildTrackOptions(player: Player, type: Int): List<TrackOption> {
    val groups = player.currentTracks.groups.filter { it.type == type }
    val selectedGroup = groups.firstOrNull { group ->
        (0 until group.length).any { group.isTrackSelected(it) }
    }
    val list = ArrayList<TrackOption>()
    if (type == C.TRACK_TYPE_TEXT) {
        list.add(
            TrackOption(
                label = "关闭字幕",
                selected = selectedGroup == null,
                disable = true,
            ),
        )
    }
    groups.forEach { group ->
        for (index in 0 until group.length) {
            val track = group.getTrackFormat(index)
            val label = track.label
                ?: track.language
                ?: ("轨道 " + (index + 1) + (if (track.codecs != null) " · " + track.codecs else ""))
            list.add(
                TrackOption(
                    label = label,
                    selected = group === selectedGroup && group.isTrackSelected(index),
                    tracks = group,
                    trackIndex = index,
                ),
            )
        }
    }
    return list
}

private fun applyTrackOption(player: Player, type: Int, option: TrackOption) {
    runCatching {
        val builder = player.trackSelectionParameters.buildUpon()
        if (option.disable) {
            builder.setTrackTypeDisabled(type, true)
            builder.clearOverridesOfType(type)
        } else {
            builder.setTrackTypeDisabled(type, false)
            val group = option.tracks ?: return@runCatching
            builder.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
        }
        player.trackSelectionParameters = builder.build()
    }
}

/** 通用列表弹窗：选集、字幕、音轨、视轨都用它，外观和站点选择一致。 */
@Composable
private fun ListOverlay(
    title: String,
    items: List<String>,
    selectedIndex: Int,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler { onDismiss() }

    val requesters = remember { mutableMapOf<Int, FocusRequester>() }
    val currentRequester = remember { FocusRequester() }
    val innerSource = remember { MutableInteractionSource() }
    val scrimSource = remember { MutableInteractionSource() }

    LaunchedEffect(selectedIndex) { requestFocusWhenReady(currentRequester) }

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
            if (items.isEmpty()) {
                Text(
                    text = "当前没有可选轨道",
                    fontSize = 14.sp,
                    color = TvBoxColors.TextSecondary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                contentPadding = PaddingValues(bottom = 6.dp),
            ) {
                itemsIndexed(items = items) { index, label ->
                    val selected = index == selectedIndex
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
                            text = label,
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

/** 片头/片尾按钮文案：记过时间就只显示时间（按钮同时变橙色）。 */
private fun markLabel(base: String, ms: Long): String =
    if (ms > 0) formatTime(ms) else base

/** 右上角时钟：每 10 秒刷一次就够了。 */
@Composable
private fun rememberClockText(): String {
    var text by remember { mutableStateOf(currentClock()) }
    LaunchedEffect(Unit) {
        while (true) {
            text = currentClock()
            delay(10_000)
        }
    }
    return text
}

private fun currentClock(): String {
    val calendar = java.util.Calendar.getInstance()
    return String.format(
        "%02d:%02d",
        calendar.get(java.util.Calendar.HOUR_OF_DAY),
        calendar.get(java.util.Calendar.MINUTE),
    )
}

/** 是不是电视/盒子：决定走触摸交互还是遥控器交互。 */
private fun isTelevision(context: android.content.Context): Boolean {
    val pm = context.packageManager
    if (pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK)) return true
    if (pm.hasSystemFeature(PackageManager.FEATURE_TELEVISION)) return true
    val uiMode = context.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK
    return uiMode == Configuration.UI_MODE_TYPE_TELEVISION
}

/**
 * 造播放器。
 * hardware=true 走系统硬解；false 用软件解码器（PREFER_SOFTWARE）。
 */
private fun buildPlayer(
    context: android.content.Context,
    hardware: Boolean,
    tunnel: Boolean,
    /** 每次真正发请求时去取当前的请求头：切线路/切集换出来的地址要带上对应的 UA/Referer，否则 403。 */
    headersProvider: () -> Map<String, String> = { emptyMap() },
): ExoPlayer {
    val httpFactory = DefaultHttpDataSource.Factory()
        .setUserAgent("okhttp/3.15")
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(15000)
        .setReadTimeoutMs(20000)

    // 用 ResolvingDataSource 在每次打开前把请求头补上（MediaItem 本身不带 headers）
    val resolving = androidx.media3.datasource.ResolvingDataSource.Factory(
        DefaultDataSource.Factory(context, httpFactory),
    ) { dataSpec ->
        val extra = headersProvider()
        if (extra.isEmpty()) {
            dataSpec
        } else {
            dataSpec.withRequestHeaders(extra)
        }
    }

    val renderersFactory = DefaultRenderersFactory(context).setEnableDecoderFallback(true)
    if (!hardware) {
        renderersFactory.setMediaCodecSelector(MediaCodecSelector.PREFER_SOFTWARE)
    }

    val trackSelector = androidx.media3.exoplayer.trackselection.DefaultTrackSelector(context).apply {
        // 隧道模式：交给硬件直通（部分盒子/电视上 AVR 直通更稳）
        parameters = buildUponParameters().setTunnelingEnabled(tunnel).build()
    }

    return ExoPlayer.Builder(context, renderersFactory)
        .setTrackSelector(trackSelector)
        .setMediaSourceFactory(DefaultMediaSourceFactory(resolving))
        .build()
}
