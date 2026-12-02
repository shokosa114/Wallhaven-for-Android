package dev.wallhaven.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.wallhaven.app.WallhavenApp
import dev.wallhaven.app.data.Category
import dev.wallhaven.app.data.Filters
import dev.wallhaven.app.data.PersistedFilters
import dev.wallhaven.app.data.Prefs
import dev.wallhaven.app.data.Purity
import dev.wallhaven.app.data.Repo
import dev.wallhaven.app.data.SortKey
import dev.wallhaven.app.data.TopRange
import dev.wallhaven.app.data.Wallpaper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import dev.wallhaven.app.data.Thumbs

data class ListingState(
    val items: List<Wallpaper> = emptyList(),
    val page: Int = 1,
    val lastPage: Int = 1,
    val total: Long = 0,
    val loading: Boolean = false,
    val refreshing: Boolean = false,
    val error: String? = null,
    val title: String = "",
    val subtitle: String = "",
)

enum class ListingMode(val label: String, val subtitle: String) {
    LATEST("最新", "社区最新上传的高质量壁纸"),
    HOT("热门", "当前最受关注的壁纸"),
    TOPLIST("排行榜", "各时间段内收藏数最高的作品"),
    RANDOM("随机", "每次刷新都是新的一片随机壁纸"),
    SEARCH("搜索", ""),
    TAG("标签", ""),
    UNTAGGED("标签较少", "尚未被充分打标签的壁纸"),
}

class ListingViewModel(private val prefs: Prefs) : ViewModel() {

    /**
     * 已缓存原图的映射：壁纸 id -> 原图 URL。
     * 列表刷新时若命中，就把缩略图源换成原图（不产生网络流量，但清晰得多）。
     */
    private val _cachedFull = MutableStateFlow<Map<String, String>>(emptyMap())
    val cachedFull: StateFlow<Map<String, String>> = _cachedFull.asStateFlow()

    private val _state = MutableStateFlow(ListingState())
    val state: StateFlow<ListingState> = _state.asStateFlow()

    private val _filters = MutableStateFlow(Filters())
    val filters: StateFlow<Filters> = _filters.asStateFlow()

    private val _mode = MutableStateFlow(ListingMode.LATEST)
    /** 当前浏览模式，供底部快捷栏显示选中态 */
    val modeFlow: StateFlow<ListingMode> = _mode.asStateFlow()

    var mode: ListingMode
        get() = _mode.value
        private set(v) { _mode.value = v }

    private var seed: String? = null
    private var tagName: String = ""
    /** 最后一次有效的搜索/标签查询词，用于防止被筛选面板误清 */
    private var lastQuery: String = ""

    /**
     * 已保存的筛选条件是否已读入。
     *
     * 首屏加载必须等它完成，否则会用默认 Filters 请求第一批，
     * 导致"刚打开时图片不受筛选限制，翻下一页才生效"。
     */
    private var filtersReady = false

    init {
        viewModelScope.launch {
            // 先同步读一次，确保 filtersReady 在首次 load 之前置位
            val saved = runCatching { prefs.filters.first() }.getOrNull()
            if (saved != null) _filters.value = saved.toFilters()
            filtersReady = true

            // 之后持续跟随变化（用户在筛选面板改动时）
            prefs.filters.collect { pf ->
                if (pf != null) {
                    val cur = _filters.value.toPersisted()
                    // 只在外部确实改动过时才覆盖，避免把内存里的改动打回去
                    if (pf != cur) _filters.value = pf.toFilters()
                }
            }
        }
    }

    /** 供 UI 等待筛选就绪 */
    suspend fun awaitFiltersReady() {
        while (!filtersReady) kotlinx.coroutines.delay(16)
    }

    fun openMode(m: ListingMode, query: String = "", tag: String = "", tagId: Long? = null) {
        // 记下当前状态，供返回键回退
        pushHistory()
        mode = m
        tagName = tag
        seed = null
        val f = _filters.value
        _filters.value = when (m) {
            ListingMode.LATEST -> f.copy(query = "", sorting = SortKey.DATE_ADDED)
            ListingMode.HOT -> f.copy(query = "", sorting = SortKey.HOT)
            ListingMode.TOPLIST -> f.copy(query = "", sorting = SortKey.TOPLIST)
            ListingMode.RANDOM -> f.copy(query = "", sorting = SortKey.RANDOM)
            ListingMode.SEARCH -> f.copy(query = query)
            // 记下有效查询词，供 load 兜底
            // 有 id 用 id:（精确）；否则退回标签名直接搜
            ListingMode.TAG -> f.copy(
                query = if (tagId != null && tagId > 0) "id:$tagId"
                else if (tag.isNotBlank()) tag
                else ""
            )
            ListingMode.UNTAGGED -> f.copy(query = "", sorting = SortKey.DATE_ADDED)
        }
        // 记录有效查询词：搜索/标签模式下的 query 才需要兜底
        lastQuery = _filters.value.query
        _state.update {
            it.copy(
                items = emptyList(), page = 1, lastPage = 1, total = 0,
                title = titleFor(m), subtitle = subtitleFor(m), error = null,
            )
        }
        load(1, reset = true)
    }

