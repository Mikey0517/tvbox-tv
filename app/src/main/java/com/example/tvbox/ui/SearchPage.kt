package com.example.tvbox.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.tvbox.data.VodItem
import com.example.tvbox.ui.theme.TvBoxColors

/**
 * 搜索页（对齐念心TV）：
 *   左：搜索历史   中：输入框 + 自绘键盘（A-Z / 0-9）   右：热搜（有结果时切到结果列表）
 * 不用系统输入法：电视遥控器上一个格子一个格子点才是正常操作。
 */
@Composable
fun SearchPage(
    query: String,
    status: LoadStatus,
    results: List<VodItem>,
    hotWords: List<String>,
    history: List<String>,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onPick: (VodItem) -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler { onDismiss() }

    var caret by remember { mutableIntStateOf(query.length) }
    var digits by remember { mutableStateOf(false) }
    val firstKeyRequester = remember { FocusRequester() }
    val submitRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusWhenReady(submitRequester) }

    fun insert(ch: String) {
        val pos = caret.coerceIn(0, query.length)
        val next = query.substring(0, pos) + ch + query.substring(pos)
        onQueryChange(next)
        caret = pos + ch.length
    }

    fun backspace() {
        if (caret <= 0 || query.isEmpty()) return
        val pos = caret.coerceIn(0, query.length)
        onQueryChange(query.substring(0, pos - 1) + query.substring(pos))
        caret = pos - 1
    }

    Box(Modifier.fillMaxSize().background(Color(0xF20B0D10))) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // ---------- 左：历史 ----------
            Column(Modifier.width(260.dp).fillMaxHeight()) {
                Text("历史", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = TvBoxColors.TextPrimary)
                LazyColumn(
                    modifier = Modifier.padding(top = 12.dp).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(history, key = { "h-" + it }) { word ->
                        KeyTile(text = word, wide = true) {
                            onQueryChange(word)
                            caret = word.length
                        }
                    }
                }
            }

            // ---------- 中：输入 + 键盘 ----------
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("🔍", fontSize = 20.sp, color = TvBoxColors.TextSecondary)
                    val shown = if (query.isBlank()) {
                        "关键字…"
                    } else {
                        query.substring(0, caret.coerceIn(0, query.length)) + "|" +
                            query.substring(caret.coerceIn(0, query.length))
                    }
                    Text(
                        text = shown,
                        fontSize = 22.sp,
                        color = if (query.isBlank()) TvBoxColors.TextMuted else TvBoxColors.TextPrimary,
                    )
                }

                // 功能键：字母/数字、左移、右移、退格、搜索
                Row(
                    modifier = Modifier.padding(top = 12.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    KeyTile(text = if (digits) "ABC" else "123", square = true) { digits = !digits }
                    KeyTile(text = "←", square = true) { caret = (caret - 1).coerceAtLeast(0) }
                    KeyTile(text = "→", square = true) { caret = (caret + 1).coerceAtMost(query.length) }
                    KeyTile(text = "⌫", square = true) { backspace() }
                    KeyTile(text = "清空", square = true) {
                        onQueryChange("")
                        caret = 0
                    }
                    KeyTile(text = "搜索", square = true, requester = submitRequester) {
                        if (query.isNotBlank()) onSubmit()
                    }
                }

                // 键盘：6 列
                val keys = if (digits) ('0'..'9').map { it.toString() }
                else ('A'..'Z').map { it.toString() }
                val rows = keys.chunked(6)
                Column(Modifier.padding(top = 12.dp)) {
                    rows.forEachIndexed { rowIndex, row ->
                        Row(
                            modifier = Modifier.padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            row.forEach { ch ->
                                KeyTile(
                                    text = ch,
                                    square = true,
                                    requester = if (rowIndex == 0) firstKeyRequester else null,
                                ) { insert(ch) }
                            }
                        }
                    }
                }
            }

            // ---------- 右：热搜 / 结果 ----------
            Column(Modifier.width(360.dp).fillMaxHeight()) {
                Text(
                    text = if (results.isEmpty()) "热搜" else "结果 " + results.size,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TvBoxColors.TextPrimary,
                )
                if (status is LoadStatus.Error) {
                    Text(
                        text = status.message,
                        fontSize = 13.sp,
                        color = TvBoxColors.Error,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                LazyColumn(
                    modifier = Modifier.padding(top = 12.dp).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (results.isEmpty()) {
                        items(hotWords, key = { "hot-" + it }) { word ->
                            KeyTile(text = word, wide = true) {
                                onQueryChange(word)
                                caret = word.length
                                onSubmit()
                            }
                        }
                    } else {
                        items(results, key = { it.id }) { item ->
                            KeyTile(text = item.name, wide = true) { onPick(item) }
                        }
                    }
                }
            }
        }
    }
}

/** 搜索页里的小格子：键盘按键 / 历史 / 热搜 / 结果都用它。 */
@Composable
private fun KeyTile(
    text: String,
    square: Boolean = false,
    wide: Boolean = false,
    requester: FocusRequester? = null,
    onClick: () -> Unit,
) {
    val modifier = when {
        square -> Modifier.size(width = 76.dp, height = 56.dp)
        else -> Modifier.fillMaxWidth()
    }
    TvTile(
        modifier = modifier,
        onClick = onClick,
        requester = requester,
        radius = 10.dp,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
        contentAlignment = if (square) Alignment.Center else Alignment.CenterStart,
    ) {
        Text(
            text = text,
            fontSize = if (square) 18.sp else 15.sp,
            color = TvBoxColors.TextPrimary,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
    }
}
