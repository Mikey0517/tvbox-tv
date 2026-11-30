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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.example.tvbox.data.TvBoxLive
import com.example.tvbox.data.TvBoxSite
import com.example.tvbox.data.typeLabel
import com.example.tvbox.ui.theme.TvBoxColors

/** 半透明遮罩容器，所有弹窗共用。 */
@Composable
private fun OverlayScaffold(
    title: String,
    subtitle: String,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    androidx.activity.compose.BackHandler { onDismiss() }
    Box(
        modifier = Modifier.fillMaxSize().background(Color(0xE6000000)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.72f)
                .background(TvBoxColors.Surface, RoundedCornerShape(16.dp))
                .padding(24.dp),
        ) {
            Text(text = title, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TvBoxColors.TextPrimary)
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(text = subtitle, fontSize = 13.sp, color = TvBoxColors.TextMuted)
            }
            Spacer(Modifier.height(16.dp))
            content()
        }
    }
}

/** 站点（spider）切换弹窗。 */
@Composable
fun SpiderPickerOverlay(
    sites: List<TvBoxSite>,
    currentKey: String,
    onPick: (TvBoxSite) -> Unit,
    onDismiss: () -> Unit,
) {
    OverlayScaffold(
        title = "切换站点",
        subtitle = sites.size.toString() + " 个站点，只列 type 3（Spider）与直连接口",
        onDismiss = onDismiss,
    ) {
        val firstRequester = remember { FocusRequester() }
        LaunchedEffect(Unit) { requestFocusWhenReady(firstRequester) }

        LazyColumn(
            modifier = Modifier.fillMaxWidth().height(520.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(items = sites, key = { it.key }) { site ->
                TvItemCard(
                    title = site.name,
                    subtitle = site.api.ifBlank { site.key },
                    badge = site.typeLabel(),
                    requester = if (site == sites.first()) firstRequester
                    else remember { FocusRequester() },
                    isFirstInList = site == sites.first(),
                    badgeColor = if (site.key == currentKey) TvBoxColors.Warning else TvBoxColors.Accent,
                    onClick = { onPick(site) },
                    onFocused = { },
                )
            }
        }
    }
}

/** 直播源选择弹窗。 */
@Composable
fun LivePickerOverlay(
    lives: List<TvBoxLive>,
    onPick: (TvBoxLive, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    OverlayScaffold(
        title = "选择直播源",
        subtitle = lives.size.toString() + " 路直播源",
        onDismiss = onDismiss,
    ) {
        val firstRequester = remember { FocusRequester() }
        LaunchedEffect(Unit) { requestFocusWhenReady(firstRequester) }

        LazyColumn(
            modifier = Modifier.fillMaxWidth().height(480.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(items = lives, key = { it.name + it.url }) { live ->
                val index = lives.indexOf(live)
                TvItemCard(
                    title = live.name,
                    subtitle = live.url,
                    badge = if (live.api.isNotBlank()) "API" else "HLS",
                    requester = if (index == 0) firstRequester else remember { FocusRequester() },
                    isFirstInList = index == 0,
                    badgeColor = TvBoxColors.Warning,
                    onClick = { onPick(live, index) },
                    onFocused = { },
                )
            }
        }
    }
}

/** 搜索弹窗：输入关键词，结果直接点开详情。 */
@Composable
fun SearchOverlay(
    spiderName: String,
    query: String,
    status: LoadStatus,
    results: List<com.example.tvbox.data.VodItem>,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onPick: (com.example.tvbox.data.VodItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val fieldRequester = remember { FocusRequester() }
    val searchRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusWhenReady(fieldRequester) }

    OverlayScaffold(
        title = "搜索 · " + spiderName,
        subtitle = "输入片名后点「搜索」，结果点一下进详情",
        onDismiss = onDismiss,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .background(TvBoxColors.BackgroundElevated, RoundedCornerShape(10.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                androidx.compose.foundation.text.BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(
                        color = TvBoxColors.TextPrimary,
                        fontSize = 17.sp,
                    ),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(TvBoxColors.Accent),
                    modifier = Modifier.fillMaxWidth().focusRequester(fieldRequester),
                )
            }
            TvChip(
                text = "搜索",
                selected = true,
                requester = searchRequester,
                onClick = onSubmit,
            )
        }

        Spacer(Modifier.height(14.dp))

        when {
            status is LoadStatus.Loading -> TvStateMessage("搜索中…")
            status is LoadStatus.Error -> TvStateMessage(status.message, color = TvBoxColors.Error)
            results.isEmpty() -> TvStateMessage("没有结果，换个关键词试试")
            else -> LazyColumn(
                modifier = Modifier.fillMaxWidth().height(380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(items = results, key = { it.id }) { item ->
                    TvItemCard(
                        title = item.name,
                        subtitle = listOf(item.year, item.typeName).filter { it.isNotBlank() }.joinToString(" · "),
                        badge = item.remarks.ifBlank { "VOD" }.take(8),
                        requester = remember { FocusRequester() },
                        isFirstInList = false,
                        onClick = { onPick(item) },
                        onFocused = { },
                    )
                }
            }
        }
    }
}
