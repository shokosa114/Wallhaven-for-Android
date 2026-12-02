package dev.wallhaven.app.ui.screens


import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut


import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.wallhaven.app.data.Wallpaper
import dev.wallhaven.app.ui.ListingState
import dev.wallhaven.app.ui.components.StaggeredWallpaperCell
import dev.wallhaven.app.ui.components.SkeletonBox
import dev.wallhaven.app.ui.components.WallpaperCard
import dev.wallhaven.app.ui.components.formatCount
import dev.wallhaven.app.ui.theme.Accent
import dev.wallhaven.app.ui.theme.WhTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.draw.rotate

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ListingScreen(
    state: ListingState,
    cachedFull: Map<String, String>,
    isFavorite: (String) -> Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onBack: () -> Unit,
    showBack: Boolean,
    onOpen: (Wallpaper, Int) -> Unit,
    onToggleFav: (Wallpaper) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenFilters: () -> Unit,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    onJumpPage: (Int) -> Unit,
    waterfall: Boolean,
    pagedMode: Boolean,
    searchHistory: List<String>,
    onPickHistory: (String) -> Unit,
    onRemoveHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    // 由外层持有，切到详情页再返回时能恢复到原来的滚动位置
    waterfallState: LazyStaggeredGridState,
    gridState: LazyGridState,
    // 搜索框开合状态也由外层持有，便于返回键接管
    showSearch: Boolean,
    onShowSearchChange: (Boolean) -> Unit,
) {
    val c = WhTheme.colors
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val searchFocus = remember { FocusRequester() }

    // 展开搜索框时自动聚焦并弹键盘
    LaunchedEffect(showSearch) {
        if (showSearch) {
            delay(120)
            runCatching { searchFocus.requestFocus() }
            keyboard?.show()
        }
    }

    Column(Modifier.fillMaxSize().background(c.bg)) {
        /* ------------------------- 顶部栏 ------------------------- */
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showBack) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回", tint = c.fg)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    state.title.ifBlank { "壁纸" },
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.fg,
                    maxLines = 1,
                )
                if (state.subtitle.isNotBlank()) {
                    Text(
                        state.subtitle,
                        fontSize = 11.sp,
                        color = c.fgFaint,
                        maxLines = 1,
                    )
                }
            }
            IconButton(onClick = { onShowSearchChange(!showSearch) }) {
                Icon(Icons.Filled.Search, "搜索", tint = c.fgDim)
            }
            // 刷新按钮：加载中旋转，给出明确反馈
            val spin by androidx.compose.animation.core.rememberInfiniteTransition(label = "spin")
                .animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                        animation = androidx.compose.animation.core.tween(
                            900,
                            easing = androidx.compose.animation.core.LinearEasing,
                        ),
                        repeatMode = androidx.compose.animation.core.RepeatMode.Restart,
                    ),
                    label = "spinAngle",
                )
            IconButton(
                onClick = onRefresh,
                enabled = !state.loading,
            ) {
                Icon(
                    Icons.Filled.Refresh,
                    "刷新",
                    tint = if (state.loading) Accent else c.fgDim,
                    modifier = Modifier.rotate(if (state.loading) spin else 0f),
                )
            }
            IconButton(onClick = onOpenFilters) {
                Icon(Icons.Filled.FilterList, "筛选", tint = Accent)
            }
        }

        /* ------------------------- 搜索框 ------------------------- */
        androidx.compose.animation.AnimatedVisibility(visible = showSearch) {
            Column {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 最左边：收起搜索框
                    IconButton(
                        onClick = {
                            onShowSearchChange(false)
                            keyboard?.hide()
                            focusManager.clearFocus()
                        },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            "收起搜索",
                            tint = c.fgDim,
                            modifier = Modifier.size(22.dp),
                        )
                    }

                    TextField(
                        value = query,
                        onValueChange = onQueryChange,
                        placeholder = {
                            Text(
                                "搜索壁纸、标签、作者…",
                                fontSize = 12.sp,
                            )
                        },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(searchFocus),
                        shape = RoundedCornerShape(8.dp),
                        // 键盘回车即搜索
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = { onSubmitSearch() },
                        ),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = c.bg3,
                            unfocusedContainerColor = c.bg3,
                            focusedTextColor = c.fg,
                            unfocusedTextColor = c.fg,
                            cursorColor = Accent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                // 清空输入（有内容时才显示）
                                if (query.isNotEmpty()) {
                                    Icon(
                                        Icons.Filled.Close,
                                        "清空",
                                        tint = c.fgFaint,
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .clickable { onQueryChange("") }
                                            .padding(6.dp),
                                    )
                                }
                                Text(
                                    "搜索",
                                    color = Accent,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { onSubmitSearch() }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                )
                            }
                        },
                    )
                }

                // 搜索历史：仅在有记录且输入框为空时展示
                if (searchHistory.isNotEmpty() && query.isBlank()) {
                    SearchHistoryPanel(
                        history = searchHistory,
                        onPick = { onPickHistory(it) },
                        onRemove = { onRemoveHistory(it) },
                        onClearAll = { onClearHistory() },
                    )
                }
            }
        }

        /* ------------------------- 内容区（含浮动分页） ------------------------- */
        Box(Modifier.weight(1f).fillMaxWidth()) {
            PullToRefreshBox(
                isRefreshing = state.refreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                when {
                    state.items.isEmpty() && state.loading -> GridSkeleton()
                    state.items.isEmpty() && state.error != null -> ErrorState(
                        msg = state.error,
                        onRetry = onRefresh,
                    )
                    state.items.isEmpty() -> EmptyState()
                    waterfall -> WaterfallList(
                        cachedFull = cachedFull,
                        state = state,
                        isFavorite = isFavorite,
                        onOpen = onOpen,
                        onToggleFav = onToggleFav,
                        onLoadMore = onLoadMore,
                        autoLoad = !pagedMode,
                        pagedMode = pagedMode,
                        onPrevPage = onPrevPage,
                        onNextPage = onNextPage,
                        onJumpPage = onJumpPage,
                        scrollState = waterfallState,
                    )
                    else -> UniformGrid(
                        cachedFull = cachedFull,
                        state = state,
                        isFavorite = isFavorite,
                        onOpen = onOpen,
                        onToggleFav = onToggleFav,
                        onLoadMore = onLoadMore,
                        autoLoad = !pagedMode,
                        pagedMode = pagedMode,
                        onPrevPage = onPrevPage,
                        onNextPage = onNextPage,
                        onJumpPage = onJumpPage,
                        scrollState = gridState,
                    )
                }
            }

            /* ---- 无限滚动时的底部加载指示 ---- */
            androidx.compose.animation.AnimatedVisibility(
                visible = !pagedMode && state.loading && state.items.isNotEmpty(),
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp),
            ) {
                Box(
                    Modifier
                        .background(c.bg2.copy(alpha = 0.92f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // 三点跳动，比转圈更轻快，也更贴合「正在拉取」的语义
                        BouncingDots(color = c.accent)
                        Spacer(Modifier.width(8.dp))
                        Text("加载中…", color = c.fgDim, fontSize = 11.5.sp)
                    }
                }
            }
        }
    }
}

