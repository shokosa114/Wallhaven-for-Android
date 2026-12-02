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

class SettingsViewModel(private val prefs: Prefs) : ViewModel() {
    val apiKey = prefs.apiKey
    val theme = prefs.theme
    val useMirror = prefs.useMirror
    val layoutMode = prefs.layoutMode
    val pageMode = prefs.pageMode
    val activeHost = prefs.activeHost
    val adultUnlock = prefs.adultUnlock
    val tagSearchHistory = prefs.tagSearchHistory

    fun addTagSearchHistory(q: String) = viewModelScope.launch { prefs.addTagSearch(q) }
    fun removeTagSearchHistory(q: String) = viewModelScope.launch { prefs.removeTagSearch(q) }
    fun clearTagSearchHistory() = viewModelScope.launch { prefs.clearTagSearchHistory() }
    val blocklist = prefs.blocklist
    val cacheLimitMb = prefs.cacheLimitMb
    val libLayout = prefs.libLayout
    val libListView = prefs.libListView

    fun setAdultUnlock(v: Boolean) = viewModelScope.launch {
        prefs.setAdultUnlock(v)
        // 同步到仓库层：搜索时据此强制 purity=SFW
        Repo.adultUnlocked = v
    }

    fun setActiveHost(v: String) = viewModelScope.launch {
        prefs.setActiveHost(v)
        dev.wallhaven.app.data.Mirror.activeHost = v
    }

    fun setApiKey(v: String) = viewModelScope.launch {
        prefs.setApiKey(v)
        Repo.apiKey = v.ifBlank { null }
    }

    fun setTheme(v: String) = viewModelScope.launch { prefs.setTheme(v) }

    fun setUseMirror(v: Boolean) = viewModelScope.launch {
        prefs.setUseMirror(v)
        dev.wallhaven.app.data.Mirror.useMirror = v
    }

    fun setLayoutMode(v: String) = viewModelScope.launch { prefs.setLayoutMode(v) }

    fun setPageMode(v: String) = viewModelScope.launch { prefs.setPageMode(v) }

    fun setLibLayout(v: String) = viewModelScope.launch { prefs.setLibLayout(v) }

    fun setLibListView(v: Boolean) = viewModelScope.launch { prefs.setLibListView(v) }

    /* -------------------- 检查更新 -------------------- */

    /** 检查更新状态：null 表示未检查，true 表示正在请求 */
    private val _checking = MutableStateFlow(false)
    val checking: StateFlow<Boolean> = _checking.asStateFlow()

    /**
     * 查询 GitHub Releases 最新版本。
     * 结果通过回调返回，UI 决定怎么展示；异常已在 [UpdateChecker] 内兜住。
     */
    fun checkUpdate(onResult: (dev.wallhaven.app.data.UpdateChecker.Result) -> Unit) {
        if (_checking.value) return
        _checking.value = true
        viewModelScope.launch {
            val r = dev.wallhaven.app.data.UpdateChecker.check(
                dev.wallhaven.app.BuildConfig.VERSION_NAME,
            )
            _checking.value = false
            onResult(r)
        }
    }

    /* -------------------- 屏蔽词 -------------------- */

    fun setBlocklist(list: List<String>) = viewModelScope.launch {
        prefs.setBlocklist(list)
        Repo.blocklist = prefs.getBlocklist()
    }

    /* -------------------- 缓存上限 -------------------- */

    fun setCacheLimitMb(mb: Int) = viewModelScope.launch {
        prefs.setCacheLimitMb(mb)
    }

    /* -------------------- 导入导出 -------------------- */

    /**
     * 只生成备份文本，不落盘。
     * 落盘交给 SAF（用户选位置），取消时不会留下残留文件。
     */
    fun buildBackup(ctx: android.content.Context, onDone: (Result<String>) -> Unit) =
        viewModelScope.launch {
            runCatching { dev.wallhaven.app.data.Backup.export(ctx, prefs) }
                .onSuccess { onDone(Result.success(it)) }
                .onFailure { onDone(Result.failure(it)) }
        }

    fun importBackup(
        ctx: android.content.Context,
        text: String,
        onDone: (Result<Pair<Int, Int>>) -> Unit,
    ) = viewModelScope.launch {
        runCatching {
            dev.wallhaven.app.data.Backup.import(ctx, prefs, text).also {
                // 立即把新配置同步到内存
                Repo.blocklist = prefs.getBlocklist()
                Repo.adultUnlocked = prefs.getAdultUnlock()
                dev.wallhaven.app.data.Mirror.activeHost = prefs.getActiveHost()
                dev.wallhaven.app.data.Mirror.useMirror = prefs.getUseMirror()
                Repo.apiKey = prefs.getApiKey().ifBlank { null }
            }
        }.onSuccess { onDone(Result.success(it)) }
            .onFailure { onDone(Result.failure(it)) }
    }
}

/* ===================================================================
   Factory
   =================================================================== */

class VmFactory(private val app: WallhavenApp) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
        modelClass.isAssignableFrom(ListingViewModel::class.java) ->
            ListingViewModel(app.prefs) as T
        modelClass.isAssignableFrom(DetailViewModel::class.java) ->
            DetailViewModel(app.prefs) as T
        modelClass.isAssignableFrom(LibraryViewModel::class.java) ->
            LibraryViewModel(app.prefs) as T
        modelClass.isAssignableFrom(TagViewModel::class.java) ->
            TagViewModel() as T
        modelClass.isAssignableFrom(SettingsViewModel::class.java) ->
            SettingsViewModel(app.prefs) as T
        else -> throw IllegalArgumentException("Unknown VM: ${modelClass.name}")
    }
}

/* ===================================================================
   筛选持久化映射
   =================================================================== */

fun PersistedFilters.toFilters(): Filters = Filters(
    query = query,
    categories = categories.mapNotNull { k -> Category.entries.find { it.key == k } }.toSet()
        .ifEmpty { setOf(Category.GENERAL, Category.ANIME) },
    purity = purity.mapNotNull { k -> Purity.entries.find { it.key == k } }.toSet()
        .ifEmpty { setOf(Purity.SFW) },
    sorting = SortKey.entries.find { it.api == sorting } ?: SortKey.DATE_ADDED,
    descending = descending,
    atLeast = atLeast,
    exactly = exactly,
    ratios = ratios.toSet(),
    colors = colors.toSet(),
    topRange = TopRange.entries.find { it.api == topRange } ?: TopRange.M1,
)

fun Filters.toPersisted(): PersistedFilters = PersistedFilters(
    query = query,
    categories = categories.map { it.key },
    purity = purity.map { it.key },
    sorting = sorting.api,
    descending = descending,
    atLeast = atLeast,
    exactly = exactly,
    ratios = ratios.toList(),
    colors = colors.toList(),
    topRange = topRange.api,
)