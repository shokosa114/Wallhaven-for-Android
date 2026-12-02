package dev.wallhaven.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.wallhaven.app.WallhavenApp
import dev.wallhaven.app.data.Tag
import dev.wallhaven.app.data.Thumbs
import dev.wallhaven.app.data.Wallpaper
import dev.wallhaven.app.ui.DetailViewModel
import dev.wallhaven.app.ui.LibraryViewModel
import dev.wallhaven.app.ui.ListingMode
import dev.wallhaven.app.ui.ListingViewModel
import dev.wallhaven.app.ui.SettingsViewModel
import dev.wallhaven.app.ui.TagViewModel
import dev.wallhaven.app.ui.VmFactory
import dev.wallhaven.app.ui.components.FilterSheet
import dev.wallhaven.app.ui.components.LiquidGlassCard
import dev.wallhaven.app.ui.components.LiquidGlassPill
import dev.wallhaven.app.ui.theme.Accent
import dev.wallhaven.app.ui.theme.WhTheme
import dev.wallhaven.app.ui.theme.WallhavenTheme
import dev.wallhaven.app.util.WallpaperActions
import dev.wallhaven.app.util.toast
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.delay
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.ui.text.style.TextOverflow

@Composable
fun AppRoot(
    factory: VmFactory,
    themePref: String,
    pendingQuery: String?,
    onQueryConsumed: () -> Unit,
    pendingShareId: String? = null,
    onShareConsumed: () -> Unit = {},
) {
    val dark = when (themePref) {
        "light" -> false
        "system" -> isSystemInDarkTheme()
        else -> true   // 默认深色
    }

    WallhavenTheme(darkTheme = dark) {
        AppContent(
            factory = factory,
            themePref = themePref,
            pendingQuery = pendingQuery,
            onQueryConsumed = onQueryConsumed,
            pendingShareId = pendingShareId,
            onShareConsumed = onShareConsumed,
        )
    }
}

private sealed interface Screen {
    data object Main : Screen
    data object Tags : Screen
    data object Library : Screen
    data object Settings : Screen

    /**
     * 详情页。origin 记录打开它的来源，返回时回到对应界面，
     * 而不是一律跳回主页。
     */
    data class Detail(
        val index: Int,
        val items: List<Wallpaper>,
        val origin: Origin = Origin.MAIN,
    ) : Screen

    enum class Origin { MAIN, LIBRARY }
}