/* ===================================================================
   瀑布流（双列错落，按图片真实比例占高）
   =================================================================== */

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WaterfallList(
    cachedFull: Map<String, String>,
    state: ListingState,
    isFavorite: (String) -> Boolean,
    onOpen: (Wallpaper, Int) -> Unit,
    onToggleFav: (Wallpaper) -> Unit,
    onLoadMore: () -> Unit,
    autoLoad: Boolean,
    pagedMode: Boolean,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    onJumpPage: (Int) -> Unit,
    scrollState: LazyStaggeredGridState,
) {
    val gridState = scrollState
    val ctx = androidx.compose.ui.platform.LocalContext.current

    if (autoLoad) {
        LaunchedEffect(gridState) {
            snapshotFlow {
                val last = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                val total = gridState.layoutInfo.totalItemsCount
                total > 0 && last >= total - 4
            }
                .distinctUntilChanged()
                .filter { it }
                .collect { onLoadMore() }
        }
    }

    // 预取策略：只对"已在磁盘缓存"的图做解码预热，绝不发起网络请求。
    //
    // 早期实现直接 loader.execute(w.path)，会在列表滚动时并发下载 6 张全尺寸原图，
    // 与详情页抢同一条带宽 —— 表现为"1MB 的图打开要等很久，网速却跑满"。
    // 现在改成纯本地：命中的图预解码进内存，未命中的等用户真正点开再下载。
    LaunchedEffect(state.items) {
        snapshotFlow {
            gridState.layoutInfo.visibleItemsInfo.map { it.index }
        }
            .distinctUntilChanged()
            .collect { visible ->
                val targets = visible.mapNotNull { state.items.getOrNull(it) }
                withContext(Dispatchers.IO) {
                    targets.take(6).forEach { w ->
                        // 只处理已缓存的，未命中直接跳过（不发请求）
                        if (!dev.wallhaven.app.data.ImageCacheProbe.hasFull(ctx, w.path)) {
                            return@forEach
                        }
                        val req = coil.request.ImageRequest.Builder(ctx)
                            .data(w.path)
                            .size(1080, 1920)
                            .precision(coil.size.Precision.INEXACT)
                            // 关键：禁止网络，只用磁盘/内存里的副本
                            .networkCachePolicy(coil.request.CachePolicy.DISABLED)
                            .build()
                        runCatching {
                            coil.Coil.imageLoader(ctx).execute(req)
                        }
                    }
                }
            }
    }
    LazyVerticalStaggeredGrid(
        state = gridState,
        columns = StaggeredGridCells.Fixed(2),
        modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
        // 底部留白 = 悬浮快捷条 + 主导航条的高度，让最后一行能完整滚出来
        contentPadding = PaddingValues(top = 4.dp, bottom = 104.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalItemSpacing = 7.dp,
    ) {
        itemsIndexed(
            state.items,
            key = { _, w -> w.id },
        ) { idx, w ->
            StaggeredWallpaperCell(
                w = w,
                isFav = isFavorite(w.id),
                onOpen = { onOpen(w, idx) },
                onToggleFav = { onToggleFav(w) },
                thumbOverride = cachedFull[w.id].orEmpty(),
            )
        }

        // 分页控件作为列表最后一项，滚到底部才出现
        if (pagedMode && state.items.isNotEmpty()) {
            item(key = "__pager__", span = StaggeredGridItemSpan.FullLine) {
                BottomPager(
                    page = state.page,
                    lastPage = state.lastPage,
                    total = state.total,
                    onPrev = onPrevPage,
                    onNext = onNextPage,
                    onJump = onJumpPage,
                )
            }
        }
    }
}/* ===================================================================
   等高网格（原布局）
   =================================================================== */

@Composable
private fun UniformGrid(
    cachedFull: Map<String, String>,
    state: ListingState,
    isFavorite: (String) -> Boolean,
    onOpen: (Wallpaper, Int) -> Unit,
    onToggleFav: (Wallpaper) -> Unit,
    onLoadMore: () -> Unit,
    autoLoad: Boolean,
    pagedMode: Boolean,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    onJumpPage: (Int) -> Unit,
    scrollState: LazyGridState,
) {
    val gridState = scrollState

    if (autoLoad) {
        LaunchedEffect(gridState) {
            snapshotFlow {
                val last = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                val total = gridState.layoutInfo.totalItemsCount
                total > 0 && last >= total - 6
            }
                .distinctUntilChanged()
                .filter { it }
                .collect { onLoadMore() }
        }
    }

    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 104.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        items(state.items, key = { it.id }) { w ->
            val idx = state.items.indexOf(w)
            WallpaperCard(
                w = w,
                isFav = isFavorite(w.id),
                onOpen = { onOpen(w, idx) },
                onToggleFav = { onToggleFav(w) },
            )
        }

        if (pagedMode && state.items.isNotEmpty()) {
            item(key = "__pager__", span = { GridItemSpan(maxLineSpan) }) {
                BottomPager(
                    page = state.page,
                    lastPage = state.lastPage,
                    total = state.total,
                    onPrev = onPrevPage,
                    onNext = onNextPage,
                    onJump = onJumpPage,
                )
            }
        }
    }
}

