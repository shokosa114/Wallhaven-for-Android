package dev.wallhaven.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.wallhaven.app.data.Thumbs
import dev.wallhaven.app.data.Wallpaper
import dev.wallhaven.app.ui.components.WallpaperCard
import dev.wallhaven.app.ui.theme.WhTheme
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.filled.Reorder
import androidx.compose.animation.core.LinearEasing
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass

/** 收藏 / 浏览记录 / 已下载 合并页 */
enum class LibTab(val label: String) {
    FAVORITES("收藏"),
    HISTORY("浏览记录"),
    DOWNLOADS("已下载"),
}

data class LibItem(
    val id: String,
    val thumb: String,
    val resolution: String,
    val path: String,
    val width: Int = 0,
    val height: Int = 0,
    val favorites: Long = 0,
    val bytes: Long = 0,
    /** 加入收藏 / 浏览 / 下载的时间戳（毫秒），用于时间排序 */
    val at: Long = 0,
)

@Composable
fun LibraryScreen(
    favorites: List<LibItem>,
    history: List<LibItem>,
    downloads: List<LibItem>,
    tasks: List<dev.wallhaven.app.data.DownloadTask>,
    isFavorite: (String) -> Boolean,
    libLayout: String,
    favCfg: dev.wallhaven.app.data.LibViewConfig,
    /** 加载模式：infinite 无限滚动 / paged 分页 */
    pageMode: String,
    histCfg: dev.wallhaven.app.data.LibViewConfig,
    dlCfg: dev.wallhaven.app.data.LibViewConfig,
    onLayoutChange: (String) -> Unit,
    onFavListChange: (Boolean) -> Unit,
    onHistListChange: (Boolean) -> Unit,
    onDlListChange: (Boolean) -> Unit,
    onOpen: (List<LibItem>, Int) -> Unit,
    onFavSortChange: (dev.wallhaven.app.data.LibSort) -> Unit,
    onFavManualChange: (List<String>) -> Unit,
    onHistManualChange: (List<String>) -> Unit,
    onFavLockedChange: (Set<String>) -> Unit,
    onHistLockedChange: (Set<String>) -> Unit,
    onHistSortChange: (dev.wallhaven.app.data.LibSort) -> Unit,
    onDlSortChange: (dev.wallhaven.app.data.LibSort) -> Unit,
    onToggleFav: (LibItem) -> Unit,
    onDeleteFavorites: (Set<String>) -> Unit,
    onDeleteHistory: (Set<String>) -> Unit,
    onDeleteDownloads: (Set<String>, Boolean) -> Unit,
    listState: LazyListState,
    waterfallState: LazyStaggeredGridState,
    gridState: LazyGridState,
    onDismissTask: (String) -> Unit,
    onClearFinished: () -> Unit,
    tab: LibTab,
    onTabChange: (LibTab) -> Unit,
    /** 在第一个 tab 继续右划：切到标签页 */
    onExitLeft: () -> Unit,
    /** 在最后一个 tab 继续左划：切到设置页 */
    onExitRight: () -> Unit,
    onRefreshCache: () -> Unit,
    cachedFull: Map<String, String>,
) {
    val c = WhTheme.colors
    // 刷新中：防止重复点击
    var refreshing by remember { mutableStateOf(false) }
    // tab 由外部持有：从详情返回时保持原栏目
    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    // 下载页删除时的二次选择
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showSortSheet by remember { mutableStateOf(false) }
    var showReorderSheet by remember { mutableStateOf(false) }

    // 每个 tab 各自的视图配置与数据（pager 需要同时渲染多页）
    fun cfgOf(t: LibTab) = when (t) {
        LibTab.FAVORITES -> favCfg
        LibTab.HISTORY -> histCfg
        LibTab.DOWNLOADS -> dlCfg
    }
    fun rawOf(t: LibTab) = when (t) {
        LibTab.FAVORITES -> favorites
        LibTab.HISTORY -> history
        LibTab.DOWNLOADS -> downloads
    }

    // 当前 tab 的配置（顶栏按钮用）
    val cfg = cfgOf(tab)

    // 排序结果。
    // 打开大图会把该图写进浏览记录，使 history 内容变化；
    // Lazy 列表按首位 key 定位滚动，首位一变就会跳回顶部。
    // 因此这里用 remember 冻结顺序，只在用户主动改排序/删除时才重算。
    @Composable
    fun itemsOf(t: LibTab): List<LibItem> {
        val c = cfgOf(t)
        val raw = rawOf(t)
        val key = listOf(c.sort, c.ascending, c.manualOrder.size, c.locked.size, raw.size, t)
        return remember(key) {
            dev.wallhaven.app.data.applyLibSort(
                items = raw,
                cfg = c,
                id = { it.id },
                name = { it.resolution.ifBlank { it.id } },
                time = { it.at },
                size = { it.bytes },
            )
        }
    }
    val items = itemsOf(tab)
    val activeTasks = tasks.filter { it.isActive }
    // 每个 tab 的滚动状态提到 pager 外面：
    //   1. 切走再切回时位置保留（修复"切 tab 丢失滚动位置"）
    //   2. 「回到顶部」按钮能直接操作当前 tab 的状态
    // 布局切换（瀑布流 ↔ 网格）时重建滚动状态：
    // 两种布局的行高不同，沿用旧偏移会停在奇怪的位置（表现为大片空白）
    val libListStates = remember(libLayout) { List(LibTab.entries.size) { LazyListState() } }
    val libWaterfallStates = remember(libLayout) { List(LibTab.entries.size) { LazyStaggeredGridState() } }
    val libGridStates = remember(libLayout) { List(LibTab.entries.size) { LazyGridState() } }
    fun switchTo(t: LibTab) {

    // 切换 tab 时退出选择态
        onTabChange(t)
        selecting = false
        selected = emptySet()
    }

    fun deleteSelected() {
        when (tab) {
            LibTab.FAVORITES -> onDeleteFavorites(selected)
            LibTab.HISTORY -> onDeleteHistory(selected)
            // 下载页需要询问是否连带删除本地文件
            LibTab.DOWNLOADS -> showDeleteDialog = true
        }
        if (tab != LibTab.DOWNLOADS) {
            selected = emptySet()
            selecting = false
        }
    }

    Column(Modifier.fillMaxSize().background(c.bg)) {
        /* ------------------------- 标题栏 ------------------------- */
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (selecting) "已选 ${selected.size} 项" else "我的收藏",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.fg,
                )
                Text(
                    "收藏 ${favorites.size} · 记录 ${history.size}",
                    fontSize = 11.sp,
                    color = c.fgFaint,
                )
            }
            if (selecting) {
                Text(
                    "删除",
                    color = Color(0xFFE87373),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = selected.isNotEmpty()) { deleteSelected() }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
                Text(
                    "取消",
                    color = c.fgDim,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            selecting = false
                            selected = emptySet()
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            } else if (items.isNotEmpty()) {
                // 刷新：重新扫描本地缓存，命中则把缩略图换成原图。
                // 只更新映射，不重建列表，所以不会回到顶部。
                // 旋转动效由 RefreshIconButton 提供，比单纯变色更明确。
                dev.wallhaven.app.ui.components.RefreshIconButton(
                    spinning = refreshing,
                    tint = if (refreshing) c.accent else c.fgDim,
                    onClick = {
                        refreshing = true
                        onRefreshCache()
                    },
                    contentDescription = "刷新缩略图",
                )
                // 刷新状态复位：早期只置 true 从未复位，按钮会永久停在选中色且不可点。
                // 回到顶部：位于刷新按钮右边。
                // 用当前 tab 对应的 pager 页面滚动状态，滚回第 0 项。
                val scopeForTop = rememberCoroutineScope()
                Icon(
                    Icons.Filled.VerticalAlignTop,
                    "回到顶部",
                    tint = c.fgDim,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            scopeForTop.launch {
                                // 用当前 tab 对应的状态数组，而不是外部的单份状态
                                val i = tab.ordinal
                                when {
                                    cfg.listView ->
                                        libListStates.getOrNull(i)?.animateScrollToItem(0)
                                    libLayout == "waterfall" ->
                                        libWaterfallStates.getOrNull(i)?.animateScrollToItem(0)
                                    else ->
                                        libGridStates.getOrNull(i)?.animateScrollToItem(0)
                                }
                            }
                        }
                        .padding(10.dp)
                        .size(20.dp),
                )
                // 900ms 让旋转动画至少转满一圈，用户能明确看到"已执行"。
                LaunchedEffect(refreshing) {
                    if (refreshing) {
                        delay(900)
                        refreshing = false
                    }
                }
                // 排序入口：三个页面共用同一套规则
                Icon(
                    Icons.Filled.SwapVert,
                    "排序",
                    tint = if (cfg.sort != dev.wallhaven.app.data.LibSort.TIME) c.accent else c.fgDim,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showSortSheet = true }
                        .padding(10.dp)
                        .size(20.dp),
                )
                // 调整顺序（仅收藏 / 记录）
                if (tab != LibTab.DOWNLOADS) {
                    Icon(
                        androidx.compose.material.icons.Icons.Filled.Reorder,
                        "调整顺序",
                        tint = c.fgDim,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showReorderSheet = true }
                            .padding(10.dp)
                            .size(20.dp),
                    )
                }                // 列表 / 网格切换：每个 tab 独立记忆
                Icon(
                    if (cfg.listView) Icons.Filled.GridView else Icons.AutoMirrored.Filled.ViewList,
                    if (cfg.listView) "切换网格" else "切换列表",
                    tint = c.fgDim,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            when (tab) {
                                LibTab.FAVORITES -> onFavListChange(!cfg.listView)
                                LibTab.HISTORY -> onHistListChange(!cfg.listView)
                                LibTab.DOWNLOADS -> onDlListChange(!cfg.listView)
                            }
                        }
                        .padding(10.dp)
                        .size(20.dp),
                )
                Icon(
                    Icons.Filled.DeleteOutline,
                    null,
                    tint = c.fgDim,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            selecting = true
                            selected = emptySet()
                        }
                        .padding(10.dp)
                        .size(20.dp),
                )
            }
        }

        /* ------------------------- 标签切换 ------------------------- */
        Row(
            Modifier.padding(horizontal = 14.dp).padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LibTab.entries.forEach { t ->
                val active = tab == t
                val count = when (t) {
                    LibTab.FAVORITES -> favorites.size
                    LibTab.HISTORY -> history.size
                    LibTab.DOWNLOADS -> downloads.size
                }
                Box(
                    Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (active) c.accent.copy(alpha = 0.16f) else c.bg3
                        )
                        .clickable { switchTo(t) }
                        .padding(horizontal = 13.dp, vertical = 6.dp),
                ) {
                    Text(
                        "${t.label} $count",
                        color = if (active) c.accent else c.fgDim,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                    )
                }
            }
        }

        /* --------------------- 下载进度（仅已下载页） --------------------- */
        if (tab == LibTab.DOWNLOADS && activeTasks.isNotEmpty()) {
            Column(
                Modifier
                    .padding(horizontal = 14.dp)
                    .padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                activeTasks.forEach { task ->
                    DownloadProgressRow(task, onDismiss = { onDismissTask(task.id) })
                }
                if (tasks.any { !it.isActive }) {
                    Text(
                        "清除已结束",
                        color = c.fgFaint,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onClearFinished)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
        }

        /* ------------------------- 内容 ------------------------- */
        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("空空如也", color = c.fgDim, fontSize = 14.sp)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        when (tab) {
                            LibTab.FAVORITES -> "双击壁纸即可收藏"
                            LibTab.HISTORY -> "浏览过的壁纸会出现在这里"
                            LibTab.DOWNLOADS -> "在详情页点下载，进度会显示在这里"
                        },
                        color = c.fgFaint,
                        fontSize = 12.sp,
                    )
                }
            }
            return@Column
        }

        // 手动拖动排序面板
        if (showReorderSheet) {
            ReorderSheet(
                items = items,
                locked = cfg.locked,
                onDismiss = { showReorderSheet = false },
                onMove = { from, to ->
                    val cur = cfg.manualOrder.ifEmpty { items.map { it.id } }
                    val next = dev.wallhaven.app.data.reorderManual(cur, cfg.locked, from, to)
                    when (tab) {
                        LibTab.FAVORITES -> onFavManualChange(next)
                        LibTab.HISTORY -> onHistManualChange(next)
                        else -> {}
                    }
                },
                onToggleLock = { id ->
                    val next = if (id in cfg.locked) cfg.locked - id else cfg.locked + id
                    when (tab) {
                        LibTab.FAVORITES -> onFavLockedChange(next)
                        LibTab.HISTORY -> onHistLockedChange(next)
                        else -> {}
                    }
                },
            )
        }
        // 排序面板
        if (showSortSheet) {
            SortSheet(
                current = cfg.sort,
                ascending = cfg.ascending,
                onDismiss = { showSortSheet = false },
                onPick = { s, _ ->
                    when (tab) {
                        LibTab.FAVORITES -> onFavSortChange(s)
                        LibTab.HISTORY -> onHistSortChange(s)
                        LibTab.DOWNLOADS -> onDlSortChange(s)
                    }
                    showSortSheet = false
                },
            )
        }
        // 下载页删除选项：仅记录 / 连同文件
        if (showDeleteDialog) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showDeleteDialog = false },
                title = { Text("删除 ${selected.size} 项", color = c.fg, fontSize = 15.sp) },
                text = {
                    Text(
                        "可以选择只移除下载记录（保留本地文件），或连本地文件一并删除。",
                        color = c.fgDim,
                        fontSize = 12.5.sp,
                    )
                },
                confirmButton = {
                    Text(
                        "连文件一起删",
                        color = Color(0xFFE87373),
                        fontSize = 13.sp,
                        modifier = Modifier
                            .clickable {
                                showDeleteDialog = false
                                onDeleteDownloads(selected, true)
                                selected = emptySet()
                                selecting = false
                            }
                            .padding(8.dp),
                    )
                },
                dismissButton = {
                    Row {
                        Text(
                            "仅删记录",
                            color = c.fgDim,
                            fontSize = 13.sp,
                            modifier = Modifier
                                .clickable {
                                    showDeleteDialog = false
                                    onDeleteDownloads(selected, false)
                                    selected = emptySet()
                                    selecting = false
                                }
                                .padding(8.dp),
                        )
                    }
                },
                containerColor = c.bg2,
            )
        }

        // 下载页支持列表视图；其余页面按 libLayout 在瀑布流 / 网格间切换
        val useList = cfg.listView
        // 每个 tab + 视图组合各自记忆滚动位置，从详情返回时不会跳回顶部
        // 滚动状态由外部传入：从详情返回时保持位置
        val listScroll = listState
        val waterfallScroll = waterfallState
        val gridScroll = gridState
        // 三个 tab 用 HorizontalPager 承载：左右滑动有平滑翻页动画。
        val pagerState = androidx.compose.foundation.pager.rememberPagerState(
            initialPage = tab.ordinal,
            pageCount = { LibTab.entries.size },
        )

        // pager 与 tab 双向同步：点击胶囊 → pager 跟随；滑动 → tab 跟随
        LaunchedEffect(pagerState.currentPage) {
            val t = LibTab.entries.getOrNull(pagerState.currentPage)
            if (t != null && t != tab) onTabChange(t)
        }
        LaunchedEffect(tab) {
            if (pagerState.currentPage != tab.ordinal) {
                pagerState.animateScrollToPage(tab.ordinal)
            }
        }

        androidx.compose.foundation.pager.HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                // 越界手势：在第一个 tab 右划 → 切到「标签」；
                // 在最后一个 tab 左划 → 切到「设置」。
                //
                // 用 PointerEventPass.Initial 在 pager 之前观察原始事件：
                // nestedScroll 收不到越界位移（pager 把拖拽都当回弹消费了），
                // 而 Initial 阶段能拿到未经消费的位移，且不消费就不影响翻页。
                //
                // 手势开始时记下页号：翻页后 currentPage 会变，
                // 若在结束时重新读取就会误判（"滑一次跳两级"的根因）。
                .pointerInput(Unit) {
                    var total = 0f
                    var startPage = 0
                    awaitPointerEventScope {
                        while (true) {
                            val down = awaitFirstDown(
                                requireUnconsumed = false,
                                pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial,
                            )
                            total = 0f
                            startPage = pagerState.currentPage
                            var lastX = down.position.x
                            while (true) {
                                val event = awaitPointerEvent(
                                    androidx.compose.ui.input.pointer.PointerEventPass.Initial,
                                )
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) break
                                total += change.position.x - lastX
                                lastX = change.position.x
                            }
                            // 手势结束：按开始时的页号判断是否在边界
                            val threshold = 140f
                            val first = startPage == 0
                            val last = startPage == LibTab.entries.lastIndex
                            if (first && total > threshold) onExitLeft()
                            else if (last && total < -threshold) onExitRight()
                            total = 0f
                        }
                    }
                },
) { page ->
            val pageTab = LibTab.entries.getOrNull(page) ?: return@HorizontalPager
            val pageCfg = cfgOf(pageTab)
            val pageItems = itemsOf(pageTab)
            val pageUseList = pageCfg.listView
            // 分页模式：本地数据按每页 40 项切分，底部显示页码控件。
            // 无限滚动模式直接用全量列表。
            val pageSize = 40
            val paged = pageMode == "paged"
            val totalPages = if (paged) {
                ((pageItems.size + pageSize - 1) / pageSize).coerceAtLeast(1)
            } else 1
            val pageNoState = remember(pageTab) { androidx.compose.runtime.mutableIntStateOf(1) }
            val pageNo = pageNoState.intValue.coerceIn(1, totalPages)
            val visibleItems = if (paged) {
                pageItems.drop((pageNo - 1) * pageSize).take(pageSize)
            } else pageItems
            // 复用外部按 tab 持有的状态：切页回来位置不丢
            val pageListState = libListStates.getOrElse(page) { LazyListState() }
            val pageWaterfallState = libWaterfallStates.getOrElse(page) { LazyStaggeredGridState() }
            val pageGridState = libGridStates.getOrElse(page) { LazyGridState() }

            if (pageUseList) {
                LazyColumn(
                    state = pageListState,
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 104.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(visibleItems, key = { it.id }) { item ->
                        val idx = visibleItems.indexOfFirst { it.id == item.id }
                        DownloadRow(
                            item = item,
                            selected = item.id in selected,
                            selecting = selecting,
                            onClick = {
                                if (selecting) {
                                    selected = if (item.id in selected) selected - item.id
                                    else selected + item.id
                                } else onOpen(visibleItems, idx)
                            },
                        )
                    }
                }
            } else if (libLayout == "waterfall") {
                LazyVerticalStaggeredGrid(
                    state = pageWaterfallState,
                    columns = StaggeredGridCells.Fixed(2),
                    contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 104.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalItemSpacing = 8.dp,
                ) {
                    items(visibleItems, key = { it.id }) { item ->
                        val idx = visibleItems.indexOfFirst { it.id == item.id }
                        LibCell(
                            cachedFull = cachedFull,
                            item = item,
                            isFav = isFavorite(item.id),
                            selecting = selecting,
                            picked = item.id in selected,
                            waterfall = true,
                            onOpen = {
                                if (selecting) {
                                    selected = if (item.id in selected) selected - item.id
                                    else selected + item.id
                                } else onOpen(visibleItems, idx)
                            },
                            onToggleFav = { onToggleFav(item) },
                        )
                    }
                    if (paged && totalPages > 1) {
                        item(span = androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan.FullLine) {
                            LibPager(pageNo, totalPages) { pageNoState.intValue = it }
                        }
                    }
                }
            } else {
                LazyVerticalGrid(
                    state = pageGridState,
                    columns = GridCells.Adaptive(minSize = 150.dp),
                    contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 104.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(visibleItems, key = { it.id }) { item ->
                        val idx = visibleItems.indexOfFirst { it.id == item.id }
                        LibCell(
                            cachedFull = cachedFull,
                            item = item,
                            isFav = isFavorite(item.id),
                            selecting = selecting,
                            picked = item.id in selected,
                            waterfall = false,
                            onOpen = {
                                if (selecting) {
                                    selected = if (item.id in selected) selected - item.id
                                    else selected + item.id
                                } else onOpen(visibleItems, idx)
                            },
                            onToggleFav = { onToggleFav(item) },
                        )
                    }
                    if (paged && totalPages > 1) {
                        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(2) }) {
                            LibPager(pageNo, totalPages) { pageNoState.intValue = it }
                        }
                    }
                }
            }
        }
    }
}

