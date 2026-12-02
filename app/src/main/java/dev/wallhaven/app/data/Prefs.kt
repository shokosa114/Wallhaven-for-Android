package dev.wallhaven.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/* ===================================================================
   本地存储：收藏 / 浏览记录 / 设置 / API Key
   收藏与历史存 JSON 字符串，DataStore 保证原子写入。
   =================================================================== */

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore("wallhaven")

@Serializable
data class FavEntry(
    val id: String,
    val path: String = "",
    val thumb: String = "",
    val resolution: String = "",
    val at: Long = 0,
    val fileSize: Long = 0,
    val width: Int = 0,
    val height: Int = 0,
)

@Serializable
data class HistEntry(
    val id: String,
    val path: String = "",
    val thumb: String = "",
    val resolution: String = "",
    val at: Long = 0,
    val fileSize: Long = 0,
    val width: Int = 0,
    val height: Int = 0,
)

@Serializable
data class PersistedFilters(
    val query: String = "",
    val categories: List<String> = listOf("general", "anime"),
    val purity: List<String> = listOf("sfw"),
    val sorting: String = "date_added",
    val descending: Boolean = true,
    val atLeast: String = "",
    val exactly: String = "",
    val ratios: List<String> = emptyList(),
    val colors: List<String> = emptyList(),
    val topRange: String = "1M",
)

class Prefs(private val ctx: Context) {

    private val store = ctx.dataStore
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private object K {
        val FAV = stringPreferencesKey("favorites")
        val HIST = stringPreferencesKey("history")
        val FILTERS = stringPreferencesKey("filters")
        val API_KEY = stringPreferencesKey("api_key")
        val THEME = stringPreferencesKey("theme")
        val MIRROR = booleanPreferencesKey("use_mirror")
        val KEY_LOCKS = stringSetPreferencesKey("key_locks")
        val LAYOUT = stringPreferencesKey("layout_mode")
        val PAGE_MODE = stringPreferencesKey("page_mode")
        val HOST = stringPreferencesKey("active_host")
        val SEARCH_HISTORY = stringPreferencesKey("search_history")
        val ADULT_UNLOCK = booleanPreferencesKey("adult_unlock")
        val BLOCKLIST = stringPreferencesKey("blocklist")
        val LAST_SHARE_CODE = stringPreferencesKey("last_share_code")
        val CACHE_LIMIT_MB = stringPreferencesKey("cache_limit_mb")
        val LIB_LAYOUT = stringPreferencesKey("lib_layout")
        val LIB_LIST_VIEW = booleanPreferencesKey("lib_list_view")
        val LIB_VIEW_FAV = booleanPreferencesKey("lib_view_fav")
        val LIB_VIEW_HIST = booleanPreferencesKey("lib_view_hist")
        val LIB_SORT_FAV = stringPreferencesKey("lib_sort_fav")
        val LIB_SORT_HIST = stringPreferencesKey("lib_sort_hist")
        val LIB_SORT_DL = stringPreferencesKey("lib_sort_dl")
        val LIB_MANUAL_FAV = stringPreferencesKey("lib_manual_fav")
        val LIB_MANUAL_HIST = stringPreferencesKey("lib_manual_hist")
        val LIB_LOCKED_FAV = stringSetPreferencesKey("lib_locked_fav")
        val LIB_LOCKED_HIST = stringSetPreferencesKey("lib_locked_hist")
        val TAG_SEARCH_HISTORY = stringPreferencesKey("tag_search_history")
    }

    /* ------------------------ 屏蔽词 ------------------------ */

    /** 屏蔽的关键词 / 标签，命中的壁纸不展示 */
    val blocklist: Flow<List<String>> = store.data.map { p ->
        p[K.BLOCKLIST]?.let {
            runCatching { json.decodeFromString<List<String>>(it) }.getOrNull()
        } ?: emptyList()
    }

