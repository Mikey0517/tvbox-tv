package com.example.tvbox.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.example.tvbox.ui.theme.TvBoxColors
import com.example.tvbox.ui.theme.TvBoxDimens

/**
 * 所有可交互组件的统一实现。
 *
 * 为什么不用 tv-material 的 Card(onClick)：
 * 它的源码里明确不使用 Modifier.clickable（为了 disabled 时仍可聚焦），
 * 于是手机/平板上用手指点它完全没反应。这里改成 clickable + focusable，
 * 触摸和遥控器（Enter/DPAD_CENTER）都能触发，焦点态由我们自己画。
 */
@Composable
fun TvChip(
    text: String,
    selected: Boolean,
    requester: FocusRequester,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onMoveDown: (() -> Unit)? = null,
    onFocused: () -> Unit = {},
    small: Boolean = false,
    radius: androidx.compose.ui.unit.Dp = if (small) 6.dp else TvBoxDimens.ChipRadius,
    /** 分类 chip 后面的漏斗图标（参考 App 的分类带下拉样式）。 */
    trailingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    LaunchedEffect(focused) {
        if (focused) onFocused()
    }

    Box(
        modifier = modifier
            .focusRequester(requester)
            .focusable(interactionSource = interactionSource)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) {
                    false
                } else {
                    when (event.key) {
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                            onClick()
                            true
                        }
                        Key.DirectionDown -> {
                            val target = onMoveDown
                            if (target != null) {
                                target()
                                true
                            } else {
                                false
                            }
                        }
                        // 不要吞掉 UP：详情页里 chip 上方还有预览播放器/线路，交给默认焦点搜索
                        else -> false
                    }
                }
            }
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .background(
                color = when {
                    focused -> TvBoxColors.SurfaceFocused
                    selected -> TvBoxColors.SurfaceSelected
                    else -> TvBoxColors.Surface
                },
                // 圆角一律听调用方的：首页分类 chip 传 24dp（胶囊），其余用各自的默认值。
                // 之前这里对「没图标的 chip」硬编码 6dp，导致首页分类条看起来是方的。
                shape = RoundedCornerShape(radius),
            )
            .then(
                if (focused) Modifier.border(2.dp, TvBoxColors.BorderFocused, RoundedCornerShape(radius)) else Modifier,
            )
            .padding(
                horizontal = if (small) 14.dp else 22.dp,
                vertical = if (small) 8.dp else 12.dp,
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
        Text(
            text = text,
            fontSize = if (small) 14.sp else 17.sp,
            fontWeight = if (selected || focused) FontWeight.SemiBold else FontWeight.Normal,
            color = when {
                focused -> TvBoxColors.TextPrimary
                selected -> TvBoxColors.Accent
                else -> TvBoxColors.TextSecondary
            },
        )
        if (trailingIcon != null) {
            androidx.tv.material3.Icon(
                imageVector = trailingIcon,
                contentDescription = null,
                tint = when {
                    focused -> TvBoxColors.TextPrimary
                    selected -> TvBoxColors.Accent
                    else -> TvBoxColors.TextSecondary
                },
                modifier = Modifier.size(16.dp),
            )
        }
        }
    }
}