/** 单条下载进度：文件名、实时大小、速度、剩余时间、带动画的进度条 */
@Composable
private fun DownloadProgressRow(
    task: dev.wallhaven.app.data.DownloadTask,
    onDismiss: () -> Unit,
) {
    val c = WhTheme.colors
    

    // 进度动画：数值变化时平滑过渡，而不是生硬跳变
    val animatedProgress by animateFloatAsState(
        targetValue = when (task.status) {
            dev.wallhaven.app.data.DownloadStatus.RUNNING, dev.wallhaven.app.data.DownloadStatus.DONE -> task.progress
            else -> 0f
        },
        animationSpec = tween(durationMillis = 350, easing = LinearOutSlowInEasing),
        label = "progress",
    )

    // 运行中让进度条有一层呼吸光，表明「正在动」
    val transition = rememberInfiniteTransition(label = "pulse")
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse",
    )

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(c.bg2)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        /* ---------------- 第一行：文件名 + 状态 ---------------- */
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                task.fileName,
                color = c.fg,
                fontSize = 11.5.sp,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Text(
                when (task.status) {
                    dev.wallhaven.app.data.DownloadStatus.QUEUED -> "等待中"
                    dev.wallhaven.app.data.DownloadStatus.RUNNING -> "${(task.progress * 100).toInt()}%"
                    dev.wallhaven.app.data.DownloadStatus.DONE -> "完成"
                    dev.wallhaven.app.data.DownloadStatus.FAILED -> "失败"
                    dev.wallhaven.app.data.DownloadStatus.CANCELED -> "已取消"
                },
                color = when (task.status) {
                    dev.wallhaven.app.data.DownloadStatus.FAILED -> Color(0xFFE87373)
                    dev.wallhaven.app.data.DownloadStatus.DONE -> Color(0xFF66BB6A)
                    dev.wallhaven.app.data.DownloadStatus.RUNNING -> c.accent
                    else -> c.fgDim
                },
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
            )
            if (!task.isActive) {
                Spacer(Modifier.width(6.dp))
                Icon(
                    Icons.Filled.Close,
                    null,
                    tint = c.fgFaint,
                    modifier = Modifier
                        .size(14.dp)
                        .clickable(onClick = onDismiss),
                )
            }
        }

        Spacer(Modifier.height(7.dp))

        /* ---------------- 进度条（带动画 + 呼吸光） ---------------- */
        val indeterminate = task.status == dev.wallhaven.app.data.DownloadStatus.RUNNING &&
            task.totalBytes <= 0
        // 无总大小时用一条来回滑动的光带表示"正在下载"，
        // 否则进度条会一直停在 0 看起来像卡死
        val sweep by rememberInfiniteTransition(label = "sweep").animateFloat(
            initialValue = -0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(1100, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "sweep",
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(c.bg4),
        ) {
            if (indeterminate) {
                Box(
                    Modifier
                        .fillMaxWidth(0.32f)
                        .height(6.dp)
                        .graphicsLayer { translationX = sweep * size.width.toFloat() }
                        .clip(RoundedCornerShape(999.dp))
                        .background(c.accent.copy(alpha = pulse)),
                )
            } else {
                Box(
                    Modifier
                        .fillMaxWidth(animatedProgress)
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (task.status == dev.wallhaven.app.data.DownloadStatus.RUNNING) {
                                c.accent.copy(alpha = pulse)
                            } else {
                                c.accent
                            }
                        ),
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        /* ---------------- 第二行：大小 + 速度 + 剩余 ---------------- */
        Row(verticalAlignment = Alignment.CenterVertically) {
            // 已下载 / 总大小（总量未知时只显示已下载）
            Text(
                if (task.totalBytes > 0)
                    "${dev.wallhaven.app.data.formatBytes(task.downloadedBytes)} / " +
                        dev.wallhaven.app.data.formatBytes(task.totalBytes)
                else dev.wallhaven.app.data.formatBytes(task.downloadedBytes),
                color = c.fgDim,
                fontSize = 10.5.sp,
            )

            Spacer(Modifier.weight(1f))

            when (task.status) {
                dev.wallhaven.app.data.DownloadStatus.RUNNING -> {
                    Text(
                        dev.wallhaven.app.data.formatSpeed(task.speedBps),
                        color = c.fgFaint,
                        fontSize = 10.5.sp,
                    )
                    // 剩余时间估算
                    val remain = task.remainingSeconds()
                    if (remain != null) {
                        Text(
                            " · 剩 ${formatRemain(remain)}",
                            color = c.fgFaint,
                            fontSize = 10.5.sp,
                        )
                    }
                }
                dev.wallhaven.app.data.DownloadStatus.DONE -> Text(
                    dev.wallhaven.app.data.formatBytes(task.totalBytes),
                    color = c.fgFaint,
                    fontSize = 10.5.sp,
                )
                dev.wallhaven.app.data.DownloadStatus.FAILED -> Text(
                    task.error.orEmpty(),
                    color = Color(0xFFE87373),
                    fontSize = 10.5.sp,
                    maxLines = 1,
                )
                else -> Unit
            }
        }
    }
}

/** 剩余时间（秒），总量或速度未知时返回 null */
private fun dev.wallhaven.app.data.DownloadTask.remainingSeconds(): Long? {
    if (totalBytes <= 0 || speedBps <= 0) return null
    val left = totalBytes - downloadedBytes
    if (left <= 0) return 0
    return left / speedBps
}

private fun formatRemain(sec: Long): String = when {
    sec <= 0 -> "0s"
    sec < 60 -> "${sec}s"
    sec < 3600 -> "${sec / 60}m ${sec % 60}s"
    else -> "${sec / 3600}h ${(sec % 3600) / 60}m"
}
/** 收藏/记录/下载 的瀑布流单元格（含多选遮罩） */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun LibCell(
    cachedFull: Map<String, String>,
    item: LibItem,
    isFav: Boolean,
    selecting: Boolean,
    picked: Boolean,
    waterfall: Boolean,
    onOpen: () -> Unit,
    onToggleFav: () -> Unit,
) {
    val c = WhTheme.colors
    // 宽高优先用存储值；旧数据为 0 时依次尝试：
    //   1. 从 "1920x1080" 解析
    //   2. 本地文件的实际像素尺寸（已下载项一定有文件，可读出真实比例）
    // 都没有才回落固定值，避免格子比例与图片不符产生大片留白。
    val (pw, ph) = remember(item.id, item.width, item.height, item.resolution) {
        when {
            item.width > 0 && item.height > 0 -> item.width to item.height
            else -> {
                val parsed = parseResolution(item.resolution)
                if (parsed.first > 0 && parsed.second > 0) parsed
                else readLocalImageSize(item.path)
            }
        }
    }
    val w = Wallpaper(
        id = item.id,
        resolution = item.resolution,
        // 本地文件比例正确，直接用；网络旧 thumb 是 16:9 裁切版，弃用
        thumbs = Thumbs(
            original = if (item.thumb.startsWith("/")) item.thumb else "",
            small = "",
            large = "",
        ),
        path = item.path,
        width = pw,
        height = ph,
        favorites = item.favorites,
        fileSize = item.bytes,
    )
    // 缩略图源优先级：
    //   1. 已下载的本地原图（最清晰，且不走网络）
    //   2. 从 path 实时推导的 /orig/（比例正确、经镜像改写）
    //   3. 存储的 thumb（可能是旧格式，但仍会走拦截器改写）
    //   4. path 本身
    // 关键：先查本地下载清单，否则已下载的图仍走网络缩略图，显得模糊。
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val localFile = remember(item.id) {
        dev.wallhaven.app.data.Downloads.localPathOf(ctx, item.id)
    }
    val isLandscape = pw > 0 && ph > 0 && pw >= ph
    val thumbSrc = when {
        localFile != null -> localFile
        item.thumb.startsWith("/") -> item.thumb
        w.derivedOrigThumb.isNotBlank() -> w.derivedOrigThumb
        isLandscape && w.derivedLgThumb.isNotBlank() -> w.derivedLgThumb
        item.thumb.isNotBlank() -> item.thumb
        else -> w.path
    }
    Box {
        if (waterfall) {
            dev.wallhaven.app.ui.components.StaggeredWallpaperCell(
                w = w,
                isFav = isFav,
                onOpen = onOpen,
                onToggleFav = if (selecting) onOpen else onToggleFav,
                thumbOverride = cachedFull[item.id].orEmpty().ifBlank { thumbSrc },
            )
        } else {
            WallpaperCard(
                w = w,
                isFav = isFav,
                onOpen = onOpen,
                onToggleFav = if (selecting) onOpen else onToggleFav,
                thumbOverride = thumbSrc,
            )
        }
        if (selecting) {
            Box(
                Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (picked) c.accent.copy(alpha = 0.20f)
                        else Color.Black.copy(alpha = 0.22f)
                    ),
            )
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (picked) c.accent else Color.Black.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (picked) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                    null,
                    tint = if (picked) Color(0xFF121317) else Color.White,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

/** 下载页列表视图的一行 */
@Composable
private fun DownloadRow(
    item: LibItem,
    selected: Boolean,
    selecting: Boolean,
    onClick: () -> Unit,
) {
    val c = WhTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) c.accent.copy(alpha = 0.14f) else c.bg2)
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selecting) {
            Icon(
                if (selected) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                null,
                tint = if (selected) c.accent else c.fgFaint,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
        }
        coil.compose.AsyncImage(
            model = item.thumb,
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier
                .size(56.dp, 42.dp)
                .clip(RoundedCornerShape(6.dp)),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "wallhaven-${item.id}",
                color = c.fg,
                fontSize = 12.5.sp,
                maxLines = 1,
            )
            Text(
                buildString {
                    append(item.resolution)
                    if (item.bytes > 0) {
                        append(" · ")
                        append(dev.wallhaven.app.data.formatBytes(item.bytes))
                    }
                },
                color = c.fgFaint,
                fontSize = 10.5.sp,
            )
        }
    }
}

