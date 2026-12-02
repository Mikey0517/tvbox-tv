package com.example.tvbox.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.example.tvbox.BuildConfig
import com.example.tvbox.ui.theme.TvBoxColors
import com.example.tvbox.ui.theme.TvBoxDimens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 设置页：按参考截图做成「大块磁贴」的样子，8 行等高刚好铺满一屏。
 *
 * 点播（配置源，可编辑）
 * 直播 / 壁纸（当前值 + 两个图标按钮）
 * 两列：播放设置·弹幕设置 / 个性设置·Proxy / 备份·恢复 / 缓存·DoH
 * 版本（整行）
 *
 * 除「点播 / 缓存 / 版本」外都先保留入口，点了给一句提示。
 * 磁贴默认无边框，只有遥控器聚焦时才画聚焦框。
 */
@Composable
fun SettingsScreen(
    configUrl: String,
    livesSummary: String,
    wallpaper: String,
    status: LoadStatus,
    onSaveConfigUrl: (String) -> Unit,
    onReload: () -> Unit,
    configHistory: List<String>,
    liveHistory: List<String>,
    onPickConfigHistory: (String) -> Unit,
    onPickLiveHistory: (String) -> Unit,
    onNotImplemented: (String) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var urlText by remember(configUrl) { mutableStateOf(configUrl) }

    // 历史弹窗：null=关闭，否则是要展示哪一类历史
    var historyTarget by remember { mutableStateOf<String?>(null) }

    val cacheSize by produceState(initialValue = "…") {
        value = withContext(Dispatchers.IO) { formatSize(dirSize(context.cacheDir)) }
    }

    TvFocusScrolling {
        Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(TvBoxColors.Background)
                // 只让状态栏/导航栏留白；键盘用 adjustNothing 覆盖，不能用 safeDrawing（它含 IME 会把页面压扁）
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Vertical))
                .padding(horizontal = TvBoxDimens.ScreenPadding, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // 8 行等高：每行 weight(1f)，整页刚好占满屏幕高度
            Box(Modifier.fillMaxWidth().weight(1f)) {
                InputTile(
                    label = "点播",
                    value = urlText,
                    onValueChange = { urlText = it },
                    placeholder = "配置 JSON 地址",
                    primaryGlyph = "⌂",
                    secondaryLabel = "历史",
                    onPrimary = { onSaveConfigUrl(urlText) },
                    onSecondary = { historyTarget = "config" },
                )
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                InfoTile(
                    label = "直播",
                    value = livesSummary.ifBlank { "配置里没有直播源" },
                    primaryGlyph = "⌂",
                    secondaryLabel = "历史",
                    onPrimary = { onNotImplemented("直播源切换") },
                    onSecondary = { historyTarget = "live" },
                )
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                InfoTile(
                    label = "壁纸",
                    value = wallpaper.ifBlank { "未设置壁纸" },
                    primaryGlyph = "⌂",
                    secondaryLabel = "⟳",
                    onPrimary = { onNotImplemented("壁纸设置") },
                    onSecondary = { onNotImplemented("壁纸刷新") },
                )
            }
            SettingRow(Modifier.weight(1f),
                left = { SettingTile("播放设置") { onNotImplemented("播放设置") } },
                right = { SettingTile("弹幕设置") { onNotImplemented("弹幕设置") } },
            )
            SettingRow(Modifier.weight(1f),
                left = { SettingTile("个性设置") { onNotImplemented("个性设置") } },
                right = { SettingTile("Proxy") { onNotImplemented("Proxy") } },
            )
            SettingRow(Modifier.weight(1f),
                left = { SettingTile("备份", value = "手动") { onNotImplemented("备份") } },
                right = { SettingTile("恢复") { onNotImplemented("恢复") } },
            )
            SettingRow(Modifier.weight(1f),
                left = { SettingTile("缓存", value = cacheSize) { onNotImplemented("缓存清理") } },
                right = { SettingTile("DoH", value = "系统") { onNotImplemented("DoH") } },
            )
            Box(Modifier.fillMaxWidth().weight(1f)) {
                SettingTile(
                    label = "版本",
                    value = BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")",
                ) { onNotImplemented("版本") }
            }

            if (status is LoadStatus.Error) {
                Text(
                    text = "配置加载失败：" + status.message,
                    fontSize = 12.sp,
                    color = TvBoxColors.Error,
                    maxLines = 2,
                )
            }
        }

        when (historyTarget) {
            "config" -> HistoryOverlay(
                title = "配置源历史",
                items = configHistory,
                onPick = { picked ->
                    historyTarget = null
                    urlText = picked
                    onPickConfigHistory(picked)
                },
                onDismiss = { historyTarget = null },
            )
            "live" -> HistoryOverlay(
                title = "直播源历史",
                items = liveHistory,
                onPick = { picked ->
                    historyTarget = null
                    onPickLiveHistory(picked)
                },
                onDismiss = { historyTarget = null },
            )
        }
        }
    }
}

