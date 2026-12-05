package com.example.tvbox.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.example.tvbox.data.TvBoxLive
import com.example.tvbox.data.TvBoxSite
import com.example.tvbox.data.VodItem
import com.example.tvbox.ui.theme.TvBoxColors

/** 弹窗里的一行：只有标题（不加副标题，避免文字噪音）。 */
@Composable
private fun PickerRow(
    text: String,
    selected: Boolean,
    requester: FocusRequester,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    Row(
        modifier = Modifier
            .fillMaxWidth()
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
            .background(
                when {
                    focused -> Color(0xFF383B45)
                    selected -> TvBoxColors.SurfaceSelected
                    else -> Color.Transparent
                },
                RoundedCornerShape(6.dp),
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            fontSize = 15.sp,
            fontWeight = if (selected || focused) FontWeight.SemiBold else FontWeight.Normal,
            color = when {
                focused -> TvBoxColors.TextPrimary
                selected -> TvBoxColors.Accent
                else -> TvBoxColors.TextSecondary
            },
            maxLines = 1,
        )
    }
}

/** 站点切换：一个窄弹窗 + 一串名字。 */
@Composable
fun SpiderPickerOverlay(
    sites: List<TvBoxSite>,
    currentKey: String,
    onPick: (TvBoxSite) -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler { onDismiss() }

    val requesters = remember { mutableMapOf<String, FocusRequester>() }
    val currentRequester = remember { FocusRequester() }

    LaunchedEffect(currentKey) { requestFocusWhenReady(currentRequester) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xE6000000))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.Center,
    ) {
        LazyColumn(
            modifier = Modifier
                .width(380.dp)
                .fillMaxHeight(0.8f)
                .background(TvBoxColors.Surface, RoundedCornerShape(14.dp))
                .padding(vertical = 8.dp, horizontal = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            // 注意：不要用 site.key 做 LazyColumn 的 key——配置里出现重复 key 时
            // Compose 会直接抛 "Key was already used"，表现就是站点选择弹窗一片空白。
            itemsIndexed(items = sites.distinctBy { it.key }) { index, site ->
                val isCurrent = site.key == currentKey
                PickerRow(
                    text = site.name,
                    selected = isCurrent,
                    requester = if (isCurrent) currentRequester
                    else requesters.getOrPut(site.key) { FocusRequester() },
                    onClick = { onPick(site) },
                )
            }
        }
    }
}

/** 直播源选择：同样是极简列表。 */
@Composable
fun LivePickerOverlay(
    lives: List<TvBoxLive>,
    currentIndex: Int,
    onPick: (TvBoxLive, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler { onDismiss() }

    val firstRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusWhenReady(firstRequester) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xE6000000))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.Center,
    ) {
        LazyColumn(
            modifier = Modifier
                .width(380.dp)
                .fillMaxHeight(0.8f)
                .background(TvBoxColors.Surface, RoundedCornerShape(14.dp))
                .padding(vertical = 8.dp, horizontal = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(items = lives, key = { it.name + it.url }) { live ->
                val index = lives.indexOf(live)
                PickerRow(
                    text = live.name,
                    selected = index == currentIndex,
                    requester = if (index == 0) firstRequester else remember { FocusRequester() },
                    onClick = { onPick(live, index) },
                )
            }
        }
    }
}

