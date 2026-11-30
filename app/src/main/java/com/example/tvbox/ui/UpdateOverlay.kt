package com.example.tvbox.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.example.tvbox.net.UpdateInfo
import com.example.tvbox.ui.theme.TvBoxColors

/** 新版本提示：半透明遮罩 + 版本号 + 更新说明 + 两个按钮。 */
@Composable
fun UpdateOverlay(
    info: UpdateInfo,
    progressText: String?,
    onInstall: () -> Unit,
    onLater: () -> Unit,
    onRetry: () -> Unit,
) {
    val installRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        requestFocusWhenReady(installRequester)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xE6000000)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.7f)
                .background(TvBoxColors.Surface, RoundedCornerShape(14.dp))
                .padding(36.dp),
        ) {
            Text(
                text = "发现新版本 " + info.versionName + "（versionCode " + info.versionCode + "）",
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = TvBoxColors.TextPrimary,
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = info.changelog.ifBlank { "无更新说明" },
                fontSize = 17.sp,
                color = TvBoxColors.TextSecondary,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = progressText ?: "下载地址：" + info.apkUrl,
                fontSize = 14.sp,
                color = if (progressText != null) TvBoxColors.Accent else TvBoxColors.TextSecondary,
            )
            Spacer(Modifier.height(26.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                TvChip(
                    text = if (progressText == null) "下载并安装" else "重试下载",
                    selected = true,
                    requester = installRequester,
                    onClick = if (progressText == null) onInstall else onRetry,
                )
                TvChip(
                    text = if (info.forceUpdate) "强制更新，必须安装" else "稍后再说",
                    selected = false,
                    requester = remember { FocusRequester() },
                    onClick = if (info.forceUpdate) onRetry else onLater,
                )
            }
            Spacer(Modifier.width(8.dp))
        }
    }
}