/* ===================================================================
   底部分页控件：附在列表末尾，支持上一页/下一页 + 跳转指定页
   =================================================================== */

@Composable
private fun BottomPager(
    page: Int,
    lastPage: Int,
    total: Long,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onJump: (Int) -> Unit,
) {
    val c = WhTheme.colors
    var showJumpDialog by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 14.dp, bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 统计信息
        Text(
            "第 $page / ${formatCount(lastPage.toLong())} 页 · 共 ${formatCount(total)} 张",
            color = c.fgFaint,
            fontSize = 11.sp,
        )

        Spacer(Modifier.height(8.dp))

        // 翻页胶囊
        Row(
            Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(c.bg2.copy(alpha = 0.92f))
                .padding(horizontal = 4.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PagerBtn("«", page > 1) { onJump(1) }
            PagerBtn("‹", page > 1) { onPrev() }

            // 当前页：点击弹出跳转输入框
            Box(
                Modifier
                    .padding(horizontal = 4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .clickable { showJumpDialog = true }
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            ) {
                Text(
                    "$page",
                    color = Accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Text(
                "/ ${formatCount(lastPage.toLong())}",
                color = c.fgFaint,
                fontSize = 11.sp,
            )

            Spacer(Modifier.width(4.dp))
            PagerBtn("›", page < lastPage) { onNext() }
            PagerBtn("»", page < lastPage) { onJump(lastPage) }
        }

        Spacer(Modifier.height(5.dp))
        Text(
            "点页码可跳转",
            color = c.fgFaint.copy(alpha = 0.7f),
            fontSize = 9.5.sp,
        )
    }

    if (showJumpDialog) {
        PageJumpDialog(
            page = page,
            lastPage = lastPage,
            onDismiss = { showJumpDialog = false },
            onConfirm = { p ->
                showJumpDialog = false
                onJump(p)
            },
        )
    }
}

/**
 * 跳转指定页的输入弹窗。
 *
 * 之前把输入框内联在分页胶囊里，靠 `onFocusChanged` 收起——
 * 但输入框刚出现时本来就没有焦点，回调立刻把编辑态置回 false，
 * 于是点了等于没点。改成独立 Dialog，进入即自动聚焦并弹数字键盘。
 */
@Composable
private fun PageJumpDialog(
    page: Int,
    lastPage: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val c = WhTheme.colors
    var text by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    fun submit() {
        val p = text.toIntOrNull()
        if (p != null) {
            keyboard?.hide()
            onConfirm(p.coerceIn(1, lastPage))
        } else {
            onDismiss()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 40.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(c.bg2)
                    .border(
                        1.dp,
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.16f),
                                Color.White.copy(alpha = 0.04f),
                            )
                        ),
                        RoundedCornerShape(22.dp),
                    ),
            ) {
                Column(
                    Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "跳转到指定页",
                        color = c.fg,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "共 ${formatCount(lastPage.toLong())} 页，当前第 $page 页",
                        color = c.fgFaint,
                        fontSize = 11.sp,
                    )

                    Spacer(Modifier.height(14.dp))

                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.bg3.copy(alpha = 0.7f))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicTextField(
                            value = text,
                            onValueChange = { v -> text = v.filter { it.isDigit() }.take(6) },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = Accent,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                            ),
                            cursorBrush = SolidColor(Accent),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = androidx.compose.ui.text.input.ImeAction.Go,
                            ),
                            keyboardActions = KeyboardActions(onGo = { submit() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester),
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.bg3.copy(alpha = 0.7f))
                                .clickable(onClick = onDismiss)
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("取消", color = c.fgDim, fontSize = 13.sp)
                        }
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Accent.copy(alpha = if (text.isBlank()) 0.25f else 0.9f))
                                .clickable(enabled = text.isNotBlank()) { submit() }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "跳转",
                                color = if (text.isBlank()) c.fgFaint else Color(0xFF121317),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }

    // 弹窗出现后立即聚焦并弹出键盘
    LaunchedEffect(Unit) {
        delay(120)
        focusRequester.requestFocus()
        keyboard?.show()
    }
}