    suspend fun setBlocklist(list: List<String>) = store.edit { p ->
        val clean = list.map { it.trim() }.filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .take(200)
        p[K.BLOCKLIST] = json.encodeToString(
            kotlinx.serialization.builtins.ListSerializer(String.serializer()),
            clean
        )
    }

    suspend fun getBlocklist(): List<String> = blocklist.first()

    /* ------------------------ 缓存上限 ------------------------ */

    /** 图片缓存上限，单位 MB，默认 5GB */
    val cacheLimitMb: Flow<Int> = store.data.map {
        it[K.CACHE_LIMIT_MB]?.toIntOrNull() ?: 5120
    }

    suspend fun setCacheLimitMb(v: Int) = store.edit {
        it[K.CACHE_LIMIT_MB] = v.coerceIn(256, 51200).toString()
    }

    suspend fun getCacheLimitMb(): Int = cacheLimitMb.first()

    /* ------------------------ 收藏页布局 ------------------------ */

    /** 收藏页独立布局：waterfall / grid，不与主页同步 */
    val libLayout: Flow<String> = store.data.map { it[K.LIB_LAYOUT] ?: "waterfall" }

    suspend fun setLibLayout(v: String) = store.edit { it[K.LIB_LAYOUT] = v }

    /** 下载页列表视图开关 */
    val libListView: Flow<Boolean> = store.data.map { it[K.LIB_LIST_VIEW] ?: false }

    suspend fun setLibListView(v: Boolean) = store.edit { it[K.LIB_LIST_VIEW] = v }

    /* ------------------------ 标签搜索历史 ------------------------ */

    val tagSearchHistory: Flow<List<String>> = store.data.map { p ->
        p[K.TAG_SEARCH_HISTORY]?.let {
            runCatching { json.decodeFromString<List<String>>(it) }.getOrNull()
        } ?: emptyList()
    }

    suspend fun addTagSearch(q: String) {
        val s = q.trim()
        if (s.isBlank()) return
        store.edit { p ->
            val cur = p[K.TAG_SEARCH_HISTORY]?.let {
                runCatching { json.decodeFromString<List<String>>(it) }.getOrNull()
            } ?: emptyList()
            val list = (listOf(s) + cur.filterNot { it.equals(s, ignoreCase = true) })
                .take(30)
            p[K.TAG_SEARCH_HISTORY] = json.encodeToString(
                kotlinx.serialization.builtins.ListSerializer(String.serializer()),
                list
            )
        }
    }

    suspend fun removeTagSearch(q: String) = store.edit { p ->
        val cur = p[K.TAG_SEARCH_HISTORY]?.let {
            runCatching { json.decodeFromString<List<String>>(it) }.getOrNull()
        } ?: emptyList()
        p[K.TAG_SEARCH_HISTORY] = json.encodeToString(
            kotlinx.serialization.builtins.ListSerializer(String.serializer()),
            cur.filterNot { it == q }
        )
    }

    suspend fun clearTagSearchHistory() = store.edit { it.remove(K.TAG_SEARCH_HISTORY) }

    /* ------------------------ 隐私开关 ------------------------ */

    /**
     * 成人内容开关。默认关闭。
     * 关闭时：筛选只能选 SFW，不显示 API Key 输入区。
     */
    val adultUnlock: Flow<Boolean> = store.data.map { it[K.ADULT_UNLOCK] ?: false }

    suspend fun setAdultUnlock(v: Boolean) = store.edit { it[K.ADULT_UNLOCK] = v }

    suspend fun getAdultUnlock(): Boolean = adultUnlock.first()

    /* ------------------------ 浏览布局设置 ------------------------ */

    /** 主页布局：waterfall（瀑布流）/ grid（等高网格） */
    val layoutMode: Flow<String> = store.data.map { it[K.LAYOUT] ?: "waterfall" }

    suspend fun setLayoutMode(v: String) = store.edit { it[K.LAYOUT] = v }