@Composable
private fun AppContent(
    factory: VmFactory,
    themePref: String,
    pendingQuery: String?,
    onQueryConsumed: () -> Unit,
    pendingShareId: String? = null,
    onShareConsumed: () -> Unit = {},
) {
    val ctx = LocalContext.current
    val c = WhTheme.colors
    val scope = rememberCoroutineScope()

    val listingVm: ListingViewModel = viewModel(factory = factory)
    val detailVm: DetailViewModel = viewModel(factory = factory)
    val libraryVm: LibraryViewModel = viewModel(factory = factory)
    val tagVm: TagViewModel = viewModel(factory = factory)
    val settingsVm: SettingsViewModel = viewModel(factory = factory)

    val listing by listingVm.state.collectAsStateWithLifecycle()
    val filters by listingVm.filters.collectAsStateWithLifecycle()
    val detail by detailVm.state.collectAsStateWithLifecycle()
    val isFav by detailVm.isFav.collectAsStateWithLifecycle()

    val favs by libraryVm.favorites.collectAsStateWithLifecycle(initialValue = emptyList())
    val hist by libraryVm.history.collectAsStateWithLifecycle(initialValue = emptyList())
    val downloaded by libraryVm.downloads.collectAsStateWithLifecycle(initialValue = emptyList())
    val downloadTasks by libraryVm.downloadTasks.collectAsStateWithLifecycle(initialValue = emptyMap())
    val searchHistory by listingVm.searchHistory.collectAsStateWithLifecycle(initialValue = emptyList())
    val tagState by tagVm.state.collectAsStateWithLifecycle()
    val apiKey by settingsVm.apiKey.collectAsStateWithLifecycle(initialValue = "")
    val useMirror by settingsVm.useMirror.collectAsStateWithLifecycle(initialValue = true)
    val activeHost by settingsVm.activeHost.collectAsStateWithLifecycle(
        initialValue = dev.wallhaven.app.data.Mirror.PRIMARY
    )
    val adultUnlock by settingsVm.adultUnlock.collectAsStateWithLifecycle(initialValue = false)
    val layoutMode by settingsVm.layoutMode.collectAsStateWithLifecycle(initialValue = "waterfall")
    val checkingUpdate by settingsVm.checking.collectAsStateWithLifecycle(initialValue = false)
    val libLayout by settingsVm.libLayout.collectAsStateWithLifecycle(initialValue = "waterfall")
    val libListView by settingsVm.libListView.collectAsStateWithLifecycle(initialValue = false)
    val favCfg by libraryVm.favCfg.collectAsStateWithLifecycle()
    val histCfg by libraryVm.histCfg.collectAsStateWithLifecycle()
    val dlCfg by libraryVm.dlCfg.collectAsStateWithLifecycle()
    // 用 ordinal 存 Int：enum 直接进 rememberSaveable 依赖自动 Saver，
    // 换成 Int 更稳妥，也便于跨进程恢复
    var libTabOrd by rememberSaveable { mutableIntStateOf(0) }
    val libTab = dev.wallhaven.app.ui.screens.LibTab.entries.getOrElse(libTabOrd) {
        dev.wallhaven.app.ui.screens.LibTab.FAVORITES
    }
    val cacheLimitMb by settingsVm.cacheLimitMb.collectAsStateWithLifecycle(initialValue = 5120)
    // 收藏页滚动状态放这里：LibraryScreen 从详情返回会被重建，
    // 状态挂在 AppRoot 上才能真正保持位置。
    // 三个 tab 各持一套，互不干扰（否则在记录里滚到某图，切到收藏也会跳到同一位置）。
    val favListState = rememberLazyListState()
    val favWaterfallState = rememberLazyStaggeredGridState()
    val favGridState = rememberLazyGridState()
    val histListState = rememberLazyListState()
    val histWaterfallState = rememberLazyStaggeredGridState()
    val histGridState = rememberLazyGridState()
    val dlListState = rememberLazyListState()
    val dlWaterfallState = rememberLazyStaggeredGridState()
    val dlGridState = rememberLazyGridState()
    // 已缓存原图的 id -> url 映射：命中时缩略图直接改用原图，更清晰
    val cachedFullMap by listingVm.cachedFull.collectAsStateWithLifecycle()
    val libCachedFull by libraryVm.cachedFull.collectAsStateWithLifecycle()

    // 每 10 秒静默扫描一次缓存，命中数变化时才更新
    LaunchedEffect(Unit) { listingVm.startCacheWatch(ctx) }

    // 收藏/记录 也走同样的自动扫描，无需手动点刷新。
    // 用 rememberUpdatedState 捕获最新列表，避免闭包持有旧值。
    val favsSnapshot by rememberUpdatedState(favs)
    val histSnapshot by rememberUpdatedState(hist)
    LaunchedEffect(Unit) {
        while (true) {
            delay(10_000)
            val pairs = mutableListOf<Pair<String, String>>()
            favsSnapshot.forEach { pairs.add(it.id to it.path) }
            histSnapshot.forEach { pairs.add(it.id to it.path) }
            if (pairs.isNotEmpty()) libraryVm.scanLibraryCache(ctx, pairs)
        }
    }
    val blocklist by settingsVm.blocklist.collectAsStateWithLifecycle(initialValue = emptyList())

    var cacheSizeBytes by remember { mutableStateOf(0L) }

    var lastBackupPath by remember { mutableStateOf("") }
    var showImportDialog by remember { mutableStateOf(false) }
    // SAF 导出：暂存内容，等用户选好位置后写入
    var pendingBackupText by remember { mutableStateOf("") }


    // 待导入的备份内容，读到后先弹确认，用户点确定才真正写入
    var pendingImport by remember { mutableStateOf<String?>(null) }
    var pendingImportName by remember { mutableStateOf("") }

    val openDoc = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            ctx.contentResolver.openInputStream(uri)?.use {
                it.readBytes().toString(Charsets.UTF_8)
            }.orEmpty()
        }.onSuccess { text ->
            if (text.isBlank()) {
                ctx.toast("文件为空")
            } else {
                pendingImport = text
                pendingImportName = uri.lastPathSegment ?: "备份文件"
            }
        }.onFailure { ctx.toast("读取失败：${it.message}") }
    }
    val createDoc = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.CreateDocument(
            "application/json"
        )
    ) { uri ->
        if (uri == null) {
            ctx.toast("已取消导出")
        } else {
            runCatching {
                ctx.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(pendingBackupText.toByteArray())
                }
            }.onSuccess {
                lastBackupPath = uri.toString()
                ctx.toast("已导出到所选位置")
            }.onFailure { ctx.toast("写入失败：${it.message}") }
        }
        pendingBackupText = ""
    }
    val tagHistory by settingsVm.tagSearchHistory.collectAsStateWithLifecycle(initialValue = emptyList())
    val pageMode by settingsVm.pageMode.collectAsStateWithLifecycle(initialValue = "infinite")
    val currentMode by listingVm.modeFlow.collectAsStateWithLifecycle()

    var screen by remember { mutableStateOf<Screen>(Screen.Main) }
    var tab by remember { mutableIntStateOf(0) }
    var showFilter by remember { mutableStateOf(false) }
    // 搜索框状态提升到这里，返回键才能接管
    var showSearch by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }

    // ---------- 口令分享 ----------
    // 收到口令后先弹确认，用户同意才加载并跳转详情页
    var shareConfirmId by remember { mutableStateOf<String?>(null) }

    // pendingShareId 由 Activity 持有，这里同步到本地状态以驱动弹窗
    LaunchedEffect(pendingShareId) {
        if (pendingShareId != null) shareConfirmId = pendingShareId
    }

    shareConfirmId?.let { sid ->
        val sc = WhTheme.colors
        androidx.compose.material3.AlertDialog(
            onDismissRequest = {
                shareConfirmId = null
                onShareConsumed()
            },
            title = { Text("打开分享的壁纸", color = sc.fg, fontSize = 15.sp) },
            text = {
                Text(
                    "检测到口令，是否跳转到这张壁纸的详情页？",
                    color = sc.fgDim, fontSize = 12.5.sp,
                )
            },
            confirmButton = {
                Text(
                    "打开",
                    color = sc.accent,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .clickable {
                            shareConfirmId = null
                            onShareConsumed()
                            // 立即跳转：先放占位对象，详情在后台加载后自动刷新
                            val w = detailVm.openById(sid)
                            screen = Screen.Detail(0, listOf(w))
                            tab = 0
                        }
                        .padding(8.dp),
                )
            },
            dismissButton = {
                Text(
                    "取消",
                    color = sc.fgDim,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .clickable {
                            shareConfirmId = null
                            onShareConsumed()
                        }
                        .padding(8.dp),
                )
            },
            containerColor = sc.bg2,
        )
    }
    LaunchedEffect(screen) {
        if (screen is Screen.Settings) {
            cacheSizeBytes = withContext(Dispatchers.IO) {
                (ctx.applicationContext as WallhavenApp).imageCacheSize()
            }
        }
    }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current

    // 滚动位置由外层持有：进入详情页时列表被销毁，状态仍保留，返回时自动复原。
    // 但切换栏目（最新/热门/标签/搜索）或改动筛选时必须重置到顶部，
    // 否则会继承上一个列表的滚动进度，看到的是毫无关联的位置。
    val listKey = remember(currentMode, filters) { Any() }
    val waterfallScroll = remember(listKey) { LazyStaggeredGridState() }
    val gridScroll = remember(listKey) { LazyGridState() }
    val favIds = remember(favs) { favs.map { it.id }.toSet() }

    LaunchedEffect(Unit) {
        // 等筛选条件读入后再请求首屏，否则第一批会用默认条件
        listingVm.awaitFiltersReady()
        listingVm.openMode(ListingMode.LATEST)
        // 启动时读取本地已下载清单
        libraryVm.refreshDownloads(ctx)
    }

    LaunchedEffect(pendingQuery) {
        if (!pendingQuery.isNullOrBlank()) {
            query = pendingQuery
            listingVm.openMode(ListingMode.SEARCH, query = pendingQuery)
            onQueryConsumed()
        }
    }

    // 模式切换后重置到第 1 页，避免分页/瀑布流残留多页数据
    var lastPageMode by remember { mutableStateOf(pageMode) }
    LaunchedEffect(pageMode) {
        if (pageMode != lastPageMode) {
            lastPageMode = pageMode
            listingVm.resetToFirstPage()
        }
    }

    /* ------------------------------------------------------------
       返回键逐层处理：
         1. 筛选面板打开 → 关面板
         2. 详情页 → 回列表（保留原列表状态）
         3. 标签 / 收藏 / 设置 → 回浏览页
         4. 浏览页 → 允许系统退出
       ------------------------------------------------------------ */
    BackHandler(enabled = showFilter) { showFilter = false }

    // 搜索框打开时，返回键先关闭它
    BackHandler(enabled = !showFilter && showSearch) {
        showSearch = false
        keyboard?.hide()
    }

    BackHandler(enabled = !showFilter && !showSearch && screen is Screen.Detail) {
        // 按来源返回：从收藏打开就回收藏，从浏览打开才回浏览
        val origin = (screen as? Screen.Detail)?.origin ?: Screen.Origin.MAIN
        screen = when (origin) {
            Screen.Origin.LIBRARY -> Screen.Library
            else -> Screen.Main
        }
        if (origin == Screen.Origin.MAIN) tab = 0
    }

    BackHandler(
        enabled = !showFilter && !showSearch && !(screen is Screen.Detail) && screen !is Screen.Main
    ) {
        screen = Screen.Main
        tab = 0
    }

    // 浏览页内部（搜索 / 标签 / 排行榜等）也能返回上一步
    BackHandler(
        enabled = !showFilter && !showSearch && screen is Screen.Main && listingVm.canGoBack()
    ) {
        listingVm.goBack()
    }


    // 左右滑动切换四个主标签
    val tabCount = 4
    fun switchTab(target: Int) {
        if (target !in 0 until tabCount) return
        if (target == tab) return
        // 轻微震动反馈：确认已切换到下一栏目
        // VIBRATOR_SERVICE 在 API 31+ 弃用，但 minSdk 24 仍需兼容，这里保留旧 API
        @Suppress("DEPRECATION")
        runCatching {
            val vb = ctx.getSystemService(android.content.Context.VIBRATOR_SERVICE)
                as? android.os.Vibrator
            vb?.vibrate(
                android.os.VibrationEffect.createOneShot(
                    18,
                    android.os.VibrationEffect.DEFAULT_AMPLITUDE
                )
            )
        }
        tab = target
        screen = when (target) {
            0 -> Screen.Main
            1 -> { tagVm.load("popular"); Screen.Tags }
            2 -> Screen.Library
            else -> Screen.Settings
        }
    }

    val swipeModifier = Modifier.pointerInput(tab, screen) {
        // 只在主标签页之间生效；详情页与筛选面板不拦截
        if (screen is Screen.Detail) return@pointerInput
        var dragX = 0f
        detectHorizontalDragGestures(
            onDragStart = { dragX = 0f },
            onDragEnd = {
                val threshold = 120f
                if (dragX < -threshold) switchTab(tab + 1)
                else if (dragX > threshold) switchTab(tab - 1)
                dragX = 0f
            },
            onHorizontalDrag = { _, delta -> dragX += delta },
        )
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(c.bg)
            .statusBarsPadding(),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .then(swipeModifier)
                // 让底栏能采样到这里的真实内容
                
        ) {
            // 页面切换过渡：按方向做淡入 + 轻微位移
            androidx.compose.animation.AnimatedContent(
                targetState = screen,
                transitionSpec = {
                    val forward = targetState.tabOrder() >= initialState.tabOrder()
                    val dir = if (forward) 1 else -1
                    (
                        androidx.compose.animation.fadeIn(
                            animationSpec = androidx.compose.animation.core.tween(180)
                        ) + androidx.compose.animation.slideInHorizontally(
                            animationSpec = androidx.compose.animation.core.tween(
                                300,
                                easing = androidx.compose.animation.core.FastOutSlowInEasing
                            ),
                            initialOffsetX = { full -> full / 3 * dir }
                        )
                    ).togetherWith(
                        androidx.compose.animation.fadeOut(
                            animationSpec = androidx.compose.animation.core.tween(160)
                        ) + androidx.compose.animation.slideOutHorizontally(
                            animationSpec = androidx.compose.animation.core.tween(
                                300,
                                easing = androidx.compose.animation.core.FastOutSlowInEasing
                            ),
                            targetOffsetX = { full -> -full / 3 * dir }
                        )
                    )
                },
                label = "screen",
            ) { target ->
            when (val s = target) {
                    Screen.Main -> ListingScreen(
                        state = listing,
                        cachedFull = cachedFullMap,
                        isFavorite = { it in favIds },
                        query = query,
                        onQueryChange = { query = it },
                        onSubmitSearch = {
                            if (query.isBlank()) {
                                listingVm.openMode(ListingMode.LATEST)
                            } else {
                                // 记录搜索历史 + 收起搜索框 + 隐藏键盘
                                listingVm.addSearchHistory(query)
                                listingVm.openMode(ListingMode.SEARCH, query = query)
                                showSearch = false
                                keyboard?.hide()
                            }
                        },
                        onBack = {},
                        showBack = false,
                        onOpen = { w, idx ->
                            detailVm.load(w)
                            screen = Screen.Detail(idx, listing.items, Screen.Origin.MAIN)
                        },
                        onToggleFav = { w ->
                            scope.launch {
                                val added = WallhavenApp.instance.prefs.toggleFavorite(w)
                                ctx.toast(if (added) "已加入收藏" else "已取消收藏")
                            }
                        },
                        onRefresh = listingVm::refresh,
                        onLoadMore = listingVm::loadMore,
                        onOpenFilters = { showFilter = true },
                        onPrevPage = { listingVm.gotoPage(listing.page - 1) },
                        onNextPage = { listingVm.gotoPage(listing.page + 1) },
                        onJumpPage = { p -> listingVm.gotoPage(p) },
                        waterfall = layoutMode != "grid",
                        pagedMode = pageMode == "paged",
                        searchHistory = searchHistory,
                        onPickHistory = { q ->
                            query = q
                            listingVm.addSearchHistory(q)
                            listingVm.openMode(ListingMode.SEARCH, query = q)
                        },
                        onRemoveHistory = { q -> listingVm.removeSearchHistory(q) },
                        onClearHistory = { listingVm.clearSearchHistory() },
                        waterfallState = waterfallScroll,
                        gridState = gridScroll,
                        showSearch = showSearch,
                        onShowSearchChange = { showSearch = it },
                    )

                    Screen.Tags -> TagsScreen(
                        state = tagState,
                        onLoad = tagVm::load,
                        onSearch = { q ->
                            settingsVm.addTagSearchHistory(q)
                            tagVm.search(q)
                        },
                        onTagClick = { t: Tag ->
                            listingVm.openMode(ListingMode.TAG, tag = t.name, tagId = t.id)
                            screen = Screen.Main
                            tab = 0
                        },
                        onCategoryClick = { name -> tagVm.search(name) },
                        tagHistory = tagHistory,
                        onRemoveTagHistory = { settingsVm.removeTagSearchHistory(it) },
                        onClearTagHistory = { settingsVm.clearTagSearchHistory() },
                    )

                    Screen.Library -> LibraryScreen(
                        listState = when (libTab) {
                            dev.wallhaven.app.ui.screens.LibTab.FAVORITES -> favListState
                            dev.wallhaven.app.ui.screens.LibTab.HISTORY -> histListState
                            else -> dlListState
                        },
                        waterfallState = when (libTab) {
                            dev.wallhaven.app.ui.screens.LibTab.FAVORITES -> favWaterfallState
                            dev.wallhaven.app.ui.screens.LibTab.HISTORY -> histWaterfallState
                            else -> dlWaterfallState
                        },
                        gridState = when (libTab) {
                            dev.wallhaven.app.ui.screens.LibTab.FAVORITES -> favGridState
                            dev.wallhaven.app.ui.screens.LibTab.HISTORY -> histGridState
                            else -> dlGridState
                        },
                        cachedFull = libCachedFull,
                        onRefreshCache = {
                            // 只重算缓存映射，不动列表数据与滚动位置
                            libraryVm.scanLibraryCache(
                                ctx,
                                mutableListOf<Pair<String, String>>().apply {
                                    favs.forEach { add(it.id to it.path) }
                                    hist.forEach { add(it.id to it.path) }
                                },
                            )
                        },
                        tab = libTab,
                        onTabChange = { libTabOrd = it.ordinal },
                        // 收藏页最左/最右继续滑动：切到相邻的顶层页面
                        onExitLeft = { tab = 1; screen = Screen.Tags; tagVm.load("popular") },
                        onExitRight = { tab = 3; screen = Screen.Settings },
                        favorites = favs.map {
                            LibItem(
                                it.id, it.thumb, it.resolution, it.path,
                                width = it.width, height = it.height,
                                bytes = it.fileSize,
                                at = it.at,
                            )
                        },
                        history = hist.map {
                            LibItem(
                                it.id, it.thumb, it.resolution, it.path,
                                width = it.width, height = it.height,
                                bytes = it.fileSize,
                                at = it.at,
                            )
                        },
                        downloads = downloaded.map {
                            val local = dev.wallhaven.app.data.Downloads
                                .localFile(ctx, it).absolutePath
                            LibItem(
                                id = it.id,
                                thumb = local,
                                resolution = it.resolution,
                                path = local,
                                bytes = it.bytes,
                                width = it.width,
                                height = it.height,
                                favorites = 0,
                                at = it.at,
                            )
                        },
                        tasks = downloadTasks.values.toList(),
                        isFavorite = { it in favIds },
                        // 收藏页跟随主页布局设置（用户要求两者一致）
                        libLayout = layoutMode,
                        pageMode = pageMode,
                        favCfg = favCfg,
                        histCfg = histCfg,
                        dlCfg = dlCfg,
                        onLayoutChange = { settingsVm.setLibLayout(it) },
                        onFavListChange = { libraryVm.setFavList(it) },
                        onHistListChange = { libraryVm.setHistList(it) },
                        onDlListChange = { libraryVm.setDlList(it) },
                        onFavSortChange = { libraryVm.setFavSort(it) },
                        onHistSortChange = { libraryVm.setHistSort(it) },
                        onDlSortChange = { libraryVm.setDlSort(it) },
                        onFavManualChange = { libraryVm.setFavManual(it) },
                        onHistManualChange = { libraryVm.setHistManual(it) },
                        onFavLockedChange = { libraryVm.setFavLocked(it) },
                        onHistLockedChange = { libraryVm.setHistLocked(it) },
                        onOpen = { list, idx ->
                            val items = list.map {
                                Wallpaper(
                                    id = it.id,
                                    resolution = it.resolution,
                                    thumbs = Thumbs(small = it.thumb, original = it.thumb),
                                    path = it.path,
                                )
                            }
                            items.getOrNull(idx)?.let { w ->
                                detailVm.load(w)
                                screen = Screen.Detail(idx, items, Screen.Origin.LIBRARY)
                            }
                        },
                        onToggleFav = { lib -> libraryVm.toggle(lib) },
                        onDeleteFavorites = { ids -> libraryVm.deleteFavorites(ids) },
                        onDeleteHistory = { ids -> libraryVm.deleteHistory(ids) },
                        onDeleteDownloads = { ids, withFiles ->
                            scope.launch {
                                if (withFiles) {
                                    libraryVm.deleteDownloads(ctx, ids)
                                } else {
                                    libraryVm.removeDownloadRecords(ids)
                                }
                            }
                        },
                        onDismissTask = { id -> libraryVm.dismissDownload(id) },
                        onClearFinished = { libraryVm.clearFinishedDownloads() },
                    )

                    Screen.Settings -> SettingsScreen(
                        apiKey = apiKey,
                        theme = themePref,
                        useMirror = useMirror,
                        activeHost = activeHost,
                        adultUnlocked = adultUnlock,
                        blocklist = blocklist,
                        cacheLimitMb = cacheLimitMb,
                        cacheSizeBytes = cacheSizeBytes,
                        lastBackupPath = lastBackupPath,
                        onBlocklistChange = { settingsVm.setBlocklist(it) },
                        onCacheLimitChange = {
                            settingsVm.setCacheLimitMb(it)
                            (ctx.applicationContext as WallhavenApp).updateCacheLimit(it)
                        },
                        onClearCache = {
                            (ctx.applicationContext as WallhavenApp).clearImageCache()
                            cacheSizeBytes = 0L
                            ctx.toast("缓存已清空")
                        },
                        onExport = {
                            // 只生成文本，由 SAF 直接写入用户选择的位置；
                            // 用户取消时不会残留任何本地文件
                            pendingBackupText = ""
                            settingsVm.buildBackup(ctx) { r ->
                                r.onSuccess { text ->
                                    if (text.isBlank()) {
                                        ctx.toast("导出失败")
                                    } else {
                                        pendingBackupText = text
                                        createDoc.launch(
                                            dev.wallhaven.app.data.Backup.defaultName()
                                        )
                                    }
                                }.onFailure { ctx.toast("导出失败：${it.message}") }
                            }
                        },
                        onImport = { openDoc.launch(arrayOf("application/json", "application/octet-stream", "*/*")) },
                        onDeleteExport = {
                            if (lastBackupPath.isNotBlank()) {
                                runCatching { java.io.File(lastBackupPath).delete() }
                                lastBackupPath = ""
                                ctx.toast("已删除备份文件")
                            }
                        },
                        layoutMode = layoutMode,
                        pageMode = pageMode,
                        onSaveApiKey = {
                            settingsVm.setApiKey(it)
                            ctx.toast(if (it.isBlank()) "已清除" else "已保存")
                        },
                        onThemeChange = settingsVm::setTheme,
                        onMirrorChange = settingsVm::setUseMirror,
                        onHostChange = { settingsVm.setActiveHost(it) },
                        onAdultUnlockChange = { settingsVm.setAdultUnlock(it) },
                        onLayoutModeChange = { settingsVm.setLayoutMode(it) },
                        onPageModeChange = { settingsVm.setPageMode(it) },
                        onClearAll = {
                            libraryVm.clearFavorites()
                            libraryVm.clearHistory()
                            ctx.toast("已清空本地数据")
                        },
                        checking = checkingUpdate,
                        onCheckUpdate = { cb -> settingsVm.checkUpdate(cb) },
                        onOpenUrl = { WallpaperActions.openUrl(ctx, it) },
                    )

                    is Screen.Detail -> {
                        val shown = detail.wallpaper
                        DetailScreen(
                            items = s.items,
                            startIndex = s.index,
                            detail = shown,
                            isFav = isFav,
                            loadingDetail = detail.loading,
                            onBack = {
                                screen = when (s.origin) {
                                    Screen.Origin.LIBRARY -> Screen.Library
                                    else -> { tab = 0; Screen.Main }
                                }
                            },
                            onPageChanged = { w -> detailVm.load(w) },
                            onToggleFav = {
                                detailVm.toggleFav()
                                ctx.toast("已更新收藏")
                            },
                            onDownload = { w ->
                                libraryVm.startDownload(
                                    ctx = ctx,
                                    id = w.id,
                                    url = w.path,
                                    thumb = w.bestThumb,
                                    width = w.width,
                                    height = w.height,
                                    resolution = w.resolution,
                                )
                                ctx.toast("已加入下载，进度见「收藏 → 已下载」")
                            },
                            onSetWallpaper = { w ->
                                scope.launch {
                                    ctx.toast("正在设置壁纸…")
                                    WallpaperActions.setWallpaper(ctx, w.path)
                                        .onSuccess { ctx.toast("壁纸已设置") }
                                        .onFailure { ctx.toast("设置失败：${it.message}") }
                                }
                            },
                            onShare = { w ->
                                // 口令分享：复制口令，对方打开 App 即弹窗跳转
                                val code = dev.wallhaven.app.data.ShareCode.encode(w.id)
                                val cm = ctx.getSystemService(
                                    android.content.Context.CLIPBOARD_SERVICE
                                ) as android.content.ClipboardManager
                                cm.setPrimaryClip(
                                    android.content.ClipData.newPlainText("wallhaven", code)
                                )
                                ctx.toast("口令已复制：$code")
                            },
                            onOpenSource = { WallpaperActions.openUrl(ctx, it) },
                            onTagClick = { _, name ->
                                listingVm.openMode(ListingMode.TAG, tag = name)
                                screen = Screen.Main
                                tab = 0
                            },
                            onColorClick = { hex ->
                                listingVm.applyFilters(filters.copy(colors = setOf(hex)))
                                screen = Screen.Main
                                tab = 0
                            },
                            onSimilar = {
                                scope.launch {
                                    detailVm.similar { list ->
                                        if (list.isEmpty()) {
                                            ctx.toast("没有找到相似壁纸")
                                        } else {
                                            // 直接切到浏览界面展示结果
                                            val cur = detail.wallpaper
                                            listingVm.showExternalResults(
                                                list = list,
                                                title = "相似壁纸",
                                                subtitle = cur?.resolution ?: "",
                                                query = cur?.let { "like:${it.id}" } ?: "",
                                            )
                                            screen = Screen.Main
                                            tab = 0
                                        }
                                    }
                                }
                            },
                            onAuthorClick = { username ->
                                listingVm.openAuthor(username)
                                screen = Screen.Main
                                tab = 0
                            },
                            onCopyLink = { w ->
                                val cm = ctx.getSystemService(
                                    android.content.Context.CLIPBOARD_SERVICE
                                ) as android.content.ClipboardManager
                                cm.setPrimaryClip(
                                    android.content.ClipData.newPlainText(
                                        "wallhaven",
                                        w.path
                                    )
                                )
                                ctx.toast("已复制图片链接")
                            },
                        )
                    }
            }
            }

            AnimatedVisibility(
                visible = screen !is Screen.Detail,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding(),
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                BottomBar(
                    current = when (screen) {
                        Screen.Main -> tab
                        Screen.Tags -> 1
                        Screen.Library -> 2
                        Screen.Settings -> 3
                        else -> 0
                    },
                    favCount = favs.size,
                    activeMode = currentMode,
                    onSelect = { i -> switchTab(i) },
                    onQuick = { mode ->
                        tab = 0
                        screen = Screen.Main
                        listingVm.openMode(mode)
                    },
                )
            }
        }

        // 导入二次确认：明确告知合并规则
        pendingImport?.let { text ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { pendingImport = null },
                title = { Text("确认导入配置？", color = c.fg, fontSize = 15.sp) },
                text = {
                    Text(
                        "来自：$pendingImportName\n\n" +
                            "· 收藏与浏览记录：追加合并，不覆盖现有数据\n" +
                            "· 软件设置与 API Key：直接覆盖\n\n" +
                            "导入后无法撤销。",
                        color = c.fgDim,
                        fontSize = 12.5.sp,
                    )
                },
                confirmButton = {
                    Text(
                        "导入",
                        color = c.accent,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .clickable {
                                pendingImport = null
                                settingsVm.importBackup(ctx, text) { r ->
                                    r.onSuccess { (fav, hist) ->
                                        ctx.toast("导入成功：收藏 +$fav，记录 +$hist")
                                    }.onFailure {
                                        ctx.toast("导入失败：${it.message}")
                                    }
                                }
                            }
                            .padding(8.dp),
                    )
                },
                dismissButton = {
                    Text(
                        "取消",
                        color = c.fgDim,
                        fontSize = 13.sp,
                        modifier = Modifier.clickable { pendingImport = null }.padding(8.dp),
                    )
                },
                containerColor = c.bg2,
            )
        }
        if (showImportDialog) {
            ImportBackupDialog(
                onDismiss = { showImportDialog = false },
                onPick = { path ->
                    showImportDialog = false
                    val f = java.io.File(path)
                    if (!f.exists()) {
                        ctx.toast("文件不存在")
                    } else {
                        settingsVm.importBackup(ctx, f.readText()) { r ->
                            r.onSuccess { (fav, hist) ->
                                ctx.toast("导入成功：收藏 $fav 条，记录 $hist 条")
                            }.onFailure { ctx.toast("导入失败：${it.message}") }
                        }
                    }
                },
            )
        }

        if (showFilter) {
            FilterSheet(
                initial = filters,
                adultUnlocked = adultUnlock,
                onDismiss = { showFilter = false },
                onApply = { f ->
                    showFilter = false
                    listingVm.applyFilters(f)
                },
                onReset = {
                    showFilter = false
                    listingVm.resetFilters()
                },
            )
        }
    }
}