/** 站点/影片/频道统一用的卡片：左侧色块角标 + 标题 + 副标题。 */
@Composable
fun TvItemCard(
    title: String,
    subtitle: String,
    badge: String,
    requester: FocusRequester,
    isFirstInList: Boolean,
    onClick: () -> Unit,
    onFocused: () -> Unit,
    modifier: Modifier = Modifier,
    onMoveUp: (() -> Unit)? = null,
    badgeColor: Color = TvBoxColors.Accent,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    LaunchedEffect(focused) {
        if (focused) onFocused()
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(requester)
            .focusable(interactionSource = interactionSource)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) {
                    false
                } else if (event.key == Key.DirectionCenter || event.key == Key.Enter ||
                    event.key == Key.NumPadEnter
                ) {
                    onClick()
                    true
                } else if (event.key == Key.DirectionUp && isFirstInList && onMoveUp != null) {
                    onMoveUp()
                    true
                } else {
                    false
                }
            }
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .background(
                color = if (focused) TvBoxColors.SurfaceFocused else TvBoxColors.Surface,
                shape = RoundedCornerShape(TvBoxDimens.CardRadius),
            )
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) TvBoxColors.BorderFocused else TvBoxColors.Border,
                shape = RoundedCornerShape(TvBoxDimens.CardRadius),
            )
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(width = 96.dp, height = 48.dp)
                .background(badgeColor.copy(alpha = 0.16f), RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = badge,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = badgeColor,
                maxLines = 1,
            )
        }

        Spacer(Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium,
                color = TvBoxColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = subtitle,
                fontSize = 14.sp,
                color = TvBoxColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (focused) {
            Text(text = "▶", fontSize = 16.sp, color = TvBoxColors.Accent)
        }
    }
}

/** 底部按键提示条，降低"这个界面该怎么操作"的学习成本。 */
@Composable
fun TvHintBar(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(TvBoxColors.BackgroundElevated, RoundedCornerShape(10.dp))
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(text = text, fontSize = 13.sp, color = TvBoxColors.TextMuted, maxLines = 1)
    }
}

/** 状态提示（加载/错误/空），带一点留白，避免贴着边缘。 */
@Composable
fun TvStateMessage(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = TvBoxColors.TextSecondary,
) {
    Box(
        modifier = modifier.fillMaxWidth().padding(vertical = 60.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, fontSize = 18.sp, color = color, maxLines = 4)
    }
}

/** 顶部标题栏：左侧标题 + 右侧状态/操作。 */
@Composable
fun TvTopBar(
    title: String,
    subtitle: String,
    status: String,
    modifier: Modifier = Modifier,
    statusColor: Color = TvBoxColors.TextMuted,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = title,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            color = TvBoxColors.TextPrimary,
        )
        if (subtitle.isNotBlank()) {
            Text(text = subtitle, fontSize = 14.sp, color = TvBoxColors.TextMuted)
        }
        Spacer(Modifier.weight(1f))
        if (status.isNotBlank()) {
            Text(
                text = status,
                fontSize = 13.sp,
                color = statusColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailing?.invoke()
    }
}
/**
 * 通用磁贴：底色 + 圆角 + 可选点击/聚焦描边。
 *
 * 设置页那一组「大框框 + 右侧小图标框框」都是它；
 * 其它页面要同款卡片（站点列表、直播分组、弹窗行）也直接复用，
 * 免得每个页面各写一套 focusable/clickable/边框。
 *
 * 传了 [onClick] 才可聚焦可点；不传就是纯展示容器（比如里面放输入框那种）。
 */
@Composable
fun TvTile(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    requester: FocusRequester? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp),
    contentAlignment: Alignment = Alignment.CenterStart,
    /** 圆角：默认 6dp 的方块感；首页工具栏按钮 8dp，分类 chip 用 24dp 的胶囊。 */
    radius: androidx.compose.ui.unit.Dp = 6.dp,
    /** 底色：默认用主题 Surface；搜索页按键/胶囊传念心TV 的 #505050。 */
    background: androidx.compose.ui.graphics.Color = TvBoxColors.Surface,
    content: @Composable BoxScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(radius)

    val base = modifier
        .background(if (focused) TvBoxColors.SurfaceFocused else background, shape)
        .then(
            if (focused) Modifier.border(2.dp, TvBoxColors.BorderFocused, shape) else Modifier,
        )

    val interactive = if (onClick == null) {
        base
    } else {
        base
            .let { if (requester != null) it.focusRequester(requester) else it }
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
    }

    Box(
        modifier = interactive.padding(contentPadding),
        contentAlignment = contentAlignment,
        content = content,
    )
}
