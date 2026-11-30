package com.example.tvbox.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import com.example.tvbox.data.VodItem
import com.example.tvbox.ui.theme.TvBoxColors
import com.example.tvbox.ui.theme.TvBoxDimens

/** 站点内容列表（type 0/1 直连或 spider 的 homeContent）。 */
@Composable
fun SiteScreen(
    siteName: String,
    status: LoadStatus,
    items: List<VodItem>,
    onSelect: (VodItem) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    var statusText by remember { mutableStateOf("返回键回首页 · OK/点击 打开详情") }
    val listState = rememberLazyListState()
    val requesters = remember { mutableMapOf<String, FocusRequester>() }
    val firstRequester = remember { FocusRequester() }
    fun requesterFor(id: String): FocusRequester = requesters.getOrPut(id) { FocusRequester() }

    LaunchedEffect(items) { if (items.isNotEmpty()) requestFocusWhenReady(firstRequester) }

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
                title = siteName,
                subtitle = if (items.isNotEmpty()) items.size.toString() + " 条内容" else "",
                status = when (status) {
                    is LoadStatus.Loading -> "加载中…"
                    is LoadStatus.Error -> "加载失败"
                    else -> statusText
                },
                statusColor = if (status is LoadStatus.Error) TvBoxColors.Error else TvBoxColors.TextMuted,
            )

            Spacer(Modifier.height(12.dp))

            when {
                status is LoadStatus.Loading -> TvStateMessage("正在拉取站点内容…", Modifier.weight(1f))
                status is LoadStatus.Error -> TvStateMessage(status.message, Modifier.weight(1f), TvBoxColors.Error)
                items.isEmpty() -> TvStateMessage("这个站点没有返回内容", Modifier.weight(1f))
                else -> LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                ) {
                    items(items = items, key = { it.id }) { item ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                            TvItemCard(
                                title = item.name,
                                subtitle = listOf(item.year, item.area, item.typeName)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" · "),
                                badge = item.remarks.ifBlank { "VOD" }.take(8),
                                requester = if (item == items.first()) firstRequester else requesterFor(item.id),
                                isFirstInList = item == items.first(),
                                onClick = { onSelect(item) },
                                onFocused = { statusText = item.name },
                                onMoveUp = null,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            TvHintBar(
                text = if (status is LoadStatus.Error) "加载失败：检查网络或换一个站点（返回键回首页）" else statusText,
            )
        }
    }
}