@Composable
private fun BottomBar(
    current: Int,
    favCount: Int,
    activeMode: ListingMode,
    onSelect: (Int) -> Unit,
    onQuick: (ListingMode) -> Unit,
) {
    val c = WhTheme.colors
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        /* 快捷入口：液态玻璃胶囊，只在浏览页显示 */
        if (current == 0) {
            LiquidGlassCard(
                modifier = Modifier.padding(bottom = 7.dp),
                cornerRadius = 999.dp,
                tintAlpha = 0.52f,
            ) {
                Row(
                    Modifier
                        // 关键：撑满可用宽度，让 5 个按钮均分，避免内容撑破屏幕
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    QuickBtn("最新", Icons.Filled.Bolt, activeMode == ListingMode.LATEST, Modifier.weight(1f)) {
                        onQuick(ListingMode.LATEST)
                    }
                    QuickBtn("热门", Icons.Filled.LocalFireDepartment, activeMode == ListingMode.HOT, Modifier.weight(1f)) {
                        onQuick(ListingMode.HOT)
                    }
                    QuickBtn("排行", Icons.Filled.EmojiEvents, activeMode == ListingMode.TOPLIST, Modifier.weight(1f)) {
                        onQuick(ListingMode.TOPLIST)
                    }
                    QuickBtn("随机", Icons.Filled.Shuffle, activeMode == ListingMode.RANDOM, Modifier.weight(1f)) {
                        onQuick(ListingMode.RANDOM)
                    }
                    QuickBtn("少标签", Icons.Filled.Explore, activeMode == ListingMode.UNTAGGED, Modifier.weight(1f)) {
                        onQuick(ListingMode.UNTAGGED)
                    }
                }
            }
        }

        /* 主导航：液态玻璃胶囊（拉长 + 加宽间距） */
        LiquidGlassCard(
            modifier = Modifier.padding(bottom = 10.dp),
            cornerRadius = 999.dp,
            tintAlpha = 0.58f,
        ) {
            Row(
                Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TabBtn("浏览", Icons.Filled.Explore, current == 0) { onSelect(0) }
                TabBtn("标签", Icons.Filled.Style, current == 1) { onSelect(1) }
                TabBtn(
                    if (favCount > 0) "收藏 $favCount" else "收藏",
                    Icons.Filled.Favorite,
                    current == 2,
                ) { onSelect(2) }
                TabBtn("设置", Icons.Filled.Settings, current == 3) { onSelect(3) }
            }
        }
    }
}