    suspend fun getLayoutMode(): String = layoutMode.first()

    /** 加载模式：infinite（无限滚动）/ paged（上一页下一页） */
    val pageMode: Flow<String> = store.data.map { it[K.PAGE_MODE] ?: "infinite" }

    suspend fun setPageMode(v: String) = store.edit { it[K.PAGE_MODE] = v }

    suspend fun getPageMode(): String = pageMode.first()

    /* ------------------------ 数据源 ------------------------ */

    /** 当前镜像域名 */
    val activeHost: Flow<String> = store.data.map {
        it[K.HOST] ?: dev.wallhaven.app.data.Mirror.PRIMARY
    }

    suspend fun setActiveHost(v: String) = store.edit { it[K.HOST] = v }

    suspend fun getActiveHost(): String = activeHost.first()

    /* ---------------------- 搜索历史 ---------------------- */

    val searchHistory: Flow<List<String>> = store.data.map { p ->
        p[K.SEARCH_HISTORY]?.let {
            runCatching {
                json.decodeFromString<List<String>>(it)
            }.getOrNull()
        } ?: emptyList()
    }

    /** 记录一次搜索（去重、置顶、最多 30 条） */
    suspend fun addSearch(q: String) {
        val s = q.trim()
        if (s.isBlank()) return
        store.edit { p ->
            val cur = p[K.SEARCH_HISTORY]?.let {
                runCatching { json.decodeFromString<List<String>>(it) }.getOrNull()
            } ?: emptyList()
            val list = (listOf(s) + cur.filterNot { it.equals(s, ignoreCase = true) })
                .take(30)
            p[K.SEARCH_HISTORY] = json.encodeToString(
                kotlinx.serialization.builtins.ListSerializer(String.serializer()),
                list
            )
        }
    }

    suspend fun removeSearch(q: String) {
        store.edit { p ->
            val cur = p[K.SEARCH_HISTORY]?.let {
                runCatching { json.decodeFromString<List<String>>(it) }.getOrNull()
            } ?: emptyList()
            val list = cur.filterNot { it == q }
            p[K.SEARCH_HISTORY] = json.encodeToString(
                kotlinx.serialization.builtins.ListSerializer(String.serializer()),
                list
            )
        }
    }

    suspend fun clearSearchHistory() = store.edit { it.remove(K.SEARCH_HISTORY) }

    /* ---------------------------- 收藏 ---------------------------- */

    val favorites: Flow<List<FavEntry>> = store.data.map { p ->
        p[K.FAV]?.let { runCatching { json.decodeFromString<List<FavEntry>>(it) }.getOrNull() }
            ?: emptyList()
    }

    suspend fun isFavorite(id: String): Boolean =
        favorites.first().any { it.id == id }

    suspend fun toggleFavorite(w: Wallpaper): Boolean {
        var added = false
        store.edit { p ->
            val cur = p[K.FAV]?.let {
                runCatching { json.decodeFromString<List<FavEntry>>(it) }.getOrNull()
            } ?: emptyList()
            val list = cur.toMutableList()
            val idx = list.indexOfFirst { it.id == w.id }
            if (idx >= 0) {
                list.removeAt(idx)
                added = false
            } else {
                list.add(
                    0,
                    FavEntry(
                        id = w.id,
                        path = w.path,
                        // 存 /orig/：比例与原图一致，列表排版不出白边
                        thumb = w.derivedOrigThumb.ifBlank { w.thumbs.original.ifBlank { w.path } },
                        at = System.currentTimeMillis(),
                        fileSize = w.fileSize,
                        width = w.width,
                        height = w.height,
                    )
                )
                added = true
            }
            p[K.FAV] = json.encodeToString(kotlinx.serialization.builtins.ListSerializer(FavEntry.serializer()), list.take(2000))
        }
        return added
    }

    suspend fun clearFavorites() = store.edit { it.remove(K.FAV) }

