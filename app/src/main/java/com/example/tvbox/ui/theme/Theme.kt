package com.example.tvbox.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme

/**
 * 配色与尺寸令牌。
 *
 * 按参考 App（念心 TV）取色：
 *   背景 #646464、磁贴 #505050、聚焦磁贴更暗 #3C3C3C + 白色 2dp 描边、文字白色。
 * 深浅两级灰 + 纯白文字，是这类影视聚合 App 的通用做法：海报颜色不被背景抢。
 * 注意：海报卡上的标题/评分叠加在黑色渐变上，那里固定用白色（见 PosterCard）。
 */
object TvBoxColors {
    val Background = Color(0xFF646464)
    val BackgroundElevated = Color(0xFF565656)
    val Surface = Color(0xFF505050)
    val SurfaceFocused = Color(0xFF3C3C3C)
    val SurfaceSelected = Color(0xFF585858)
    val Border = Color(0xFF6E6E6E)
    val BorderFocused = Color(0xFFFFFFFF)

    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFDADADA)
    val TextMuted = Color(0xFFB0B0B0)

    val Accent = Color(0xFF8FD8E8)
    val AccentSoft = Color(0x338FD8E8)
    val Success = Color(0xFF7BD88F)
    val Warning = Color(0xFFFFC65C)
    val Error = Color(0xFFFF8A80)

    /** 叠加在视频/海报上的文字永远用白。 */
    val OnMedia = Color(0xFFFFFFFF)
}

object TvBoxDimens {
    val ScreenPadding = 20.dp
    val CardRadius = 14.dp
    val ChipRadius = 10.dp
    val Gap = 12.dp
}

@Composable
fun TvBoxTheme(content: @Composable () -> Unit) {
    // tv-material 的 MaterialTheme 默认就是 TV 深色方案，这里只做统一入口。
    MaterialTheme(content = content)
}
