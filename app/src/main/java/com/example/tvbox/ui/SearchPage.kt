package com.example.tvbox.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.height
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.example.tvbox.data.VodItem
import com.example.tvbox.ui.theme.TvBoxColors
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Search

/**
 * 搜索页（对齐念心TV）：
 *   左：搜索历史   中：输入框 + 功能键 + 6 列键盘   右：热搜 / 结果
 * 配色照念心TV 取的真实值：页面 #646464、按键/chip #505050。
 */
private val PageBg = Color(0xFF646464)
private val TileBg = Color(0xFF505050)

// A–Z 与 0–9 的排布照截图：S-W 是 5 个，后面的数字接在 XYZ 那一行
/** 念心TV 的键盘：A…Z、0…9 连续排，每行 6 个；第一行只有 5 个（A–E）。 */
private val KEY_CHARS = (('A'..'Z') + ('0'..'9')).map { it.toString() }

/** 字母区第一格固定是「⌨」键盘切换键（念心TV 就是这样），后面 A B C D E。 */
/** 念心TV 的第二套键盘：五笔字根。按键就是普通输入（和字母一样往搜索框塞字符），不做组字。 */
private val WUBI_ROWS = listOf(
    listOf("⌨", "幺", "攵", "门", "匚", "刂"),
    listOf("土", "艹", "力", "牜", "马", "厂"),
    listOf("卜", "忄", "丁", "丗", "亻", "尸"),
    listOf("口", "阝", "女", "厶", "丨", "彳"),
    listOf("山", "又", "纟", "巳", "廿", "廾"),
    listOf("乚", "幺", "叉", "弓", "匕", "尢"),
    listOf("乚", "儿", "0", "1", "2", "3"),
    listOf("4", "5", "6", "7", "8", "9"),
)

private fun keyRows(digits: Boolean): List<List<String>> {
    val rows = ArrayList<List<String>>()
    if (digits) {
        // 五笔字根键盘（和念心TV 一样：点了只是普通输入）
        return WUBI_ROWS
    }
    // 念心TV：字母区第一格是「⌨」键盘切换键，后面才是 A B C D E
    rows.add(listOf("⌨") + KEY_CHARS.take(5))
    var i = 5
    while (i < KEY_CHARS.size) {
        rows.add(KEY_CHARS.subList(i, minOf(i + 6, KEY_CHARS.size)))
        i += 6
    }
    return rows
}

