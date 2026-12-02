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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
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
 * 设置页：按参考截图做成「大块磁贴」的样子。
 *
 *   ┌ 点播   [配置地址输入框]            ⌂ ⟳ ┐
 *   ┌ 直播   [当前直播源]                ⌂ ⟳ ┐
 *   ┌ 壁纸   [当前壁纸地址]              ⌂ ⟳ ┐
 *   ┌ 播放设置 ┐┌ 弹幕设置 ┐
 *   ┌ 个性设置 ┐┌ Proxy   ┐
 *   ┌ 备份 手动 ┐┌ 恢复   ┐
 *   ┌ 缓存 80.5MB ┐┌ DoH 系统 ┐
 *   ┌ 版本 1.0.4 ┐┌ 关于   ┐
 *
 * 除「点播 / 版本 / 缓存」外都先保留入口（点了给一句提示），
 * 对应截图里那些还没实现的功能。
 */
@Composable
fun SettingsScreen(
    configUrl: String,
    serverUrl: String,
    livesSummary: String,
    wallpaper: String,
    status: LoadStatus,
    onSaveConfigUrl: (String) -> Unit,
    onReload: () -> Unit,
    onSaveServerUrl: (String) -> Unit,
    onTestServer: (String) -> Unit,
    onNotImplemented: (String) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var urlText by remember(configUrl) { mutableStateOf(configUrl) }
    var serverText by remember(serverUrl) { mutableStateOf(serverUrl) }

    val cacheSize by produceState(initialValue = "…") {
        value = withContext(Dispatchers.IO) { formatSize(dirSize(context.cacheDir)) }
    }

    TvFocusScrolling {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(TvBoxColors.Background)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = TvBoxDimens.ScreenPadding, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 点播：配置源
            InputTile(
                label = "点播",
                value = urlText,
                onValueChange = { urlText = it },
                placeholder = "配置 JSON 地址",
                primaryGlyph = "⌂",
                secondaryGlyph = "⟳",
                onPrimary = { onSaveConfigUrl(urlText) },
                onSecondary = { onReload() },
            )

            // 直播
            InfoTile(
                label = "直播",
                value = livesSummary.ifBlank { "配置里没有直播源" },
                primaryGlyph = "⌂",
                secondaryGlyph = "⟳",
                onPrimary = { onNotImplemented("直播源切换") },
                onSecondary = { onNotImplemented("直播源刷新") },
            )

            // 壁纸
            InfoTile(
                label = "壁纸",
                value = wallpaper.ifBlank { "未设置壁纸" },
                primaryGlyph = "⌂",
                secondaryGlyph = "⟳",
                onPrimary = { onNotImplemented("壁纸设置") },
                onSecondary = { onNotImplemented("壁纸刷新") },
            )

            // 两列网格
            SettingRow(
                left = { SettingTile("播放设置") { onNotImplemented("播放设置") } },
                right = { SettingTile("弹幕设置") { onNotImplemented("弹幕设置") } },
            )
            SettingRow(
                left = { SettingTile("个性设置") { onNotImplemented("个性设置") } },
                right = { SettingTile("Proxy") { onNotImplemented("Proxy") } },
            )
            SettingRow(
                left = { SettingTile("备份", value = "手动") { onNotImplemented("备份") } },
                right = { SettingTile("恢复") { onNotImplemented("恢复") } },
            )
            SettingRow(
                left = { SettingTile("缓存", value = cacheSize) { onNotImplemented("缓存清理") } },
                right = { SettingTile("DoH", value = "系统") { onNotImplemented("DoH") } },
            )
            SettingRow(
                left = {
                    SettingTile("版本", value = BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")") {
                        onNotImplemented("版本")
                    }
                },
                right = { SettingTile("关于") { onNotImplemented("关于") } },
            )

            // 更新服务器（截图里没有，但 App 更新要靠它，放最后一行）
            InputTile(
                label = "更新服务器",
                value = serverText,
                onValueChange = { serverText = it },
                placeholder = "http://服务器地址:端口（可留空）",
                primaryGlyph = "✓",
                secondaryGlyph = "⟳",
                onPrimary = { onSaveServerUrl(serverText) },
                onSecondary = { onTestServer(serverText) },
            )

            if (status is LoadStatus.Error) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "配置加载失败：" + status.message,
                    fontSize = 13.sp,
                    color = TvBoxColors.Error,
                    maxLines = 3,
                )
            } else if (status is LoadStatus.Loading) {
                Spacer(Modifier.height(4.dp))
                Text(text = "正在加载配置…", fontSize = 13.sp, color = TvBoxColors.TextMuted)
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = "遥控器：方向键选择，OK 确认；按「返回」回首页",
                fontSize = 12.sp,
                color = TvBoxColors.TextMuted,
            )
        }
    }
}