@Composable
private fun SettingRow(
    modifier: Modifier = Modifier,
    left: @Composable () -> Unit,
    right: @Composable () -> Unit,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.weight(1f).fillMaxHeight()) { left() }
        Box(Modifier.weight(1f).fillMaxHeight()) { right() }
    }
}

/** 纯展示磁贴：左边功能名，右边值。默认没边框，聚焦才画。 */
@Composable
private fun SettingTile(
    label: String,
    value: String = "",
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(4.dp)

    Row(
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(remember { FocusRequester() })
            .focusable(interactionSource = interactionSource)
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown &&
                    (event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.NumPadEnter)
                ) {
                    onClick()
                    true
                } else {
                    false
                }
            }
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .background(if (focused) TvBoxColors.SurfaceFocused else TvBoxColors.Surface, shape)
            .then(
                if (focused) Modifier.border(2.dp, TvBoxColors.BorderFocused, shape) else Modifier,
            )
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = TvBoxColors.TextPrimary,
            maxLines = 1,
        )
        if (value.isNotBlank()) {
            Spacer(Modifier.weight(1f))
            Text(
                text = value,
                fontSize = 15.sp,
                color = TvBoxColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 10.dp),
            )
        }
    }
}

/** 带输入框的磁贴（点播）。 */
@Composable
private fun InputTile(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    primaryGlyph: String,
    secondaryLabel: String,
    onPrimary: () -> Unit,
    onSecondary: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(TvBoxColors.Surface, RoundedCornerShape(4.dp))
            .padding(start = 18.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = TvBoxColors.TextPrimary,
            modifier = Modifier.width(96.dp),
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .background(TvBoxColors.Background, RoundedCornerShape(3.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            if (value.isEmpty()) {
                Text(text = placeholder, fontSize = 15.sp, color = TvBoxColors.TextMuted, maxLines = 1)
            }
            val focusManager = LocalFocusManager.current
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(color = TvBoxColors.TextPrimary, fontSize = 15.sp),
                cursorBrush = SolidColor(TvBoxColors.Accent),
                modifier = Modifier
                    .fillMaxWidth()
                    // 输入框默认会吃掉上下键，遥控器就出不去；这里把上/下交回焦点系统
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown &&
                            (event.key == Key.DirectionDown || event.key == Key.DirectionUp)
                        ) {
                            focusManager.moveFocus(
                                if (event.key == Key.DirectionDown) FocusDirection.Down else FocusDirection.Up,
                            )
                            true
                        } else {
                            false
                        }
                    },
            )
        }
        IconGroup(
            primaryGlyph = primaryGlyph,
            secondaryLabel = secondaryLabel,
            onPrimary = onPrimary,
            onSecondary = onSecondary,
        )
    }
}

/** 带两个小按钮的信息磁贴（直播 / 壁纸）。 */
@Composable
private fun InfoTile(
    label: String,
    value: String,
    primaryGlyph: String,
    secondaryLabel: String,
    onPrimary: () -> Unit,
    onSecondary: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(TvBoxColors.Surface, RoundedCornerShape(4.dp))
            .padding(start = 18.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = TvBoxColors.TextPrimary,
            modifier = Modifier.width(96.dp),
        )
        Text(
            text = value,
            fontSize = 15.sp,
            color = TvBoxColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconGroup(
            primaryGlyph = primaryGlyph,
            secondaryLabel = secondaryLabel,
            onPrimary = onPrimary,
            onSecondary = onSecondary,
        )
    }
}

