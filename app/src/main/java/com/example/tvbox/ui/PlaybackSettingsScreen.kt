package com.example.tvbox.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.example.tvbox.ui.theme.TvBoxColors
import com.example.tvbox.ui.theme.TvBoxDimens

/**
 * 播放设置（二级页），条目和念心TV 对齐：
 *   播放核心 / 解码方式 / 渲染方式 / 缩放比例 / 字幕样式 / 字幕大小 /
 *   线路播放 / 隧道模式 / 连线方式
 * 后面补我们自己的：默认倍速 / 片头跳过 / 片尾提前。
 *
 * 点一行就切换（开关型）或弹提示（目前只有固定选项的项）。
 */
@Composable
fun PlaybackSettingsScreen(
    hardware: Boolean,
    scaleOriginal: Boolean,
    tunnel: Boolean,
    speed: String,
    skipIntroSec: String,
    skipOutroSec: String,
    onHardware: (Boolean) -> Unit,
    onScale: (Boolean) -> Unit,
    onTunnel: (Boolean) -> Unit,
    onSpeed: (String) -> Unit,
    onSkipIntro: (String) -> Unit,
    onSkipOutro: (String) -> Unit,
    onNotImplemented: (String) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TvBoxColors.Background)
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Vertical))
            .padding(horizontal = TvBoxDimens.ScreenPadding, vertical = 12.dp)
            // 条目比一屏多，整页可滚动
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SettingListRow("播放核心", "EXO") { onNotImplemented("播放核心切换（当前只有 ExoPlayer）") }
        SettingListRow("解码方式", if (hardware) "硬解" else "软解") { onHardware(!hardware) }
        SettingListRow("渲染方式", "Surface") { onNotImplemented("渲染方式切换（当前只有 Surface）") }
        SettingListRow("缩放比例", if (scaleOriginal) "原始" else "铺满") { onScale(!scaleOriginal) }
        SettingListRow("字幕样式", "预设") { onNotImplemented("字幕样式") }
        SettingListRow("字幕大小", "16") { onNotImplemented("字幕大小") }
        SettingListRow("线路播放", "自动") { onNotImplemented("线路播放") }
        SettingListRow("隧道模式", if (tunnel) "开启" else "关闭") { onTunnel(!tunnel) }
        SettingListRow("连线方式", "OkHttp") { onNotImplemented("连线方式") }
        SettingListRow("默认倍速", speed) {
            val steps = listOf("1.00", "1.25", "1.50", "2.00")
            onSpeed(steps[(steps.indexOf(speed).coerceAtLeast(0) + 1) % steps.size])
        }
        SettingListRow("片头跳过", if (skipIntroSec == "0") "关闭" else skipIntroSec + " 秒") {
            val steps = listOf("0", "90", "120", "180")
            onSkipIntro(steps[(steps.indexOf(skipIntroSec).coerceAtLeast(0) + 1) % steps.size])
        }
        SettingListRow("片尾提前", if (skipOutroSec == "0") "关闭" else skipOutroSec + " 秒") {
            val steps = listOf("0", "60", "90", "120")
            onSkipOutro(steps[(steps.indexOf(skipOutroSec).coerceAtLeast(0) + 1) % steps.size])
        }
    }
}

/** 一行设置：左边名称，右边当前值（念心TV 同款）。 */
@Composable
private fun SettingListRow(label: String, value: String, onClick: () -> Unit) {
    TvTile(
        modifier = Modifier.fillMaxWidth().height(64.dp),
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 20.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                color = TvBoxColors.TextPrimary,
                maxLines = 1,
            )
            Spacer(Modifier.width(20.dp))
            Text(
                text = value,
                fontSize = 18.sp,
                color = TvBoxColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
                modifier = Modifier.weight(1f).padding(end = 4.dp),
            )
        }
    }
}