    /* -------------------- 浏览历史（返回键用） -------------------- */

    private data class NavSnapshot(
        val mode: ListingMode,
        val filters: Filters,
        val tagName: String,
        val page: Int,
        val scrollHint: Int,
    )

    private val navStack = ArrayDeque<NavSnapshot>()
    private val _canGoBack = MutableStateFlow(false)

    /** 是否有可回退的上一步 */
    val canGoBackFlow: StateFlow<Boolean> = _canGoBack.asStateFlow()

    fun canGoBack(): Boolean = _canGoBack.value

    private fun pushHistory() {
        navStack.addLast(
            NavSnapshot(
                mode = mode,
                filters = _filters.value,
                tagName = tagName,
                page = _state.value.page,
                scrollHint = 0,
            )
        )
        // 最多保留 20 层，避免无限增长
        while (navStack.size > 20) navStack.removeFirst()
        _canGoBack.value = true
    }

    /** 回到上一个浏览状态 */
    fun goBack() {
        val prev = navStack.removeLastOrNull() ?: return
        _canGoBack.value = navStack.isNotEmpty()
        mode = prev.mode
        tagName = prev.tagName
        _filters.value = prev.filters
        _state.update {
            it.copy(
                items = emptyList(), page = 1, lastPage = 1, total = 0,
                title = titleFor(prev.mode), subtitle = subtitleFor(prev.mode),
                error = null,
            )
        }
        load(prev.page.coerceAtLeast(1), reset = true)
    }

    /* -------------------- 搜索历史 -------------------- */

    val searchHistory: StateFlow<List<String>> = prefs.searchHistory
        .let { flow ->
            val sf = MutableStateFlow<List<String>>(emptyList())
            viewModelScope.launch {
                flow.collect { sf.value = it }
            }
            sf
        }

    fun addSearchHistory(q: String) = viewModelScope.launch {
        prefs.addSearch(q)
    }

    fun removeSearchHistory(q: String) = viewModelScope.launch {
        prefs.removeSearch(q)
    }

    fun clearSearchHistory() = viewModelScope.launch {
        prefs.clearSearchHistory()
    }

    private fun titleFor(m: ListingMode): String = when (m) {
        ListingMode.SEARCH -> {
            val q = _filters.value.query
            if (q.isBlank()) "搜索" else "搜索「$q」"
        }
        ListingMode.TAG -> if (tagName.isBlank()) "标签壁纸" else tagName
        else -> m.label
    }

    private fun subtitleFor(m: ListingMode): String = when (m) {
        ListingMode.SEARCH -> _filters.value.query
        ListingMode.TAG -> "标签：" + tagName
        else -> m.subtitle
    }

    fun applyFilters(f: Filters) {
        // 关键：筛选面板不管查询词，它传来的 Filters.query 是空的。
        // 若直接整体覆盖，会把当前的搜索词/标签查询清掉，
        // 导致「搜索后筛选，结果被重置成全站列表」。
        // 所以这里保留当前 query，只替换筛选相关字段。
        val keptQuery = _filters.value.query
        val merged = f.copy(query = keptQuery)
        _filters.value = merged
        _state.update { s -> s.copy(items = emptyList(), page = 1, error = null) }
        _state.update {
            it.copy(title = titleFor(mode), subtitle = subtitleFor(mode))
        }
        load(1, reset = true)
        viewModelScope.launch { prefs.saveFilters(merged.toPersisted()) }
    }

    fun resetFilters() {
        applyFilters(Filters())
    }