/**
 * 磁贴右侧的两个小按钮：不画方块底、只放图标/文字，
 * 前面加一条细分隔线，和磁贴本身是一体的（参考截图）。
 */
@Composable
private fun IconGroup(
    primaryGlyph: String,
    secondaryLabel: String,
    onPrimary: () -> Unit,
    onSecondary: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(26.dp)
                .background(TvBoxColors.Border),
        )
        GhostButton(primaryGlyph, onPrimary)
        GhostButton(secondaryLabel, onSecondary)
    }
}

/** 无底色的图标按钮，只有聚焦时才出现描边。 */
@Composable
private fun GhostButton(label: String, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(3.dp)

    Box(
        modifier = Modifier
            .padding(start = 2.dp)
            .size(width = 56.dp, height = 44.dp)
            .focusRequester(remember { FocusRequester() })
            .focusable(interactionSource = interactionSource)
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown &&
                    (event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.NumPadEnter)
                ) {
                    onClick()
                    true
                } else {
                    false
                }
            }
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .background(if (focused) TvBoxColors.SurfaceFocused else Color.Transparent, shape)
            .then(
                if (focused) Modifier.border(2.dp, TvBoxColors.BorderFocused, shape) else Modifier,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 15.sp,
            fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Normal,
            color = if (focused) TvBoxColors.TextPrimary else TvBoxColors.TextSecondary,
            maxLines = 1,
        )
    }
}

/** 历史弹窗：列出用过的配置源 / 直播源。 */
@Composable
private fun HistoryOverlay(
    title: String,
    items: List<String>,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler { onDismiss() }

    val requesters = remember { mutableMapOf<Int, FocusRequester>() }
    val firstRequester = remember { FocusRequester() }
    val scrimSource = remember { MutableInteractionSource() }
    val innerSource = remember { MutableInteractionSource() }

    LaunchedEffect(items.size) { requestFocusWhenReady(firstRequester) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x99000000))
            .clickable(interactionSource = scrimSource, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .width(560.dp)
                .fillMaxHeight(0.8f)
                .background(TvBoxColors.Surface, RoundedCornerShape(6.dp))
                .clickable(interactionSource = innerSource, indication = null) {}
                .padding(14.dp),
        ) {
            Text(
                text = title,
                fontSize = 15.sp,
                color = TvBoxColors.TextMuted,
                maxLines = 1,
                modifier = Modifier.padding(start = 6.dp, bottom = 8.dp),
            )
            if (items.isEmpty()) {
                Text(
                    text = "还没有历史记录",
                    fontSize = 15.sp,
                    color = TvBoxColors.TextSecondary,
                    modifier = Modifier.padding(6.dp),
                )
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                itemsIndexed(items = items) { index, item ->
                    val interactionSource = remember { MutableInteractionSource() }
                    val focused by interactionSource.collectIsFocusedAsState()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(
                                if (index == 0) firstRequester
                                else requesters.getOrPut(index) { FocusRequester() },
                            )
                            .focusable(interactionSource = interactionSource)
                            .onPreviewKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown &&
                                    (event.key == Key.DirectionCenter || event.key == Key.Enter ||
                                        event.key == Key.NumPadEnter)
                                ) {
                                    onPick(item)
                                    true
                                } else {
                                    false
                                }
                            }
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                onClick = { onPick(item) },
                            )
                            .background(
                                if (focused) TvBoxColors.SurfaceFocused else Color.Transparent,
                                RoundedCornerShape(3.dp),
                            )
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = item,
                            fontSize = 15.sp,
                            color = if (focused) TvBoxColors.TextPrimary else TvBoxColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

private fun dirSize(dir: File?): Long {
    if (dir == null || !dir.exists()) return 0L
    return runCatching {
        dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }.getOrDefault(0L)
}

private fun formatSize(bytes: Long): String = when {
    bytes <= 0 -> "0 MB"
    bytes < 1024L * 1024L -> String.format("%.0f KB", bytes / 1024f)
    bytes < 1024L * 1024L * 1024L -> String.format("%.1f MB", bytes / (1024f * 1024f))
    else -> String.format("%.2f GB", bytes / (1024f * 1024f * 1024f))
}