@Composable
private fun QuickBtn(
    label: String,
    icon: ImageVector,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = WhTheme.colors
    LiquidGlassPill(selected = active, modifier = modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(enabled = !active, onClick = onClick)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                icon, null,
                tint = if (active) c.accent else c.fg.copy(alpha = 0.82f),
                modifier = Modifier.size(13.dp),
            )
            Spacer(Modifier.width(3.dp))
            Text(
                label,
                color = if (active) c.accent else c.fg.copy(alpha = 0.82f),
                fontSize = 11.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TabBtn(label: String, icon: ImageVector, active: Boolean, onClick: () -> Unit) {
    val c = WhTheme.colors
    LiquidGlassPill(selected = active) {
        Column(
            Modifier
                .clickable(onClick = onClick)
                .padding(horizontal = 18.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                icon, null,
                tint = if (active) c.accent else c.fg.copy(alpha = 0.85f),
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                label,
                fontSize = 10.sp,
                color = if (active) c.accent else c.fg.copy(alpha = 0.85f),
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            )
        }
    }
}

/** 主标签顺序，用于判断切换方向 */
private fun Screen.tabOrder(): Int = when (this) {
    Screen.Main -> 0
    Screen.Tags -> 1
    Screen.Library -> 2
    Screen.Settings -> 3
    is Screen.Detail -> 0
}

/** 导入配置：列出外部目录下的 .whbak 文件供选择 */
@Composable
private fun ImportBackupDialog(
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val c = WhTheme.colors
    // 支持新后缀 .json 与旧后缀 .whbak
    var refresh by remember { mutableIntStateOf(0) }
    var pendingDelete by remember { mutableStateOf<java.io.File?>(null) }

    val files = remember(refresh) {
        (ctx.getExternalFilesDir(null)?.listFiles() ?: emptyArray())
            .filter {
                it.isFile && (it.name.endsWith(".json") || it.name.endsWith(".whbak"))
            }
            .sortedByDescending { it.lastModified() }
    }

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("导入配置", color = c.fg, fontSize = 15.sp) },
        text = {
            if (files.isEmpty()) {
                Text(
                    "未找到备份文件。请先把 .json 备份放到应用外部目录。",
                    color = c.fgDim, fontSize = 12.5.sp,
                )
            } else {
                Column {
                    files.take(10).forEach { f ->
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                f.name,
                                color = c.fg,
                                fontSize = 12.5.sp,
                                maxLines = 1,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
                                    .clickable { onPick(f.absolutePath) }
                                    .padding(vertical = 9.dp, horizontal = 4.dp),
                            )
                            // 删除该备份（含本地文件）
                            Icon(
                                androidx.compose.material.icons.Icons.Filled.Close,
                                "删除备份",
                                tint = c.fgFaint,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
                                    .clickable { pendingDelete = f }
                                    .padding(7.dp),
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

    // 删除确认
    pendingDelete?.let { target ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除该备份？", color = c.fg, fontSize = 15.sp) },
            text = {
                Text(
                    "将同时删除本地文件「${target.name}」，不可恢复。",
                    color = c.fgDim, fontSize = 12.5.sp,
                )
            },
            confirmButton = {
                Text(
                    "删除",
                    color = Color(0xFFE87373),
                    fontSize = 13.sp,
                    modifier = Modifier
                        .clickable {
                            runCatching { target.delete() }
                            pendingDelete = null
                            refresh++
                        }
                        .padding(8.dp),
                )
            },
            dismissButton = {
                Text(
                    "取消",
                    color = c.fgDim,
                    fontSize = 13.sp,
                    modifier = Modifier.clickable { pendingDelete = null }.padding(8.dp),
                )
            },
            containerColor = c.bg2,
        )
    }
}