@Composable
fun SearchPage(
    query: String,
    status: LoadStatus,
    results: List<VodItem>,
    hotWords: List<String>,
    history: List<String>,
    onQueryChange: (String) -> Unit,
    /** 参数就是「这次要搜的词」：点热搜/建议时 query 还没重组，拿 state 会拿到旧值 */
    onSubmit: (String) -> Unit,
    onPick: (VodItem) -> Unit,
    onDismiss: () -> Unit,
    /** 功能键里那个二维码：点了弹扫码推送，和设置页点播一致 */
    onScan: () -> Unit = {},
    /** 当前站点名，搜索结果页的站点角标/筛选 chip 用 */
    siteName: String = "",
    /** 从结果页返回搜索输入页 */
    onBackToSearch: () -> Unit = {},
    /** 每条结果属于哪个站点（key = 站点名|vodId） */
    resultSites: Map<String, String> = emptyMap(),
    /** 后端片名清单 + 拼音首字母：输入 MHLS 直接补出「猫和老鼠」 */
    nameIndex: List<Pair<String, String>> = emptyList(),
) {
    // 一点搜索就切到「结果页」：标题 + 站点 chip + 海报网格（对齐念心TV）。
    // 加载中先给骨架占位，不然点了词条还停在输入页，看着像没反应。
    val loading = status is LoadStatus.Loading
    // 搜不到也要停在结果页（显示空状态），别弹回输入页
    if (loading || results.isNotEmpty() || status is LoadStatus.Error) {
        SearchResultsPage(query, siteName, results, resultSites, loading, onPick, onBackToSearch)
        return
    }
    BackHandler { onDismiss() }
    // ▦ 是「切换键盘」：念心TV 点了之后第一行前面会多出一个 ⌨ 键
    // false=字母键盘，true=五笔字根键盘（念心TV 的第二套）
    var digits by remember { mutableStateOf(false) }

    var caret by remember { mutableIntStateOf(query.length) }
    // false=显示态（聚焦不弹键盘）；true=编辑态（弹系统键盘）
    var editing by remember { mutableStateOf(false) }
    val editRequester = remember { FocusRequester() }
    val submitRequester = remember { FocusRequester() }
    val backRequester = remember { FocusRequester() }
    val inputRequester = remember { FocusRequester() }
    // 进搜索页先把焦点放在输入框（和念心TV 一致），而不是搜索键
    LaunchedEffect(Unit) { requestFocusWhenReady(inputRequester) }

    fun insert(ch: String) {
        val pos = caret.coerceIn(0, query.length)
        onQueryChange(query.substring(0, pos) + ch + query.substring(pos))
        caret = pos + 1
    }

    fun erase() {
        if (caret <= 0 || query.isEmpty()) return
        val pos = caret.coerceIn(0, query.length)
        onQueryChange(query.substring(0, pos - 1) + query.substring(pos))
        caret = pos - 1
    }

    Box(Modifier.fillMaxSize().background(PageBg)) {
        Row(
            // 上下留 20dp：念心TV 的标题/输入行就在 21dp 处，不留白会显得贴着屏幕顶
            modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(30.dp),
        ) {
            // ---------------- 左：历史 ----------------
            Column(Modifier.width(110.dp).fillMaxHeight()) {
                // 标题占输入行那一条（30dp）并垂直居中：念心TV 里「历史」和「关键字…」同一条
                Box(Modifier.height(30.dp), contentAlignment = Alignment.CenterStart) {
                    Text("历史", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                }
                // 词条第一条对齐中间「功能键第一行」顶边（输入行 30 + 间距 8 = 58dp，念心TV 59.3dp）
                Spacer(Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // 去重后再当 key：库里/历史里重复会让 LazyColumn 直接崩
                    items(history.distinct(), key = { "h-" + it }) { word ->
                        // 历史也用 tag 样式，和热搜一致；点一下就直接搜（用户不用再按 🔍）
                        Pill(text = word, compact = true) {
                            onQueryChange(word)
                            caret = word.length
                            onSubmit(word)
                        }
                    }
                }
            }

            // ---------------- 中：输入 + 功能键 + 键盘 ----------------
            Column(Modifier.width(240.dp).fillMaxHeight()) {
                // 编辑态：真的输入框（会弹系统键盘）；返回键退出编辑态
                if (editing) {
                    BackHandler(enabled = true) { editing = false }
                    LaunchedEffect(Unit) { requestFocusWhenReady(editRequester) }
                    androidx.compose.foundation.text.BasicTextField(
                        value = query,
                        onValueChange = {
                            onQueryChange(it)
                            caret = it.length
                        },
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 22.sp, color = Color.White),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(30.dp)
                            .focusRequester(editRequester)
                            .background(TvBoxColors.SurfaceFocused, androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp),
                        decorationBox = { inner ->
                            if (query.isBlank()) {
                                Text("关键字…", fontSize = 22.sp, color = Color(0xFFCFCFCF))
                            }
                            inner()
                        },
                    )
                } else Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(30.dp)
                        .focusRequester(inputRequester)
                        .focusable()
                        // 手机/平板上直接用手指点也要弹键盘
                        .clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null,
                            onClick = { editing = true },
                        )
                        .onPreviewKeyEvent { event ->
                            // 方向键照常往下走；按 OK 进入编辑态 → 弹系统键盘
                            if (event.type == androidx.compose.ui.input.key.KeyEventType.KeyDown &&
                                (event.key == androidx.compose.ui.input.key.Key.DirectionCenter ||
                                    event.key == androidx.compose.ui.input.key.Key.Enter ||
                                    event.key == androidx.compose.ui.input.key.Key.NumPadEnter)
                            ) {
                                editing = true
                                true
                            } else {
                                false
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = Color(0xFFEDEDED),
                        modifier = Modifier.size(28.dp),
                    )
                    Text(
                        text = if (query.isBlank()) {
                            "关键字…"
                        } else {
                            query.substring(0, caret.coerceIn(0, query.length)) + "|" +
                                query.substring(caret.coerceIn(0, query.length))
                        },
                        fontSize = 22.sp,
                        color = if (query.isBlank()) Color(0xFFCFCFCF) else Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // 功能键（照念心TV）：二维码 / ← / → / ⌫ / 搜索 / 小房子
                Row(
                    modifier = Modifier.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.5.dp),
                ) {
                    KeyTile(icon = Icons.Filled.QrCode2, requester = backRequester, onClick = onScan)
                    KeyTile(icon = Icons.Filled.ArrowBack) { caret = (caret - 1).coerceAtLeast(0) }
                    KeyTile(icon = Icons.Filled.ArrowForward) { caret = (caret + 1).coerceAtMost(query.length) }
                    KeyTile(icon = Icons.Filled.Backspace) { erase() }
                    KeyTile(icon = Icons.Filled.Search, requester = submitRequester) {
                        if (query.isNotBlank()) onSubmit(query)
                    }
                    // 最后一个是小房子：退出搜索
                    KeyTile(icon = Icons.Filled.Home, onClick = onDismiss)
                }

                // 6 列键盘
                val rows = keyRows(digits)
                // 只有键盘区域滚动：输入框和第一行功能键固定不动
                Column(
                    Modifier
                        .padding(top = 6.5.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    rows.forEach { row ->
                        Row(
                            modifier = Modifier.padding(bottom = 6.5.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.5.dp),
                        ) {
                            row.forEach { ch ->
                                if (ch == "⌨") {
                                    // ⌨：切换字母/数字键盘
                                    KeyTile(icon = Icons.Filled.Keyboard) { digits = !digits }
                                } else {
                                    KeyTile(text = ch) { insert(ch) }
                                }
                            }
                        }
                    }
                }
            }

            // ---------------- 右：热搜 / 结果 ----------------
            Column(Modifier.width(398.dp).fillMaxHeight()) {
                // 输入框有词时右栏变「建议」：从历史/热搜/已出结果里筛出包含关键词的
                val keyword = query.trim()
                // 纯字母/数字时按拼音首字母对片名清单：MHLS → 猫和老鼠、MHLS 大电影…
                val asciiKeyword = keyword.isNotEmpty() && keyword.all { it.code < 128 && it.isLetterOrDigit() }
                val initialsHits = if (asciiKeyword && keyword.length >= 2) {
                    nameIndex.asSequence()
                        .filter { it.second.startsWith(keyword.lowercase()) }
                        .map { it.first }
                        .distinct()
                        // 名字短的排前面：MHLS 先把「猫和老鼠」给出来
                        .sortedBy { it.length }
                        .take(12)
                        .toList()
                } else {
                    emptyList()
                }
                val suggestions = if (keyword.isBlank()) {
                    emptyList()
                } else {
                    (initialsHits + history + hotWords + results.map { it.name })
                        .map { it.trim() }
                        .filter { it.isNotEmpty() && it != keyword }
                        .filter { name ->
                            // 名称包含，或者拼音首字母包含（输入 xcw 能搜到「熊出没」）
                            name.contains(keyword, ignoreCase = true) ||
                                pinyinInitials(name).contains(keyword, ignoreCase = true)
                        }
                        .distinct()
                        .take(12)
                }
                // 和左栏一致：标题在输入行那条里垂直居中
                Box(Modifier.height(30.dp), contentAlignment = Alignment.CenterStart) {
                    Text(
                        // 有建议才叫「建议」；否则还叫「热搜」（下面对不出词的时侯展示的就是热搜）
                        text = when {
                            results.isNotEmpty() -> "结果 " + results.size
                            query.isNotBlank() && suggestions.isNotEmpty() -> "建议"
                            else -> "热搜"
                        },
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }

                // 词条第一条对齐中间「功能键第一行」顶边（和左栏一致）
                Spacer(Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (results.isEmpty() && query.isNotBlank() && suggestions.isNotEmpty()) {
                        // 建议列表（点一下直接搜这个词）
                        items(suggestions, key = { "sg-" + it }) { word ->
                            Pill(text = word, compact = true) {
                                onQueryChange(word)
                                caret = word.length
                                onSubmit(word)
                            }
                        }
                    } else if (results.isEmpty() && hotWords.isEmpty()) {
                        // 热搜还在拉的时候先给占位，别让右栏空着
                        items(6) { index ->
                            // 占位和热搜 tag 同尺寸：宽度跟内容走、13sp 高度
                            Box(
                                Modifier
                                    .width(if (index % 2 == 0) 96.dp else 72.dp)
                                    .height(28.dp)
                                    .background(TileBg, androidx.compose.foundation.shape.RoundedCornerShape(12.dp)),
                            )
                        }
                    } else if (results.isEmpty()) {
                        items(hotWords.distinct(), key = { "hot-" + it }) { word ->
                            Pill(text = word, compact = true) {
                                onQueryChange(word)
                                caret = word.length
                                onSubmit(word)
                            }
                        }
                    } else {
                        items(results, key = { it.id }) { item ->
                            Pill(text = item.name) { onPick(item) }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 搜索结果页（照念心TV）：
 *   顶部 “关键词”的搜索结果 → 一行筛选 chip（全部 / 站点名）→ 5 列海报网格
 * 海报左上角是站点角标，左下角绿色条是集数，底部是片名。
 */
@Composable
private fun SearchResultsPage(
    query: String,
    siteName: String,
    results: List<VodItem>,
    resultSites: Map<String, String>,
    loading: Boolean,
    onPick: (VodItem) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }
    val firstRequester = remember { FocusRequester() }
    // 加载中卡片还没生成，等出结果再抢焦点
    LaunchedEffect(loading) { if (!loading) requestFocusWhenReady(firstRequester) }
    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    // 骨架呼吸一下，避免看起来像卡死
    val pulse by rememberInfiniteTransition(label = "skeleton").animateFloat(
        initialValue = 0.45f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(animation = tween(700), repeatMode = RepeatMode.Reverse),
        label = "alpha",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PageBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
        Text(
            text = "“" + query + "” 的搜索结果",
            fontSize = 26.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
        )
        // 没结果时不画 chip 行，直接给空状态
        if (loading || results.isNotEmpty()) Row(
            modifier = Modifier.padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (loading) {
                // spider/站点区域：搜索还在跑，先放几个占位 chip
                repeat(3) { index ->
                    Box(
                        Modifier
                            .width(if (index == 0) 72.dp else 132.dp)
                            .height(36.dp)
                            .alpha(pulse)
                            .background(TileBg, androidx.compose.foundation.shape.RoundedCornerShape(20.dp)),
                    )
                }
            } else {
                TvChip(
                    text = "全部",
                    selected = true,
                    requester = remember { FocusRequester() },
                    radius = 20.dp,
                    small = true,
                    onClick = onBack,
                )
                // 每个出结果的站点/源一个 chip（去重）；有源站名就不必再挂「Mikey的资源库」
                (resultSites.values.toList().ifEmpty { listOf(siteName) })
                    .filter { it.isNotBlank() }
                    .distinct()
                    .forEach { name ->
                        TvChip(
                            text = name,
                            selected = name == siteName,
                            requester = remember { FocusRequester() },
                            radius = 20.dp,
                            small = true,
                            onClick = {},
                        )
                    }
            }
        }
        if (!loading && results.isEmpty()) {
            // 搜不到：留在结果页显示空状态（输入页右栏不再提示）
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "没有搜到「" + query + "」\n换个词试试",
                    fontSize = 20.sp,
                    color = Color(0xFFCFCFCF),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        } else androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
            // 和首页一样一行 6 个
            columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(6),
            state = gridState,
            modifier = Modifier.padding(top = 12.dp).fillMaxWidth().weight(1f),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (loading) {
                // card 区域骨架：和海报同尺寸（2:3），6 个一行铺两行
                items(12) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(2f / 3f)
                            .alpha(pulse)
                            .background(TileBg, androidx.compose.foundation.shape.RoundedCornerShape(12.dp)),
                    )
                }
            }
            items(results.size) { index ->
                val item = results[index]
                val label = resultSites[siteName + "|" + item.id]
                    ?: resultSites.entries.firstOrNull { it.key.endsWith("|" + item.id) }?.value
                    ?: siteName.ifBlank { null }
                PosterCard(
                    item = item,
                    requester = if (index == 0) firstRequester else remember { FocusRequester() },
                    onClick = { onPick(item) },
                    siteLabel = label,
                    // 搜索结果不显示「上次看到第几集」那种绿色条（只有最近观看才有）
                    progressLabel = null,
                )
            }
        }
    }
}

/** 历史/热搜/结果用的胶囊。 */
@Composable
private fun Pill(text: String, compact: Boolean = false, onClick: () -> Unit) {
    TvTile(
        // 热搜是 tag：宽度跟着文字走；历史还是整行
        modifier = if (compact) Modifier else Modifier.fillMaxWidth(),
        onClick = onClick,
        radius = 12.dp,
        contentPadding = if (compact) {
            // 念心TV 的词条基本没有内边距：文字更贴边、字号也更大（19sp 左右）
            PaddingValues(horizontal = 8.dp, vertical = 4.dp)
        } else {
            PaddingValues(horizontal = 12.dp, vertical = 10.dp)
        },
        contentAlignment = Alignment.CenterStart,
        background = TileBg,
    ) {
        Text(
            text = text,
            fontSize = if (compact) 15.sp else 16.sp,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 键盘按键：64dp 方块，底色 #505050，聚焦白框。 */
@Composable
private fun KeyTile(
    text: String = "",
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    requester: FocusRequester? = null,
    onClick: () -> Unit,
) {
    TvTile(
        modifier = Modifier.size(34.5.dp),
        onClick = onClick,
        requester = requester,
        radius = 8.dp,
        contentPadding = PaddingValues(0.dp),
        contentAlignment = Alignment.Center,
        background = TileBg,
    ) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        } else {
            Text(text = text, fontSize = 18.sp, color = Color.White)
        }
    }
}
