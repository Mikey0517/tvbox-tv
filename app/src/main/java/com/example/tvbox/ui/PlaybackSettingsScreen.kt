package com.example.tvbox.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.example.tvbox.ui.theme.TvBoxColors
import com.example.tvbox.ui.theme.TvBoxDimens

/**
 * 播放设置（二级页）：
 *   默认解码 / 默认倍速 / 片头跳过 / 片尾提前
 * 结果写进 SettingsStore，播放页起播时读取。
 */
@Composable
fun PlaybackSettingsScreen(
    hardware: Boolean,
    speed: String,
    skipIntroSec: String,
    skipOutroSec: String,
    onHardware: (Boolean) -> Unit,
    onSpeed: (String) -> Unit,
    onSkipIntro: (String) -> Unit,
    onSkipOutro: (String) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TvBoxColors.Background)
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Vertical))
            .padding(horizontal = TvBoxDimens.ScreenPadding, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "播放设置",
            fontSize = 20.sp,
            color = TvBoxColors.TextPrimary,
            modifier = Modifier.padding(bottom = 4.dp),
        )

        ChoiceRow(
            label = "默认解码",
            options = listOf("硬解" to hardware, "软解" to !hardware),
            modifier = Modifier.fillMaxWidth().weight(1f),
        ) { index -> onHardware(index == 0) }

        ChoiceRow(
            label = "默认倍速",
            options = listOf("1.00" to (speed == "1.00"), "1.25" to (speed == "1.25"), "1.50" to (speed == "1.50"), "2.00" to (speed == "2.00")),
            modifier = Modifier.fillMaxWidth().weight(1f),
        ) { index -> onSpeed(listOf("1.00", "1.25", "1.50", "2.00")[index]) }

        ChoiceRow(
            label = "片头跳过",
            options = listOf("关闭" to (skipIntroSec == "0"), "90 秒" to (skipIntroSec == "90"), "120 秒" to (skipIntroSec == "120"), "180 秒" to (skipIntroSec == "180")),
            modifier = Modifier.fillMaxWidth().weight(1f),
        ) { index -> onSkipIntro(listOf("0", "90", "120", "180")[index]) }

        ChoiceRow(
            label = "片尾提前",
            options = listOf("关闭" to (skipOutroSec == "0"), "60 秒" to (skipOutroSec == "60"), "90 秒" to (skipOutroSec == "90"), "120 秒" to (skipOutroSec == "120")),
            modifier = Modifier.fillMaxWidth().weight(1f),
        ) { index -> onSkipOutro(listOf("0", "60", "90", "120")[index]) }

        Text(
            text = "片头/片尾按钮记下的时间优先于这里的默认值；「返回」回到设置",
            fontSize = 12.sp,
            color = TvBoxColors.TextMuted,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun ChoiceRow(
    label: String,
    options: List<Pair<String, Boolean>>,
    modifier: Modifier = Modifier,
    onPick: (Int) -> Unit,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TvTile(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            contentPadding = PaddingValues(horizontal = 18.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(text = label, fontSize = 18.sp, color = TvBoxColors.TextPrimary)
                Box(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    options.forEachIndexed { index, (text, selected) ->
                        TvChip(
                            text = text,
                            selected = selected,
                            requester = androidx.compose.runtime.remember { FocusRequester() },
                            small = true,
                            onClick = { onPick(index) },
                        )
                    }
                }
            }
        }
    }
}