/** 排序面板：名称 / 时间 / 大小 + 升降序 */
@Composable
private fun SortSheet(
    current: dev.wallhaven.app.data.LibSort,
    ascending: Boolean,
    onDismiss: () -> Unit,
    onPick: (dev.wallhaven.app.data.LibSort, Boolean) -> Unit,
) {
    val c = WhTheme.colors
    var asc by remember { mutableStateOf(ascending) }

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("排序方式", color = c.fg, fontSize = 15.sp) },
        text = {
            Column {
                dev.wallhaven.app.data.LibSort.entries.forEach { s ->
                    val active = s == current
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) c.accent.copy(alpha = 0.12f) else Color.Transparent)
                            .clickable { onPick(s, asc) }
                            .padding(horizontal = 10.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            s.label,
                            color = if (active) c.accent else c.fg,
                            fontSize = 13.sp,
                            modifier = Modifier.weight(1f),
                        )
                        if (active) {
                            Text(
                                if (asc) "升序" else "降序",
                                color = c.fgFaint,
                                fontSize = 11.sp,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(true to "升序", false to "降序").forEach { (v, label) ->
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (asc == v) c.accent.copy(alpha = 0.18f) else c.bg3)
                                .clickable { asc = v }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                label,
                                color = if (asc == v) c.accent else c.fgDim,
                                fontSize = 12.5.sp,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Text(
                "关闭",
                color = c.fgDim,
                fontSize = 13.sp,
                modifier = Modifier.clickable(onClick = onDismiss).padding(8.dp),
            )
        },
        containerColor = c.bg2,
    )
}

