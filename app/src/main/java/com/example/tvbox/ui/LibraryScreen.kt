package com.example.tvbox.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.example.tvbox.data.FavoriteItem
import com.example.tvbox.data.VodItem
import com.example.tvbox.data.WatchRecord
import com.example.tvbox.ui.theme.TvBoxColors
import com.example.tvbox.ui.theme.TvBoxDimens

/**
 * 收藏页 / 历史页：同一个网格布局，数据源不同。
 * 卡片沿用 [PosterCard]，左上角站点角标、历史页多一条绿色「上次看到…」。
 */
@Composable
fun LibraryScreen(
    title: String,
    emptyText: String,
    cards: List<LibraryCard>,
    onOpen: (LibraryCard) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    val gridState = rememberLazyGridState()
    val firstRequester = remember { FocusRequester() }
    val requesters = remember { mutableMapOf<String, FocusRequester>() }

    LaunchedEffect(cards.size) {
        if (cards.isNotEmpty()) requestFocusWhenReady(firstRequester)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TvBoxColors.Background)
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Vertical))
            .padding(horizontal = TvBoxDimens.ScreenPadding, vertical = 12.dp),
    ) {
        Text(
            text = title,
            fontSize = 20.sp,
            color = TvBoxColors.TextPrimary,
            modifier = Modifier.padding(bottom = 10.dp),
        )
        if (cards.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                Text(text = emptyText, fontSize = 15.sp, color = TvBoxColors.TextMuted)
            }
            return@Column
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(6),
            state = gridState,
            contentPadding = PaddingValues(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(items = cards, key = { it.key }) { card ->
                PosterCard(
                    item = card.item,
                    requester = requesters.getOrPut(card.key) {
                        if (cards.firstOrNull()?.key == card.key) firstRequester else FocusRequester()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    siteLabel = card.siteLabel,
                    progressLabel = card.progressLabel,
                    onClick = { onOpen(card) },
                )
            }
        }
    }
}

/** 网格里的一张卡（收藏/历史共用）。 */
data class LibraryCard(
    val key: String,
    val item: VodItem,
    val siteKey: String,
    val vodId: String,
    val siteLabel: String?,
    val progressLabel: String?,
)

fun FavoriteItem.toLibraryCard(siteNames: Map<String, String>): LibraryCard = LibraryCard(
    key = "fav-" + siteKey + "-" + vodId,
    item = VodItem(
        id = vodId,
        name = name,
        pic = pic,
        remarks = remarks,
        year = "",
        area = "",
        typeName = typeName,
    ),
    siteKey = siteKey,
    vodId = vodId,
    siteLabel = siteNames[siteKey] ?: siteKey,
    progressLabel = null,
)

fun WatchRecord.toLibraryCard(siteNames: Map<String, String>): LibraryCard = LibraryCard(
    key = "his-" + siteKey + "-" + vodId,
    item = VodItem(
        id = vodId,
        name = name,
        pic = pic,
        remarks = episode,
        year = "",
        area = "",
        typeName = "",
    ),
    siteKey = siteKey,
    vodId = vodId,
    siteLabel = siteNames[siteKey],
    progressLabel = episode.substringAfterLast("·").trim().ifBlank { episode },
)