@Composable
private fun PagerBtn(label: String, enabled: Boolean, onClick: () -> Unit) {
    val c = WhTheme.colors
    Box(
        Modifier
            .size(width = 30.dp, height = 26.dp)
            .clip(RoundedCornerShape(999.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (enabled) c.fgDim else c.fgFaint.copy(alpha = 0.3f),
            fontSize = 13.sp,
        )
    }
}

/* ===================================================================
   占位与提示
   =================================================================== */

/**
 * 加载占位。
 *
 * 这里刻意**不用 LazyColumn** —— 骨架屏只是静态预览，
 * 用可滚动容器会让左右两列在数据回来前各自独立滑动，观感很怪。
 * 改成固定排布并裁掉超出屏幕的部分，加载中完全不可滑动。
 */
@Composable
private fun GridSkeleton() {
    // 全局共享的流光相位，让所有占位块同步呼吸
    val transition = rememberInfiniteTransition(label = "skeleton")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1300, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "phase",
    )

    Row(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        repeat(2) { col ->
            Column(
                Modifier
                    .weight(1f)
                    .padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                repeat(6) { i ->
                    val h = if (col == 0) 150 + (i % 3) * 40 else 130 + ((i + 1) % 3) * 45
                    // 每块错开相位，形成波浪式流动
                    val p = ((phase + i * 0.12f + col * 0.2f) % 1f)
                    ShimmerBlock(Modifier.fillMaxWidth().height(h.dp), p)
                }
            }
        }
    }
}

