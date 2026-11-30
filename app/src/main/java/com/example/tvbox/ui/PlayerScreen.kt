package com.example.tvbox.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.compose.PlayerSurface
import androidx.tv.material3.Text
import com.example.tvbox.ui.theme.TvBoxColors

/**
 * 播放页：Media3 + PlayerSurface。
 * 遥控器：OK 暂停/继续，← → 快退/快进 10 秒，返回键退出并释放播放器。
 */
@Composable
fun PlayerScreen(
    title: String,
    url: String,
    onBack: () -> Unit,
    headers: Map<String, String> = emptyMap(),
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val player = remember {
        // 很多直播源按 UA 限流，这里把配置里的 ua 透传给数据源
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
    }
    // 播放页没有任何可聚焦子组件，如果不主动抢焦点，遥控器按键根本不会派发到这里
    val rootFocus = remember { FocusRequester() }
    var statusText by remember { mutableStateOf("准备播放…") }
    var osdVisible by remember { mutableStateOf(true) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var paused by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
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
            player.removeListener(listener)
            player.release()
        }
    }

    // 电视上的 OSD 不该常驻：任意按键唤出，4 秒后自动收起
    LaunchedEffect(osdVisible) {
        if (osdVisible) {
            delay(4000)
            osdVisible = false
        }
    }

    LaunchedEffect(Unit) {
        requestFocusWhenReady(rootFocus)
    }

    LaunchedEffect(url) {
        runCatching {
            player.setMediaItem(MediaItem.fromUri(url))
            player.prepare()
            player.playWhenReady = true
        }.onFailure { e ->
            errorText = e.message ?: e.toString()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) {
                    false
                } else {
                    osdVisible = true
                    when (event.key) {
                        Key.DirectionCenter, Key.Enter -> {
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
                        else -> false
                    }
                }
            },
    ) {
        PlayerSurface(player = player, modifier = Modifier.fillMaxSize())

        if (!osdVisible && errorText == null) return@Box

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
            Spacer(Modifier.height(4.dp))
            Text(text = url.take(120), fontSize = 12.sp, color = TvBoxColors.TextSecondary)
            val looksLikeMedia = listOf(".m3u8", ".mp4", ".flv", ".ts", ".mkv", ".mpd", ".webm")
                .any { url.contains(it, ignoreCase = true) }
            if (!looksLikeMedia) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "提示：该地址不是直链媒体，可能需要解析器（阶段 5 接入 parses）",
                    fontSize = 12.sp,
                    color = TvBoxColors.Accent,
                )
            }
        }
    }
}
