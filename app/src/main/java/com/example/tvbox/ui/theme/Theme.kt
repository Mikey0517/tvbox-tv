package com.example.tvbox.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme

/**
 * 配色与尺寸令牌。
 * 电视场景默认深色：背景接近纯黑，卡片比背景亮一档，焦点再亮一档，
 * 这样在暗环境里"焦点在哪"一眼能看出来。
 */
object TvBoxColors {
    val Background = Color(0xFF15161A)
    val BackgroundElevated = Color(0xFF1B1C21)
    val Surface = Color(0xFF1F2026)
    val SurfaceFocused = Color(0xFF2C2E36)
    val SurfaceSelected = Color(0xFF262830)
    val Border = Color(0xFF2A2C33)
    val BorderFocused = Color(0xFF4CC2FF)

    val TextPrimary = Color(0xFFF2F5F8)
    val TextSecondary = Color(0xFF97A3B0)
    val TextMuted = Color(0xFF6B7784)

    val Accent = Color(0xFF4CC2FF)
    val AccentSoft = Color(0x334CC2FF)
    val Success = Color(0xFF4ADE80)
    val Warning = Color(0xFFFBBF24)
    val Error = Color(0xFFFF6B6B)
}

object TvBoxDimens {
    val ScreenPadding = 20.dp
    val CardRadius = 14.dp
    val ChipRadius = 999.dp
    val Gap = 12.dp
}

@Composable
fun TvBoxTheme(content: @Composable () -> Unit) {
    // tv-material 的 MaterialTheme 默认就是 TV 深色方案，这里只做统一入口。
    MaterialTheme(content = content)
}