    /**
     * 扫描当前列表，找出原图已在磁盘缓存的条目。
     *
     * 只更新 id -> url 映射，不动列表顺序、不动分页，
     * 所以不会触发列表滚动或回到顶部。
     */
    fun scanCache(ctx: android.content.Context, notify: ((Int) -> Unit)? = null) =
        viewModelScope.launch(Dispatchers.IO) {
            val items = _state.value.items
            if (items.isEmpty()) return@launch
            val found = LinkedHashMap<String, String>()
            items.forEach { w ->
                if (w.path.isNotBlank() &&
                    dev.wallhaven.app.data.ImageCacheProbe.hasFull(ctx, w.path)
                ) {
                    found[w.id] = w.path
                }
            }
            val changed = found.size - _cachedFull.value.size
            _cachedFull.value = found
            notify?.invoke(changed)
        }

    /** 定时轮询缓存：命中数变化时才更新，避免无意义重组 */
    fun startCacheWatch(ctx: android.content.Context) = viewModelScope.launch {
        while (true) {
            delay(10_000)
            if (_state.value.items.isEmpty()) continue
            val found = LinkedHashMap<String, String>()
            _state.value.items.forEach { w ->
                if (w.path.isNotBlank() &&
                    dev.wallhaven.app.data.ImageCacheProbe.hasFull(ctx, w.path)
                ) {
                    found[w.id] = w.path
                }
            }
            if (found != _cachedFull.value) _cachedFull.value = found
        }
    }
    fun refresh() {
        if (_state.value.loading) return
        if (mode == ListingMode.RANDOM) seed = null
        load(1, reset = true, isRefresh = true)
    }

    /**
     * 用给定结果直接替换列表（相似推荐、按作者搜索等已在别处取好数据的场景）。
     * 同时压入导航栈，返回键能回到跳转前的状态。
     */
    fun showExternalResults(
        list: List<Wallpaper>,
        title: String,
        subtitle: String,
        query: String,
    ) {
        pushHistory()
        mode = ListingMode.SEARCH
        tagName = ""
        _filters.value = _filters.value.copy(query = query)
        _state.update {
            it.copy(
                items = list,
                page = 1,
                lastPage = 1,
                total = list.size.toLong(),
                loading = false,
                refreshing = false,
                error = null,
                title = title,
                subtitle = subtitle,
            )
        }
    }

    /** 按作者名构造查询 */
    fun openAuthor(username: String) {
        if (username.isBlank()) return
        openMode(ListingMode.SEARCH, query = "@$username")
    }

    fun loadMore() {
        val s = _state.value
        if (s.loading || s.page >= s.lastPage) return
        load(s.page + 1, reset = false)
    }

    fun gotoPage(p: Int) {
        val s = _state.value
        val target = p.coerceIn(1, s.lastPage)
        if (target == s.page && s.items.isNotEmpty()) return
        load(target, reset = true)
    }

    /** 强制回到第 1 页并重建列表（切换布局/加载模式时用） */
    fun resetToFirstPage() {
        if (_state.value.loading) return
        _state.update { it.copy(items = emptyList(), page = 1, error = null) }
        load(1, reset = true)
    }

    private fun load(page: Int, reset: Boolean, isRefresh: Boolean = false) {
        val s = _state.value
        if (s.loading) return
        _state.update {
            it.copy(
                loading = true,
                refreshing = isRefresh,
                error = null,
            )
        }
        viewModelScope.launch {
            try {
                val f = _filters.value
                // 防御：搜索/标签模式下 query 不该为空。
                // 若为空说明被筛选面板误清，此时用 lastQuery 兜底，
                // 否则会请求全站列表（表现为"翻页翻出别的作者/无关图"）。
                val effective = if (
                    (mode == ListingMode.SEARCH || mode == ListingMode.TAG) &&
                    f.query.isBlank() && lastQuery.isNotBlank()
                ) f.copy(query = lastQuery) else f
                val result = when (mode) {
                    ListingMode.UNTAGGED -> Repo.untagged(page, effective)
                    else -> Repo.search(effective.copy(seed = seed), page)
                }
                _state.update { cur ->
                    val merged = if (reset || cur.items.isEmpty()) result.data
                    else (cur.items + result.data).distinctBy { it.id }
                    cur.copy(
                        items = merged,
                        page = page,
                        lastPage = result.meta.lastPage.coerceAtLeast(1),
                        total = result.meta.total,
                        loading = false,
                        refreshing = false,
                        error = null,
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        loading = false,
                        refreshing = false,
                        error = e.message ?: "加载失败",
                    )
                }
            }
        }
    }
}

/* ===================================================================
   详情
   =================================================================== */
