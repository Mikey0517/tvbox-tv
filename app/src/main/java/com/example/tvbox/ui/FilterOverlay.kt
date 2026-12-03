package com.example.tvbox.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.example.tvbox.data.FilterGroup
import com.example.tvbox.ui.theme.TvBoxColors

/**
 * 分类筛选面板（对齐参考 App 的「漏斗」）。
 *
 * 数据来自站点配置里的 filter：typeId -> [年代/地区/类型 …]，
 * 选中后按维度 key 作为请求参数下发（CMS 拼 query，spider 传 categoryContent 的 extend）。
 */
@Composable
fun FilterOverlay(
    title: String,
    groups: List<FilterGroup>,
    initial: Map<String, String>,
    onApply: (Map<String, String>) -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler { onDismiss() }

    var selected by remember { mutableStateOf(initial) }
    val firstRequester = remember { FocusRequester() }
    val resetRequester = remember { FocusRequester() }
    val cancelRequester = remember { FocusRequester() }
    val applyRequester = remember { FocusRequester() }
    val chipRequesters = remember { mutableMapOf<String, FocusRequester>() }
    LaunchedEffect(Unit) { requestFocusWhenReady(firstRequester) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xCC000000))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .background(TvBoxColors.Surface, RoundedCornerShape(14.dp))
                // 吃掉点击，别让点面板内部也关掉
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "筛选 · " + title,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = TvBoxColors.TextPrimary,
            )

            groups.forEachIndexed { groupIndex, group ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = group.name,
                        fontSize = 14.sp,
                        color = TvBoxColors.TextMuted,
                        modifier = Modifier.width(76.dp),
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item(key = group.key + "/all") {
                            TvChip(
                                text = "全部",
                                selected = selected[group.key].isNullOrBlank(),
                                requester = if (groupIndex == 0) {
                                    firstRequester
                                } else {
                                    chipRequesters.getOrPut(group.key + "/all") { FocusRequester() }
                                },
                                radius = 24.dp,
                                small = true,
                                onClick = { selected = selected - group.key },
                            )
                        }
                        items(group.values, key = { group.key + "/" + it.value }) { value ->
                            TvChip(
                                text = value.name,
                                selected = selected[group.key] == value.value,
                                requester = chipRequesters.getOrPut(group.key + "/" + value.value) {
                                    FocusRequester()
                                },
                                radius = 24.dp,
                                small = true,
                                onClick = { selected = selected + (group.key to value.value) },
                            )
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvChip(
                    text = "重置",
                    selected = false,
                    requester = resetRequester,
                    radius = 24.dp,
                    small = true,
                    onClick = { selected = emptyMap<String, String>() },
                )
                TvChip(
                    text = "取消",
                    selected = false,
                    requester = cancelRequester,
                    radius = 24.dp,
                    small = true,
                    onClick = onDismiss,
                )
                TvChip(
                    text = "确定",
                    selected = true,
                    requester = applyRequester,
                    radius = 24.dp,
                    small = true,
                    onClick = { onApply(selected) },
                )
            }
        }
    }
}