    /** 批量删除收藏 */
    suspend fun deleteFavorites(ids: Set<String>) {
        if (ids.isEmpty()) return
        store.edit { p ->
            val cur = p[K.FAV]?.let {
                runCatching { json.decodeFromString<List<FavEntry>>(it) }.getOrNull()
            } ?: emptyList()
            val left = cur.filterNot { it.id in ids }
            p[K.FAV] = json.encodeToString(
                kotlinx.serialization.builtins.ListSerializer(FavEntry.serializer()),
                left
            )
        }
    }

    /* ---------------------------- 历史 ---------------------------- */

    val history: Flow<List<HistEntry>> = store.data.map { p ->
        p[K.HIST]?.let { runCatching { json.decodeFromString<List<HistEntry>>(it) }.getOrNull() }
            ?: emptyList()
    }

    suspend fun pushHistory(w: Wallpaper) {
        store.edit { p ->
            val cur = p[K.HIST]?.let {
                runCatching { json.decodeFromString<List<HistEntry>>(it) }.getOrNull()
            } ?: emptyList()

            // 已存在就原样保留：时间戳记的是「第一次浏览」的时间，位置也不动。
            // 早期实现每次都 add(0) 并刷新时间，导致一打开大图这条记录就跳到顶部，
            // 返回列表时视觉上像"重新置顶"。
            if (cur.any { it.id == w.id }) {
                // 仅补齐可能缺失的元数据，不动 at 和顺序
                val updated = cur.map {
                    if (it.id != w.id) it else it.copy(
                        path = it.path.ifBlank { w.path },
                        // 缩略图统一重新推导，而不是只在空时补。
                        // 旧记录可能存了 /lg/（16:9 裁切）或未镜像改写的 th.wallhaven.cc，
                        // 这些地址要么比例错、要么本网络不可达，表现为"缩略图偶尔不加载"。
                        thumb = w.derivedOrigThumb.ifBlank {
                            it.thumb.ifBlank { w.path }
                        },
                        resolution = it.resolution.ifBlank { w.resolution },
                        fileSize = if (it.fileSize > 0) it.fileSize else w.fileSize,
                        width = if (it.width > 0) it.width else w.width,
                        height = if (it.height > 0) it.height else w.height,
                    )
                }
                p[K.HIST] = json.encodeToString(
                    kotlinx.serialization.builtins.ListSerializer(HistEntry.serializer()),
                    updated,
                )
                return@edit
            }

            // 首次浏览：插到最前，时间戳即首次浏览时间
            val list = cur.toMutableList()
            list.add(
                0,
                HistEntry(
                    id = w.id,
                    path = w.path,
                    thumb = w.derivedOrigThumb.ifBlank { w.thumbs.original.ifBlank { w.path } },
                    resolution = w.resolution,
                    at = System.currentTimeMillis(),
                    fileSize = w.fileSize,
                    width = w.width,
                    height = w.height,
                ),
            )
            p[K.HIST] = json.encodeToString(
                kotlinx.serialization.builtins.ListSerializer(HistEntry.serializer()),
                list.take(400),
            )
        }
    }

    /**
     * 修复历史记录里失效的缩略图地址。
     *
     * 早期版本用列表项写历史，thumbs 可能不完整，存下了空值或未镜像的地址。
     * 这里按 path 重新推导，让老数据也能正常显示，不必等用户逐条点开。
     */
    suspend fun repairHistoryThumbs() = store.edit { p ->
        val raw = p[K.HIST] ?: return@edit
        val list = runCatching {
            json.decodeFromString<List<HistEntry>>(raw)
        }.getOrNull() ?: return@edit

        var changed = false
        val fixed = list.map { e ->
            val derived = runCatching {
                Wallpaper(id = e.id, path = e.path).derivedOrigThumb
            }.getOrNull().orEmpty()

            // 已有本地文件的不动；能推导出 /orig/ 且与现值不同的才替换
            when {
                e.thumb.startsWith("/") -> e
                derived.isBlank() -> e
                derived == e.thumb -> e
                else -> {
                    changed = true
                    e.copy(thumb = derived)
                }
            }
        }
        if (changed) {
            p[K.HIST] = json.encodeToString(
                kotlinx.serialization.builtins.ListSerializer(HistEntry.serializer()),
                fixed,
            )
        }
    }
    suspend fun clearHistory() = store.edit { it.remove(K.HIST) }