/** 拖动排序面板：上移/下移 + 锁定位置 */
@Composable
private fun ReorderSheet(
    items: List<LibItem>,
    locked: Set<String>,
    onDismiss: () -> Unit,
    onMove: (String, String) -> Unit,
    onToggleLock: (String) -> Unit,
) {
    val c = WhTheme.colors

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("调整顺序", color = c.fg, fontSize = 15.sp) },
        text = {
            Column {
                Text(
                    "锁定后，切换其他排序方式时该项位置不变。",
                    color = c.fgFaint, fontSize = 11.sp,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(items, key = { it.id }) { item ->
                        val idx = items.indexOfFirst { it.id == item.id }
                        val isLocked = item.id in locked
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${idx + 1}",
                                color = c.fgFaint,
                                fontSize = 11.sp,
                                modifier = Modifier.width(22.dp),
                            )
                            // 极小号缩略图预览，便于辨认是哪张
                            coil.compose.AsyncImage(
                                model = item.thumb.ifBlank { item.path },
                                contentDescription = null,
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                modifier = Modifier
                                    .size(28.dp, 22.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(c.bg3),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                item.resolution.ifBlank { item.id },
                                color = c.fg,
                                fontSize = 12.sp,
                                maxLines = 1,
                                modifier = Modifier.weight(1f),
                            )
                            // 上移 / 下移
                            Icon(
                                androidx.compose.material.icons.Icons.Filled.KeyboardArrowUp,
                                "上移",
                                tint = if (idx > 0) c.fgDim else c.fgFaint.copy(alpha = 0.3f),
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(enabled = idx > 0) {
                                        onMove(item.id, items[idx - 1].id)
                                    }
                                    .padding(5.dp),
                            )
                            Icon(
                                androidx.compose.material.icons.Icons.Filled.KeyboardArrowDown,
                                "下移",
                                tint = if (idx < items.size - 1) c.fgDim else c.fgFaint.copy(alpha = 0.3f),
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(enabled = idx < items.size - 1) {
                                        onMove(item.id, items[idx + 1].id)
                                    }
                                    .padding(5.dp),
                            )
                            // 锁定
                            Icon(
                                if (isLocked) androidx.compose.material.icons.Icons.Filled.Lock
                                else androidx.compose.material.icons.Icons.Outlined.LockOpen,
                                "锁定位置",
                                tint = if (isLocked) c.accent else c.fgFaint,
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onToggleLock(item.id) }
                                    .padding(5.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Text(
                "完成",
                color = c.accent,
                fontSize = 13.sp,
                modifier = Modifier.clickable(onClick = onDismiss).padding(8.dp),
            )
        },
        containerColor = c.bg2,
    )
}

/**
 * 从 "1920x1080" 解析出宽高。
 * 旧收藏/记录没有存宽高字段，靠它恢复正确比例，避免瀑布流裁切错位。
 */
private fun parseResolution(res: String): Pair<Int, Int> {
    val m = Regex("""(\d+)\s*[x×]\s*(\d+)""").find(res) ?: return 0 to 0
    return m.groupValues[1].toIntOrNull().orZero() to m.groupValues[2].toIntOrNull().orZero()
}

private fun Int?.orZero(): Int = this ?: 0
/** 收藏页分页控件：上一页 / 页码 / 下一页 */
@Composable
private fun LibPager(
    page: Int,
    lastPage: Int,
    onChange: (Int) -> Unit,
) {
    val c = WhTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 上一页
        Text(
            "‹ 上一页",
            color = if (page > 1) c.accent else c.fgFaint.copy(alpha = 0.4f),
            fontSize = 12.5.sp,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = page > 1) { onChange(page - 1) }
                .padding(horizontal = 12.dp, vertical = 7.dp),
        )
        Text(
            "$page / $lastPage",
            color = c.fgDim,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 14.dp),
        )
        // 下一页
        Text(
            "下一页 ›",
            color = if (page < lastPage) c.accent else c.fgFaint.copy(alpha = 0.4f),
            fontSize = 12.5.sp,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = page < lastPage) { onChange(page + 1) }
                .padding(horizontal = 12.dp, vertical = 7.dp),
        )
    }
}

/**
 * 读取本地图片的实际像素尺寸。
 *
 * 已下载的图一定有文件，用它补上缺失的宽高，
 * 避免格子比例回落到固定值而产生留白。
 */
private fun readLocalImageSize(path: String): Pair<Int, Int> {
    if (!path.startsWith("/")) return 0 to 0
    return runCatching {
        val opts = android.graphics.BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        android.graphics.BitmapFactory.decodeFile(path, opts)
        if (opts.outWidth > 0 && opts.outHeight > 0) {
            opts.outWidth to opts.outHeight
        } else 0 to 0
    }.getOrDefault(0 to 0)
}
