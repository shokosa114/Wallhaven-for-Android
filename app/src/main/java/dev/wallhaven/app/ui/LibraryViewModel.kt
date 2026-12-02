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

class LibraryViewModel(private val prefs: Prefs) : ViewModel() {

    /** 收藏/记录/下载 三条列表中，原图已缓存的 id -> url 映射 */
    private val _cachedFull = MutableStateFlow<Map<String, String>>(emptyMap())
    val cachedFull: StateFlow<Map<String, String>> = _cachedFull.asStateFlow()


    /* -------------------- 三个页面的视图配置 -------------------- */

    private val _favCfg = MutableStateFlow(dev.wallhaven.app.data.LibViewConfig())
    val favCfg: StateFlow<dev.wallhaven.app.data.LibViewConfig> = _favCfg.asStateFlow()

    private val _histCfg = MutableStateFlow(dev.wallhaven.app.data.LibViewConfig())
    val histCfg: StateFlow<dev.wallhaven.app.data.LibViewConfig> = _histCfg.asStateFlow()

    private val _dlCfg = MutableStateFlow(dev.wallhaven.app.data.LibViewConfig())
    val dlCfg: StateFlow<dev.wallhaven.app.data.LibViewConfig> = _dlCfg.asStateFlow()

    init {
        viewModelScope.launch { prefs.favConfig().collect { _favCfg.value = it } }
        viewModelScope.launch { prefs.histConfig().collect { _histCfg.value = it } }
        viewModelScope.launch { prefs.dlConfig().collect { _dlCfg.value = it } }
    }
    /**
     * 扫描给定列表的缓存命中情况。
     * 只更新映射表，不触碰列表数据，因此不会引起滚动或回到顶部。
     */
    fun scanLibraryCache(
        ctx: android.content.Context,
        paths: List<Pair<String, String>>,
    ) = viewModelScope.launch(Dispatchers.IO) {
        val found = LinkedHashMap<String, String>()
        paths.forEach { (id, path) ->
            if (path.isNotBlank() &&
                dev.wallhaven.app.data.ImageCacheProbe.hasFull(ctx, path)
            ) found[id] = path
        }
        _cachedFull.value = found
    }

    fun setFavList(v: Boolean) = viewModelScope.launch { prefs.setFavListView(v) }
    fun setHistList(v: Boolean) = viewModelScope.launch { prefs.setHistListView(v) }
    fun setDlList(v: Boolean) = viewModelScope.launch { prefs.setDlListView(v) }

    fun setFavSort(s: dev.wallhaven.app.data.LibSort) = viewModelScope.launch { prefs.setFavSort(s) }
    fun setHistSort(s: dev.wallhaven.app.data.LibSort) = viewModelScope.launch { prefs.setHistSort(s) }
    fun setDlSort(s: dev.wallhaven.app.data.LibSort) = viewModelScope.launch { prefs.setDlSort(s) }

    fun setFavManual(ids: List<String>) = viewModelScope.launch { prefs.setFavManual(ids) }
    fun setHistManual(ids: List<String>) = viewModelScope.launch { prefs.setHistManual(ids) }

    fun setFavLocked(ids: Set<String>) = viewModelScope.launch { prefs.setFavLocked(ids) }
    fun setHistLocked(ids: Set<String>) = viewModelScope.launch { prefs.setHistLocked(ids) }
    val favorites = prefs.favorites
    val history = prefs.history

    fun clearFavorites() = viewModelScope.launch { prefs.clearFavorites() }
    fun clearHistory() = viewModelScope.launch { prefs.clearHistory() }
    /**
     * 收藏/取消收藏（收藏页与浏览记录页的列表项）。
     *
     * 必须传完整数据：早期只传 id，构造出的 Wallpaper 的 path/thumbs 全空，
     * 存进收藏后列表拿不到图片信息，表现为「从浏览记录双击收藏，收藏里看不到图」。
     */
    fun toggle(item: dev.wallhaven.app.ui.screens.LibItem) = viewModelScope.launch {
        val w = Wallpaper(
            id = item.id,
            path = item.path,
            resolution = item.resolution,
            width = item.width,
            height = item.height,
            fileSize = item.bytes,
            thumbs = Thumbs(
                // 本地文件（已下载项）直接用；网络地址交给 derivedOrigThumb 推导
                original = if (item.thumb.startsWith("/")) item.thumb else "",
                small = "",
                large = "",
            ),
        )
        prefs.toggleFavorite(w)
    }

    /** 多选删除 */
    fun deleteFavorites(ids: Set<String>) = viewModelScope.launch {
        prefs.deleteFavorites(ids)
    }

    fun deleteHistory(ids: Set<String>) = viewModelScope.launch {
        prefs.deleteHistory(ids)
    }

    /* ---------------------- 已下载 ---------------------- */

    val downloads: StateFlow<List<dev.wallhaven.app.data.DownloadEntry>> =
        dev.wallhaven.app.data.Downloads.library

    val downloadTasks: StateFlow<Map<String, dev.wallhaven.app.data.DownloadTask>> =
        dev.wallhaven.app.data.Downloads.tasks

    fun refreshDownloads(ctx: android.content.Context) = viewModelScope.launch {
        dev.wallhaven.app.data.Downloads.loadLibrary(ctx)
    }

    fun startDownload(
        ctx: android.content.Context,
        id: String,
        url: String,
        thumb: String,
        resolution: String,
        width: Int = 0,
        height: Int = 0,
    ) = viewModelScope.launch {
        val added = dev.wallhaven.app.data.Downloads.enqueue(ctx, id, url, thumb, resolution, width, height)
        if (added) dev.wallhaven.app.data.Downloads.run(ctx, id)
    }

    fun dismissDownload(id: String) = dev.wallhaven.app.data.Downloads.dismiss(id)

    fun clearFinishedDownloads() = dev.wallhaven.app.data.Downloads.clearFinished()

    fun deleteDownloads(ctx: android.content.Context, ids: Set<String>) = viewModelScope.launch {
        dev.wallhaven.app.data.Downloads.delete(ctx, ids)
    }

    fun removeDownloadRecords(ids: Set<String>) = viewModelScope.launch {
        dev.wallhaven.app.data.Downloads.removeRecords(
            dev.wallhaven.app.WallhavenApp.instance, ids
        )
    }
}

/* ===================================================================
   标签库
   =================================================================== */