    /** 批量删除浏览记录 */
    suspend fun deleteHistory(ids: Set<String>) {
        if (ids.isEmpty()) return
        store.edit { p ->
            val cur = p[K.HIST]?.let {
                runCatching { json.decodeFromString<List<HistEntry>>(it) }.getOrNull()
            } ?: emptyList()
            val left = cur.filterNot { it.id in ids }
            p[K.HIST] = json.encodeToString(
                kotlinx.serialization.builtins.ListSerializer(HistEntry.serializer()),
                left
            )
        }
    }

    /* ---------------------------- 设置 ---------------------------- */

    val apiKey: Flow<String> = store.data.map { it[K.API_KEY] ?: "" }

    suspend fun setApiKey(v: String) = store.edit {
        if (v.isBlank()) it.remove(K.API_KEY) else it[K.API_KEY] = v.trim()
    }

    suspend fun getApiKey(): String = apiKey.first()

    // 首次进入默认深色（不跟随系统），符合这个应用的视觉基调
    val theme: Flow<String> = store.data.map { it[K.THEME] ?: "dark" }

    suspend fun setTheme(v: String) = store.edit { it[K.THEME] = v }

    val useMirror: Flow<Boolean> = store.data.map { it[K.MIRROR] ?: true }

    suspend fun setUseMirror(v: Boolean) = store.edit { it[K.MIRROR] = v }

    suspend fun getUseMirror(): Boolean = useMirror.first()

    /* ---------------------------- 筛选 ---------------------------- */

    val filters: Flow<PersistedFilters?> = store.data.map { p ->
        p[K.FILTERS]?.let {
            runCatching { json.decodeFromString<PersistedFilters>(it) }.getOrNull()
        }
    }

    suspend fun saveFilters(f: PersistedFilters) = store.edit {
        it[K.FILTERS] = json.encodeToString(PersistedFilters.serializer(), f)
    }

    /* -------------------- 三个页面的视图配置 -------------------- */

    fun favConfig(): Flow<LibViewConfig> = store.data.map { p ->
        LibViewConfig(
            listView = p[K.LIB_VIEW_FAV] ?: false,
            sort = LibSort.entries.find { it.key == p[K.LIB_SORT_FAV] } ?: LibSort.TIME,
            manualOrder = decodeIds(p[K.LIB_MANUAL_FAV]),
            locked = p[K.LIB_LOCKED_FAV] ?: emptySet(),
        )
    }

    fun histConfig(): Flow<LibViewConfig> = store.data.map { p ->
        LibViewConfig(
            listView = p[K.LIB_VIEW_HIST] ?: false,
            sort = LibSort.entries.find { it.key == p[K.LIB_SORT_HIST] } ?: LibSort.TIME,
            manualOrder = decodeIds(p[K.LIB_MANUAL_HIST]),
            locked = p[K.LIB_LOCKED_HIST] ?: emptySet(),
        )
    }

    /** 下载页沿用全局 libListView / libSortDl */
    fun dlConfig(): Flow<LibViewConfig> = store.data.map { p ->
        LibViewConfig(
            listView = p[K.LIB_LIST_VIEW] ?: false,
            sort = LibSort.entries.find { it.key == p[K.LIB_SORT_DL] } ?: LibSort.TIME,
        )
    }

    private fun decodeIds(raw: String?): List<String> =
        raw?.let {
            runCatching {
                json.decodeFromString<List<String>>(it)
            }.getOrNull()
        } ?: emptyList()

