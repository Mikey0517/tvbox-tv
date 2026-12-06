package com.example.tvbox.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.example.tvbox.net.UpdateInfo
import com.example.tvbox.ui.theme.TvBoxColors

/**
 * 新版本提示：遮罩 + 版本号 + 更新说明 + 一个占满宽度的下载按钮。
 *
 * 下载时按钮本身就是进度条（底色按进度填充），不再单列一行进度文字，
 * 也不显示 APK 地址——那串东西对用户没意义。
 */
@Composable
fun UpdateOverlay(
    info: UpdateInfo,
    /** 0f..1f，null 表示还没开始下载 */
    progress: Float?,
    /** 出错时的提示（下载失败 / 拉起安装器失败） */
    statusText: String?,
    onInstall: () -> Unit,
    onLater: () -> Unit,
    onRetry: () -> Unit,
) {
    val installRequester = remember { FocusRequester() }
    val laterRequester = remember { FocusRequester() }
    val downloading = progress != null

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
                .fillMaxWidth(0.62f)
                .background(TvBoxColors.Surface, RoundedCornerShape(14.dp))
                .padding(horizontal = 34.dp, vertical = 30.dp),
        ) {
            Text(
                text = "发现新版本 " + info.versionName,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = TvBoxColors.TextPrimary,
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = info.changelog.ifBlank { "无更新说明" },
                fontSize = 16.sp,
                color = TvBoxColors.TextSecondary,
            )
            if (!statusText.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(text = statusText, fontSize = 14.sp, color = TvBoxColors.Error)
            }

            Spacer(Modifier.height(22.dp))

            // 下载按钮 = 进度条：整条占满弹窗宽度，内部按进度填充
            UpdateDownloadButton(
                progress = progress,
                requester = installRequester,
                onClick = if (downloading) onRetry else onInstall,
            )

            Spacer(Modifier.height(14.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val laterText = if (info.forceUpdate) "强制更新，必须安装" else "稍后再说"
                TvChip(
                    text = laterText,
                    selected = false,
                    requester = laterRequester,
                    onClick = if (info.forceUpdate) onRetry else onLater,
                )
            }
        }
    }
}

/** 占满宽度的下载按钮：下载中就变成进度条（左往右填充强调色）。 */
@Composable
private fun UpdateDownloadButton(
    progress: Float?,
    requester: FocusRequester,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(8.dp)
    val text = when {
        progress == null -> "下载并安装"
        progress >= 1f -> "正在安装…"
        else -> "下载中 " + (progress * 100).toInt() + "%"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .focusRequester(requester)
            .focusable(interactionSource = interactionSource)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .background(
                if (focused) TvBoxColors.SurfaceFocused else TvBoxColors.SurfaceSelected,
                shape,
            )
            .then(
                if (focused) Modifier.border(2.dp, Color.White, shape) else Modifier,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (progress != null) {
            // 进度填充层（从左边长出来）
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .align(Alignment.CenterStart)
                    .background(
                        Brush.horizontalGradient(listOf(TvBoxColors.Accent, TvBoxColors.Accent)),
                        shape,
                    ),
            )
        }
        if (focused) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Transparent, shape),
            )
        }
        Text(
            text = text,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (progress != null) Color(0xFF10232E) else TvBoxColors.TextPrimary,
        )
    }
}
