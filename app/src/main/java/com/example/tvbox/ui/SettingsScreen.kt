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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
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
 * 设置页：8 行等高铺满一屏。
 *
 * 前两行是「一个大的内容框 + 两个独立的小图标框」（小房子 / 历史），
 * 三者都是同一个公共组件 [TvTile]，只是宽度不同。
 * 后面的两列网格也全部用它。
 */
@Composable
fun SettingsScreen(
    configUrl: String,
    livesValue: String,
    wallpaperValue: String,
    status: LoadStatus,
    configHistory: List<String>,
    liveHistory: List<String>,
    onSaveConfigUrl: (String) -> Unit,
    onSaveLives: (String) -> Unit,
    onSaveWallpaper: (String) -> Unit,
    onPickConfigHistory: (String) -> Unit,
    onPickLiveHistory: (String) -> Unit,
    onPushLink: (String) -> Unit,
    onOpenPlaybackSettings: () -> Unit,
    onNotImplemented: (String) -> Unit,
    /** 当前服务器状态（局域网 / 公网 / 自定义 / 未连接），见 ServerEndpoint。 */
    serverLabel: String = "检测中…",
    /** 当前实际在用的服务器地址，显示在版本磁贴副标题里便于排查。 */
    serverBase: String = "",
    /** 点「版本」重新探测地址并检查更新。 */
    onCheckUpdate: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var urlText by remember(configUrl) { mutableStateOf(configUrl) }
    var livesText by remember(livesValue) { mutableStateOf(livesValue) }
    var wallpaperText by remember(wallpaperValue) { mutableStateOf(wallpaperValue) }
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
                    // 只让状态栏/导航栏留白；键盘用 adjustNothing 覆盖，不能用 safeDrawing（它含 IME）
                    .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Vertical))
                    .padding(horizontal = TvBoxDimens.ScreenPadding, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ActionTileRow(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    label = "点播",
                    onApply = { onPushLink("config") },
                    onAction = { historyTarget = "config" },
                    actionIcon = Icons.Filled.History,
                ) {
                    UrlField(
                        value = urlText,
                        onValueChange = { urlText = it },
                        placeholder = "配置 JSON 地址",
                        onCommit = { if (urlText.isNotBlank()) onSaveConfigUrl(urlText) },
                    )
                }

                ActionTileRow(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    label = "直播",
                    onApply = { onPushLink("lives") },
                    onAction = { historyTarget = "live" },
                    actionIcon = Icons.Filled.History,
                ) {
                    UrlField(
                        value = livesText,
                        onValueChange = { livesText = it },
                        placeholder = "直播源 m3u / txt 地址",
                        onCommit = { onSaveLives(livesText) },
                    )
                }

                ActionTileRow(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    label = "壁纸",
                    onApply = { onPushLink("wallpaper") },
                    onAction = { onNotImplemented("壁纸应用") },
                    actionIcon = Icons.Filled.Refresh,
                ) {
                    UrlField(
                        value = wallpaperText,
                        onValueChange = { wallpaperText = it },
                        placeholder = "壁纸图片地址",
                        onCommit = { onSaveWallpaper(wallpaperText) },
                    )
                }

                SettingRow(Modifier.fillMaxWidth().weight(1f),
                    left = { SettingTile("播放设置") { onOpenPlaybackSettings() } },
                    right = { SettingTile("弹幕设置") { onNotImplemented("弹幕设置") } },
                )
                SettingRow(Modifier.fillMaxWidth().weight(1f),
                    left = { SettingTile("个性设置") { onNotImplemented("个性设置") } },
                    right = { SettingTile("Proxy") { onNotImplemented("Proxy") } },
                )
                SettingRow(Modifier.fillMaxWidth().weight(1f),
                    left = { SettingTile("备份", value = "手动") { onNotImplemented("备份") } },
                    right = { SettingTile("恢复") { onNotImplemented("恢复") } },
                )
                SettingRow(Modifier.fillMaxWidth().weight(1f),
                    left = { SettingTile("缓存", value = cacheSize) { onNotImplemented("缓存清理") } },
                    right = { SettingTile("DoH", value = "系统") { onNotImplemented("DoH") } },
                )
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    // 点一下 = 重新探测服务器地址（局域网优先，失败落公网）并检查更新
                    SettingTile(
                        label = "版本",
                        value = BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")",
                        subtitle = "服务器 " + serverLabel +
                            if (serverBase.isBlank()) "" else " · " + serverBase,
                    ) { onCheckUpdate() }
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

/** 一行三格：内容框 + 小房子 + 历史（三个独立的框）。 */
@Composable
private fun ActionTileRow(
    modifier: Modifier = Modifier,
    label: String,
    onApply: () -> Unit,
    onAction: () -> Unit,
    actionIcon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TvTile(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            contentPadding = PaddingValues(start = 18.dp, end = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TvBoxColors.TextPrimary,
                    modifier = Modifier.width(84.dp),
                )
                Box(modifier = Modifier.weight(1f)) { content() }
            }
        }
        IconTile(icon = Icons.Filled.Home, onClick = onApply)
        IconTile(icon = actionIcon, onClick = onAction)
    }
}

/** 右侧的小图标框：正方形（高度撑满这一行，宽度按 1:1）。 */
@Composable
private fun IconTile(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    TvTile(
        modifier = Modifier.fillMaxHeight().aspectRatio(1f),
        onClick = onClick,
        contentPadding = PaddingValues(0.dp),
        contentAlignment = Alignment.Center,
    ) {
        androidx.tv.material3.Icon(
            imageVector = icon,
            contentDescription = null,
            tint = TvBoxColors.TextSecondary,
            modifier = Modifier.size(26.dp),
        )
    }
}

@Composable
private fun TileValue(value: String) {
    Text(
        text = value,
        fontSize = 15.sp,
        color = TvBoxColors.TextSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun UrlField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onCommit: () -> Unit = {},
) {
    val focusManager = LocalFocusManager.current
    // 和参考 App 一致：不套内层灰底，文字直接右对齐贴在磁贴里
    Box(
        modifier = Modifier
            .fillMaxWidth()
            // 焦点离开输入框就保存（电视上敲完按方向键走开即生效）
            .onFocusChanged { state ->
                if (!state.isFocused) onCommit()
            },
        contentAlignment = Alignment.CenterEnd,
    ) {
        if (value.isEmpty()) {
            Text(text = placeholder, fontSize = 15.sp, color = TvBoxColors.TextMuted, maxLines = 1)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(
                color = TvBoxColors.TextPrimary,
                fontSize = 15.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
            ),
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
}

@Composable
private fun SettingRow(
    modifier: Modifier = Modifier,
    left: @Composable () -> Unit,
    right: @Composable () -> Unit,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.weight(1f).fillMaxHeight()) { left() }
        Box(Modifier.weight(1f).fillMaxHeight()) { right() }
    }
}

/** 纯展示磁贴：左边功能名，右边值；[subtitle] 是下方一行小字（例如服务器地址状态）。 */
@Composable
private fun SettingTile(
    label: String,
    value: String = "",
    subtitle: String = "",
    onClick: () -> Unit,
) {
    TvTile(
        modifier = Modifier.fillMaxSize(),
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 18.dp),
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.Center) {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                    Box(Modifier.weight(1f))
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
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = TvBoxColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

/** 历史弹窗。 */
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
                                RoundedCornerShape(4.dp),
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