    suspend fun setFavListView(v: Boolean) = store.edit { it[K.LIB_VIEW_FAV] = v }
    suspend fun setHistListView(v: Boolean) = store.edit { it[K.LIB_VIEW_HIST] = v }
    suspend fun setDlListView(v: Boolean) = store.edit { it[K.LIB_LIST_VIEW] = v }

    suspend fun setFavSort(s: LibSort) = store.edit { it[K.LIB_SORT_FAV] = s.key }
    suspend fun setHistSort(s: LibSort) = store.edit { it[K.LIB_SORT_HIST] = s.key }
    suspend fun setDlSort(s: LibSort) = store.edit { it[K.LIB_SORT_DL] = s.key }

    suspend fun setFavManual(ids: List<String>) = store.edit {
        it[K.LIB_MANUAL_FAV] = json.encodeToString(
            kotlinx.serialization.builtins.ListSerializer(String.serializer()), ids
        )
    }

    suspend fun setHistManual(ids: List<String>) = store.edit {
        it[K.LIB_MANUAL_HIST] = json.encodeToString(
            kotlinx.serialization.builtins.ListSerializer(String.serializer()), ids
        )
    }

    suspend fun setFavLocked(ids: Set<String>) = store.edit { it[K.LIB_LOCKED_FAV] = ids }
    suspend fun setHistLocked(ids: Set<String>) = store.edit { it[K.LIB_LOCKED_HIST] = ids }
    /* ---------------------- 口令去重 ---------------------- */

    /**
     * 最近处理过的口令及时间戳。
     *
     * 存 "id|时间戳" 形式，只抑制 10 分钟内的重复弹窗。
     * 超过窗口期后同一条口令可以再次触发——否则用户想重新打开同一张图就没辙了。
     */
    suspend fun getLastShareCode(): Pair<String, Long>? {
        val raw = store.data.map { it[K.LAST_SHARE_CODE] }.first() ?: return null
        val parts = raw.split("|")
        if (parts.size != 2) return null
        val ts = parts[1].toLongOrNull() ?: return null
        return parts[0] to ts
    }

    suspend fun setLastShareCode(id: String) = store.edit {
        it[K.LAST_SHARE_CODE] = "$id|${System.currentTimeMillis()}"
    }

    /* ---------------------- 导入辅助 ---------------------- */

    /** 合并收藏（按 id 去重，保留原顺序优先） */
    suspend fun mergeFavorites(list: List<FavEntry>) {
        if (list.isEmpty()) return
        store.edit { p ->
            val cur = p[K.FAV]?.let {
                runCatching { json.decodeFromString<List<FavEntry>>(it) }.getOrNull()
            } ?: emptyList()
            val merged = (cur + list).distinctBy { it.id }
                .sortedByDescending { it.at }
                .take(2000)
            p[K.FAV] = json.encodeToString(
                kotlinx.serialization.builtins.ListSerializer(FavEntry.serializer()),
                merged
            )
        }
    }

    /** 合并浏览记录 */
    suspend fun mergeHistory(list: List<HistEntry>) {
        if (list.isEmpty()) return
        store.edit { p ->
            val cur = p[K.HIST]?.let {
                runCatching { json.decodeFromString<List<HistEntry>>(it) }.getOrNull()
            } ?: emptyList()
            val merged = (cur + list).distinctBy { it.id }
                .sortedByDescending { it.at }
                .take(400)
            p[K.HIST] = json.encodeToString(
                kotlinx.serialization.builtins.ListSerializer(HistEntry.serializer()),
                merged
            )
        }
    }