@Composable
private fun SettingRow(left: @Composable () -> Unit, right: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.weight(1f)) { left() }
        Box(Modifier.weight(1f)) { right() }
    }
}

/** 纯展示磁贴：左边功能名，右边值。 */
@Composable
private fun SettingTile(
    label: String,
    value: String = "",
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    Row(
        modifier = Modifier
            .fillMaxWidth()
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
            .background(if (focused) TvBoxColors.SurfaceFocused else TvBoxColors.Surface, RoundedCornerShape(4.dp))
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) TvBoxColors.BorderFocused else TvBoxColors.Border,
                shape = RoundedCornerShape(4.dp),
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            color = TvBoxColors.TextPrimary,
            maxLines = 1,
        )
        if (value.isNotBlank()) {
            Spacer(Modifier.weight(1f))
            Text(
                text = value,
                fontSize = 14.sp,
                color = TvBoxColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 10.dp),
            )
        }
    }
}

/** 带输入框的磁贴（点播 / 更新服务器）。 */
@Composable
private fun InputTile(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    primaryGlyph: String,
    secondaryGlyph: String,
    onPrimary: () -> Unit,
    onSecondary: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(TvBoxColors.Surface, RoundedCornerShape(4.dp))
            .border(1.dp, TvBoxColors.Border, RoundedCornerShape(4.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            color = TvBoxColors.TextPrimary,
            modifier = Modifier.width(96.dp),
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .background(TvBoxColors.Background.copy(alpha = 0.55f), RoundedCornerShape(3.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            if (value.isEmpty()) {
                Text(text = placeholder, fontSize = 14.sp, color = TvBoxColors.TextMuted, maxLines = 1)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(color = TvBoxColors.TextPrimary, fontSize = 14.sp),
                cursorBrush = SolidColor(TvBoxColors.Accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.width(8.dp))
        GlyphButton(primaryGlyph, onPrimary)
        Spacer(Modifier.width(6.dp))
        GlyphButton(secondaryGlyph, onSecondary)
    }
}

/** 带两个小图标按钮的信息磁贴（直播 / 壁纸）。 */
@Composable
private fun InfoTile(
    label: String,
    value: String,
    primaryGlyph: String,
    secondaryGlyph: String,
    onPrimary: () -> Unit,
    onSecondary: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(TvBoxColors.Surface, RoundedCornerShape(4.dp))
            .border(1.dp, TvBoxColors.Border, RoundedCornerShape(4.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            color = TvBoxColors.TextPrimary,
            modifier = Modifier.width(96.dp),
        )
        Text(
            text = value,
            fontSize = 14.sp,
            color = TvBoxColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        GlyphButton(primaryGlyph, onPrimary)
        Spacer(Modifier.width(6.dp))
        GlyphButton(secondaryGlyph, onSecondary)
    }
}

/** 方形小按钮，只放一个字形。 */
@Composable
private fun GlyphButton(glyph: String, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    Box(
        modifier = Modifier
            .size(38.dp)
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
            .background(if (focused) TvBoxColors.SurfaceFocused else TvBoxColors.SurfaceSelected, RoundedCornerShape(3.dp))
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) TvBoxColors.BorderFocused else TvBoxColors.Border,
                shape = RoundedCornerShape(3.dp),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = glyph, fontSize = 16.sp, color = TvBoxColors.TextPrimary)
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
