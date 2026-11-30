package com.example.tvbox.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.example.tvbox.data.TvBoxConfig
import com.example.tvbox.ui.theme.TvBoxColors
import com.example.tvbox.ui.theme.TvBoxDimens

/**
 * 设置页：配置源地址 + 服务器地址（更新检查）+ 连接测试。
 * 手机上可以直接点输入框；电视上用遥控器 ↓ 在字段/按钮之间移动。
 */
@Composable
fun SettingsScreen(
    initialUrl: String,
    initialServerUrl: String,
    status: LoadStatus,
    config: TvBoxConfig?,
    serverTestResult: String?,
    onSave: (String, String) -> Unit,
    onTest: (String) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }
    LaunchedEffect(Unit) { android.util.Log.d("TvBoxNav", "Settings composed") }

    var url by remember { mutableStateOf(initialUrl) }
    var serverUrl by remember { mutableStateOf(initialServerUrl) }

    val fieldRequester = remember { FocusRequester() }
    val serverRequester = remember { FocusRequester() }
    val saveRequester = remember { FocusRequester() }
    val testRequester = remember { FocusRequester() }
    val backRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) { requestFocusWhenReady(fieldRequester) }

    TvFocusScrolling {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(TvBoxColors.Background)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical))
                .padding(
                    start = TvBoxDimens.ScreenPadding,
                    end = TvBoxDimens.ScreenPadding,
                    top = 20.dp,
                    bottom = 14.dp,
                ),
        ) {
            TvTopBar(
                title = "设置",
                subtitle = "配置源与更新服务器",
                status = when (status) {
                    is LoadStatus.Loading -> "加载中…"
                    is LoadStatus.Error -> "加载失败"
                    else -> ""
                },
                statusColor = if (status is LoadStatus.Error) TvBoxColors.Error else TvBoxColors.TextMuted,
            )

            Spacer(Modifier.height(16.dp))

            SettingsField(
                label = "配置源地址（TVBox 配置 JSON 的 URL）",
                placeholder = "https://example.com/tvbox.json",
                value = url,
                requester = fieldRequester,
                onValueChange = { url = it },
                onMoveDown = { serverRequester.requestFocus() },
            )

            Spacer(Modifier.height(12.dp))

            SettingsField(
                label = "服务器地址（可选，用于 App 更新检查）",
                placeholder = "http://192.168.1.100:8002",
                value = serverUrl,
                requester = serverRequester,
                onValueChange = { serverUrl = it },
                onMoveDown = { saveRequester.requestFocus() },
            )

            Spacer(Modifier.height(14.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TvChip(
                    text = "保存并加载",
                    selected = true,
                    requester = saveRequester,
                    onClick = { onSave(url.trim(), serverUrl.trim()) },
                )
                TvChip(
                    text = "测试服务器",
                    selected = false,
                    requester = testRequester,
                    onClick = { onTest(serverUrl.trim()) },
                )
                TvChip(
                    text = "返回首页",
                    selected = false,
                    requester = backRequester,
                    onClick = onBack,
                )
            }

            Spacer(Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .background(TvBoxColors.BackgroundElevated, RoundedCornerShape(12.dp))
                    .border(1.dp, TvBoxColors.Border, RoundedCornerShape(12.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(text = "当前状态", fontSize = 14.sp, color = TvBoxColors.TextMuted)

                when (status) {
                    is LoadStatus.Loading -> Text("正在拉取配置…", fontSize = 16.sp, color = TvBoxColors.Accent)
                    is LoadStatus.Error -> Text(status.message, fontSize = 16.sp, color = TvBoxColors.Error)
                    else -> Unit
                }

                config?.let { cfg ->
                    Text(
                        text = cfg.sites.size.toString() + " 个站点 · " + cfg.groups.size + " 个分组 · 直播 " +
                            (cfg.lives.size + if (cfg.livesUrl.isNotBlank()) 1 else 0) + " 路 · 解析 " +
                            cfg.parses.size + " 个",
                        fontSize = 16.sp,
                        color = TvBoxColors.TextPrimary,
                    )
                    Text(
                        text = "spider：" + (cfg.spider.ifBlank { "未配置" }),
                        fontSize = 13.sp,
                        color = TvBoxColors.TextSecondary,
                        maxLines = 2,
                    )
                }

                serverTestResult?.let {
                    Text(text = it, fontSize = 15.sp, color = TvBoxColors.Accent, maxLines = 2)
                }
            }

            Spacer(Modifier.height(10.dp))
            TvHintBar(text = "手机可直接点按输入框；电视上用方向键在字段和按钮间移动")
        }
    }
}

@Composable
private fun SettingsField(
    label: String,
    placeholder: String,
    value: String,
    requester: FocusRequester,
    onValueChange: (String) -> Unit,
    onMoveDown: () -> Unit,
) {
    Column {
        Text(text = label, fontSize = 14.sp, color = TvBoxColors.TextMuted)
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(TvBoxColors.Surface, RoundedCornerShape(10.dp))
                .border(1.dp, TvBoxColors.Border, RoundedCornerShape(10.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            if (value.isEmpty()) {
                Text(text = placeholder, fontSize = 17.sp, color = TvBoxColors.TextMuted)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(color = TvBoxColors.TextPrimary, fontSize = 17.sp),
                cursorBrush = SolidColor(TvBoxColors.Accent),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Done,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(requester)
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown) {
                            onMoveDown()
                            true
                        } else {
                            false
                        }
                    },
            )
        }
    }
}