    /** 批量写回设置（导入时用） */
    suspend fun applySettings(s: BackupSettings) = store.edit { p ->
        p[K.THEME] = s.theme
        p[K.MIRROR] = s.useMirror
        p[K.HOST] = s.activeHost
        p[K.LAYOUT] = s.layoutMode
        p[K.PAGE_MODE] = s.pageMode
        p[K.LIB_LAYOUT] = s.libLayout
        p[K.LIB_LIST_VIEW] = s.libListView
        p[K.ADULT_UNLOCK] = s.adultUnlock
        p[K.CACHE_LIMIT_MB] = s.cacheLimitMb.toString()
        if (s.apiKey.isBlank()) p.remove(K.API_KEY) else p[K.API_KEY] = s.apiKey
    }
}

/* ===================================================================
   收藏 / 记录：列表视图、排序、手动顺序、位置锁定
   =================================================================== */

/** 排序键：name 名称、time 时间、size 文件大小 */
enum class LibSort(val key: String, val label: String) {
    TIME("time", "时间"),
    NAME("name", "名称"),
    SIZE("size", "大小"),
}

/** 三个页面各自的视图与排序配置 */
data class LibViewConfig(
    val listView: Boolean = false,
    val sort: LibSort = LibSort.TIME,
    val ascending: Boolean = false,
    /** 用户手动拖动后的 id 顺序；为空表示未手动排过 */
    val manualOrder: List<String> = emptyList(),
    /** 被锁定的 id：换用其他排序时这些项位置不变 */
    val locked: Set<String> = emptySet(),
)

/**
 * 按配置排序列表。
 *
 * 锁定项保持它们在 [LibViewConfig.manualOrder]（或原始顺序）中的位置，
 * 其余项按 sort 规则重排后依次填入非锁定槽位。
 * 这样换排序方式时，被锁定的图不会移动。
 */
fun <T> applyLibSort(
    items: List<T>,
    cfg: LibViewConfig,
    id: (T) -> String,
    name: (T) -> String,
    time: (T) -> Long,
    size: (T) -> Long,
): List<T> {
    if (items.isEmpty()) return items

    // 基础顺序：有手动顺序就按它，否则保持传入顺序
    val base = if (cfg.manualOrder.isEmpty()) items
    else {
        val rank = cfg.manualOrder.withIndex().associate { it.value to it.index }
        items.sortedBy { rank[id(it)] ?: Int.MAX_VALUE }
    }

    if (cfg.locked.isEmpty()) {
        val sorted = when (cfg.sort) {
            LibSort.NAME -> base.sortedBy { name(it).lowercase() }
            LibSort.TIME -> base.sortedBy { time(it) }
            LibSort.SIZE -> base.sortedBy { size(it) }
        }
        return if (cfg.ascending) sorted else sorted.reversed()
    }

    // 锁定项占住原槽位，其余排序后填空
    val slots = base.indices.toList()
    val lockedSlots = mutableMapOf<Int, T>()
    val free = mutableListOf<T>()
    base.forEachIndexed { i, item ->
        if (id(item) in cfg.locked) lockedSlots[i] = item else free.add(item)
    }
    val sortedFree = when (cfg.sort) {
        LibSort.NAME -> free.sortedBy { name(it).lowercase() }
        LibSort.TIME -> free.sortedBy { time(it) }
        LibSort.SIZE -> free.sortedBy { size(it) }
    }.let { if (cfg.ascending) it else it.reversed() }

    var k = 0
    return slots.map { i -> lockedSlots[i] ?: sortedFree[k++] }
}

/**
 * 手动拖动排序：把 from 位置的项移动到 to 位置。
 * 锁定项视为"固定槽位"——拖动时跳过它们，只在非锁定项之间重排。
 */
fun reorderManual(
    currentOrder: List<String>,
    locked: Set<String>,
    fromId: String,
    toId: String,
): List<String> {
    if (fromId == toId) return currentOrder
    if (fromId in locked || toId in locked) return currentOrder

    val list = currentOrder.toMutableList()
    val from = list.indexOf(fromId)
    val to = list.indexOf(toId)
    if (from < 0 || to < 0) return currentOrder
    list.removeAt(from)
    list.add(to, fromId)
    return list
}
