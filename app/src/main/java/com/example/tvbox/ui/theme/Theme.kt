package com.example.tvbox.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme

/**
 * 配色与尺寸令牌。
 *
 * 浅色主题：背景是中性浅灰（不是之前偏绿的灰），卡片比背景再亮一档，
 * 文字深灰，强调色用深青。焦点只靠描边表达，磁贴本身不画边框。
 * 注意：海报卡上的标题/评分叠加在黑色渐变上，那里固定用白色（见 PosterCard）。
 */
object TvBoxColors {
    val Background = Color(0xFFE9E9E9)
    val BackgroundElevated = Color(0xFFDFDFDF)
    val Surface = Color(0xFFF4F4F4)
    val SurfaceFocused = Color(0xFFDCDCDC)
    val SurfaceSelected = Color(0xFFE3E3E3)
    val Border = Color(0xFFC7C7C7)
    val BorderFocused = Color(0xFF2F6F7E)

    val TextPrimary = Color(0xFF1E1E1E)
    val TextSecondary = Color(0xFF4A4A4A)
    val TextMuted = Color(0xFF787878)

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
