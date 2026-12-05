package com.example.tvbox.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import com.example.tvbox.data.VodItem
import com.example.tvbox.net.splitUrlHeaders
import com.example.tvbox.ui.theme.TvBoxColors

/**
 * 海报卡片：封面 + 标题 + 角标。
 * 封面用 Coil 异步加载，失败/无图时退化成渐变块 + 片名首字，不会出现空黑块。
 */
@Composable
/**
 * 从 remarks 里取评分：只有「纯数字」或带「评分/豆瓣」字样的才算，
 * 避免把「更新至12集」「第3集」误判成评分。
 */
private fun ratingOf(remarks: String): String? {
    val text = remarks.trim()
    if (text.isEmpty()) return null
    val numeric = Regex("^\\d{1,2}(\\.\\d)?$").find(text)
    val labelled = Regex("(?:评分|豆瓣)\\s*[:：]?\\s*(\\d{1,2}(?:\\.\\d)?)").find(text)
    val raw = numeric?.value ?: labelled?.groupValues?.getOrNull(1) ?: return null
    val value = raw.toDoubleOrNull() ?: return null
    if (value <= 0 || value > 10) return null
    return String.format("%.1f", value)
}

@Composable
fun PosterCard(
    item: VodItem,
    requester: FocusRequester,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** 左上角站点角标（参考 App 是红底白字）。 */
    siteLabel: String? = null,
    /** 底部绿色「上次看到…」条。 */
    progressLabel: String? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val context = LocalContext.current

    // 蜘蛛站的海报串常带 @Referer=https://... 这类头，必须拆开单独透传，否则豆瓣图床直接 400
    val imageRequest = remember(item.pic) {
        val parsed = splitUrlHeaders(item.pic)
        ImageRequest.Builder(context)
            .data(parsed.url)
            .apply {
                if (parsed.headers.isNotEmpty()) {
                    val builder = NetworkHeaders.Builder()
                    parsed.headers.forEach { (name, value) -> builder.set(name, value) }
                    httpHeaders(builder.build())
                }
            }
            .build()
    }

    Box(
        modifier = modifier
            .focusRequester(requester)
            .focusable(interactionSource = interactionSource)
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown &&
                    (event.key == Key.DirectionCenter || event.key == Key.Enter)
                ) {
                    onClick()
                    true
                } else {
                    false
                }
            }
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .clip(RoundedCornerShape(12.dp))
            .aspectRatio(2f / 3f)
            .background(
                Brush.verticalGradient(
                    listOf(
                        if (focused) TvBoxColors.SurfaceFocused else TvBoxColors.Surface,
                        TvBoxColors.BackgroundElevated,
                    ),
                ),
                RoundedCornerShape(12.dp),
            )
            .then(
                if (focused) {
                    Modifier.border(2.dp, TvBoxColors.BorderFocused, RoundedCornerShape(12.dp))
                } else {
                    Modifier
                },
            ),
    ) {
        // 占位层：图片没加载出来时也能看到片名首字
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = item.name.take(1),
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                color = TvBoxColors.TextMuted,
            )
        }

        if (item.pic.isNotBlank()) {
            AsyncImage(
                model = imageRequest,
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // 底部：可选绿色「上次看到…」条 + 片名（参考 App 是深色实条，不是渐变）
        Column(modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            if (progressLabel != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1E6733))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = "上次看到" + progressLabel,
                        fontSize = 11.sp,
                        color = TvBoxColors.OnMedia,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            // 绿条：只有「评分」用它（更新推荐/分类里显示评分），没有评分就不显示绿条
            val rating = if (progressLabel == null) ratingOf(item.remarks) else null
            if (rating != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1E6733))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = "评分：" + rating,
                        fontSize = 11.sp,
                        color = TvBoxColors.OnMedia,
                        maxLines = 1,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xE61A1A1A))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                Column {
                    Text(
                        text = item.name,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                        // 叠在黑色渐变上，固定白色
                        color = TvBoxColors.OnMedia,
                        // 标题只占一行，超出省略（和念心TV 一致）
                    maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 16.sp,
                    )
                    // 不再显示「更新至 x 集」这类备注；评分已经放在上面绿条里
                }
            }
        }

        // 左上角站点角标（红底白字，和参考 App 一致）
        if (siteLabel != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .background(Color(0xFFE84332), RoundedCornerShape(3.dp))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            ) {
                Text(
                    text = siteLabel,
                    fontSize = 10.sp,
                    color = TvBoxColors.OnMedia,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // 右上角角标
        if (item.typeName.isNotBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .background(Color(0xCC000000), RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(text = item.typeName.take(4), fontSize = 10.sp, color = TvBoxColors.TextSecondary)
            }
        }
    }
}

/** 分类条：横向胶囊，可吸顶。 */
@Composable
fun CategoryBar(
    categories: List<com.example.tvbox.data.VodCategory>,
    selectedId: String,
    requesters: MutableMap<String, FocusRequester>,
    onSelect: (com.example.tvbox.data.VodCategory) -> Unit,
    onFocused: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    androidx.compose.foundation.lazy.LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp),
    ) {
        items(items = categories, key = { it.typeId }) { category ->
            TvChip(
                text = category.name,
                selected = category.typeId == selectedId,
                requester = requesters.getOrPut(category.typeId) { FocusRequester() },
                onClick = { onSelect(category) },
                onFocused = { onFocused(category.name) },
            )
        }
    }
}
