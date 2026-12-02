package com.example.tvbox.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme

/**
 * 配色与尺寸令牌。
 *
 * 按参考截图换成浅色系：背景是带一点绿的浅灰（电视上不刺眼），
 * 卡片比背景略亮，焦点用深青色描边 + 暖一档的底色。
 * 注意：海报卡上的标题/评分叠加在黑色渐变上，那里必须固定用白色，
 * 不能跟着 TextPrimary 变深（见 PosterCard）。
 */
object TvBoxColors {
    val Background = Color(0xFFC8D4D0)
    val BackgroundElevated = Color(0xFFBCC9C4)
    val Surface = Color(0xFFD8E1DE)
    val SurfaceFocused = Color(0xFFAFC2BC)
    val SurfaceSelected = Color(0xFFC2D1CC)
    val Border = Color(0xFFA5B4AF)
    val BorderFocused = Color(0xFF2F7A88)

    val TextPrimary = Color(0xFF1F2729)
    val TextSecondary = Color(0xFF44504F)
    val TextMuted = Color(0xFF6B7A77)

    val Accent = Color(0xFF1F6F7E)
    val AccentSoft = Color(0x331F6F7E)
    val Success = Color(0xFF2E7D4F)
    val Warning = Color(0xFFB26A00)
    val Error = Color(0xFFA62A21)

    /** 叠加在视频/海报上的文字永远用白（不随主题变深）。 */
    val OnMedia = Color(0xFFF7FAFA)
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