/** 单个流光占位块 */
@Composable
private fun ShimmerBlock(modifier: Modifier, phase: Float) {
    val c = WhTheme.colors
    val base = c.bg3
    val highlight = if (c.isDark) c.bg4 else Color.White
    // 高光带从左侧扫到右侧
    val start = (phase * 1.6f) - 0.3f
    Box(
        modifier
            .clip(RoundedCornerShape(8.dp))
            .background(
                Brush.linearGradient(
                    colorStops = arrayOf(
                        0f to base,
                        start.coerceIn(0f, 0.9f) to base,
                        (start + 0.18f).coerceIn(0.05f, 1f) to highlight.copy(alpha = if (c.isDark) 0.55f else 0.95f),
                        (start + 0.36f).coerceIn(0.1f, 1f) to base,
                        1f to base,
                    )
                )
            )
    )
}

/** 三个依次跳动的小圆点 */
@Composable
private fun BouncingDots(
    color: Color,
    modifier: Modifier = Modifier,
    dotSize: Dp = 5.dp,
) {
    val transition = rememberInfiniteTransition(label = "dots")
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        repeat(3) { i ->
            val offset by transition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(700, delayMillis = i * 130, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "dot$i",
            )
            Box(
                Modifier
                    .padding(horizontal = 1.5.dp)
                    .offset(y = (-3 * offset).dp)
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(color.copy(alpha = 0.45f + 0.55f * offset))
            )
        }
    }
}

@Composable
private fun EmptyState() {
    val c = WhTheme.colors
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("没有符合条件的结果", color = c.fgDim, fontSize = 14.sp)
            Spacer(Modifier.height(6.dp))
            Text("试试放宽筛选条件", color = c.fgFaint, fontSize = 12.sp)
        }
    }
}

@Composable
private fun ErrorState(msg: String, onRetry: () -> Unit) {
    val c = WhTheme.colors
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("加载失败", color = Color(0xFFE87373), fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Text(msg, color = c.fgFaint, fontSize = 11.5.sp, maxLines = 3)
            Spacer(Modifier.height(12.dp))
            Button(onClick = onRetry) { Text("重试") }
        }
    }
}

/** 搜索历史面板：每条右侧有删除按钮，顶部有清空全部 */
@Composable
private fun SearchHistoryPanel(
    history: List<String>,
    onPick: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClearAll: () -> Unit,
) {
    val c = WhTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 6.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(c.bg2)
            .padding(vertical = 8.dp),
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "搜索历史",
                color = c.fgFaint,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.weight(1f))
            Text(
                "清空全部",
                color = c.fgFaint,
                fontSize = 10.5.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onClearAll)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }

        Spacer(Modifier.height(2.dp))

        LazyColumn(Modifier.heightIn(max = 220.dp)) {
            items(history, key = { it }) { q ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onPick(q) }
                        .padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.Search,
                        null,
                        tint = c.fgFaint,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        q,
                        color = c.fgDim,
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    // 单条删除
                    Icon(
                        Icons.Filled.Close,
                        "删除该记录",
                        tint = c.fgFaint.copy(alpha = 0.7f),
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .clickable { onRemove(q) }
                            .padding(5.dp),
                    )
                }
            }
        }
    }
}