/** 搜索：输入框 + 结果列表。 */
@Composable
fun SearchOverlay(
    query: String,
    status: LoadStatus,
    results: List<VodItem>,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onPick: (VodItem) -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler { onDismiss() }

    val fieldRequester = remember { FocusRequester() }
    val searchRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusWhenReady(fieldRequester) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xE6000000))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .width(760.dp)
                .height(620.dp)
                .background(TvBoxColors.Surface, RoundedCornerShape(14.dp))
                .padding(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(TvBoxColors.BackgroundElevated, RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    androidx.compose.foundation.text.BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(
                            color = TvBoxColors.TextPrimary,
                            fontSize = 16.sp,
                        ),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(TvBoxColors.Accent),
                        modifier = Modifier.fillMaxWidth().focusRequester(fieldRequester),
                    )
                }
                TvChip(text = "搜索", selected = true, requester = searchRequester, onClick = onSubmit, small = true)
            }

            Spacer(Modifier.height(12.dp))

            when {
                status is LoadStatus.Loading -> TvStateMessage("…")
                status is LoadStatus.Error -> TvStateMessage(status.message, color = TvBoxColors.Error)
                results.isEmpty() -> Unit
                else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(items = results, key = { it.id }) { item ->
                        PickerRow(
                            text = item.name,
                            selected = false,
                            requester = remember { FocusRequester() },
                            onClick = { onPick(item) },
                        )
                    }
                }
            }
        }
    }
}
/** 完整简介弹窗：和站点选择弹窗同一套外观（窄、圆角、点遮罩关闭）。 */
@Composable
fun SynopsisOverlay(
    title: String,
    content: String,
    onDismiss: () -> Unit,
) {
    BackHandler { onDismiss() }

    val requester = remember { FocusRequester() }
    val scrimSource = remember { MutableInteractionSource() }
    val innerSource = remember { MutableInteractionSource() }

    LaunchedEffect(Unit) { requestFocusWhenReady(requester) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xE6000000))
            .clickable(interactionSource = scrimSource, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .width(380.dp)
                .fillMaxHeight(0.8f)
                .background(TvBoxColors.Surface, RoundedCornerShape(14.dp))
                .focusRequester(requester)
                .focusable()
                .onPreviewKeyEvent { event ->
                    val confirm = event.type == KeyEventType.KeyDown &&
                        (event.key == Key.DirectionCenter || event.key == Key.Enter ||
                            event.key == Key.NumPadEnter || event.key == Key.Back)
                    if (confirm) {
                        onDismiss()
                        true
                    } else {
                        false
                    }
                }
                // 吃掉弹窗内部的点击，避免点文字时把弹窗关掉
                .clickable(interactionSource = innerSource, indication = null) {}
                .padding(20.dp),
        ) {
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = TvBoxColors.TextPrimary,
                maxLines = 1,
            )
            Spacer(Modifier.height(10.dp))
            Box(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Text(
                    text = content,
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    color = TvBoxColors.TextSecondary,
                )
            }
        }
    }
}

/** 推送：粘贴一个配置地址直接应用（等价于在设置里改点播地址并重新加载）。 */
@Composable
fun PushOverlay(
    onApply: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler { onDismiss() }

    var text by remember { mutableStateOf("") }
    val fieldRequester = remember { FocusRequester() }
    val scrimSource = remember { MutableInteractionSource() }
    val innerSource = remember { MutableInteractionSource() }

    LaunchedEffect(Unit) { requestFocusWhenReady(fieldRequester) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x99000000))
            .clickable(interactionSource = scrimSource, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .width(760.dp)
                .background(TvBoxColors.Surface, RoundedCornerShape(6.dp))
                .clickable(interactionSource = innerSource, indication = null) {}
                .padding(20.dp),
        ) {
            Text(text = "推送配置", fontSize = 16.sp, color = TvBoxColors.TextPrimary)
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TvBoxColors.BackgroundElevated, RoundedCornerShape(4.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                if (text.isEmpty()) {
                    Text(text = "粘贴配置 JSON 地址", fontSize = 14.sp, color = TvBoxColors.TextMuted)
                }
                androidx.compose.foundation.text.BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(
                        color = TvBoxColors.TextPrimary,
                        fontSize = 14.sp,
                    ),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(TvBoxColors.Accent),
                    modifier = Modifier.fillMaxWidth().focusRequester(fieldRequester),
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TvChip(
                    text = "应用",
                    selected = true,
                    requester = remember { FocusRequester() },
                    small = true,
                    onClick = { if (text.isNotBlank()) onApply(text.trim()) },
                )
                TvChip(
                    text = "取消",
                    selected = false,
                    requester = remember { FocusRequester() },
                    small = true,
                    onClick = onDismiss,
                )
            }
        }
    }
}
