package dev.wallhaven.app.data

import android.content.Context
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/* ===================================================================
   配置备份：导入 / 导出
   只包含「设置 + 收藏 + 浏览记录」，不含缓存与已下载文件。
   导出格式为 .whbak（本质是 JSON）
   =================================================================== */

@Serializable
data class BackupPayload(
    val format: String = "wallhaven-backup",
    val version: Int = 1,
    val exportedAt: Long = 0,
    /** 筛选条件 */
    val filters: PersistedFilters? = null,
    /** 布局 / 加载 / 主题 / 数据源等设置 */
    val settings: BackupSettings = BackupSettings(),
    val favorites: List<FavEntry> = emptyList(),
    val history: List<HistEntry> = emptyList(),
    val searchHistory: List<String> = emptyList(),
    val tagSearchHistory: List<String> = emptyList(),
    val blocklist: List<String> = emptyList(),
)

@Serializable
data class BackupSettings(
    val theme: String = "system",
    val useMirror: Boolean = true,
    val activeHost: String = "wallhaven.clbug.com",
    val layoutMode: String = "waterfall",
    val pageMode: String = "infinite",
    val libLayout: String = "waterfall",
    val libListView: Boolean = false,
    val adultUnlock: Boolean = false,
    val cacheLimitMb: Int = 5120,
    val apiKey: String = "",
)

object Backup {

    /** 备份文件后缀。用 json 便于用户直接查看/编辑内容 */
    const val EXT = "json"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    /** 默认文件名：wallhaven-20261201-123456.whbak */
    fun defaultName(now: Long = System.currentTimeMillis()): String {
        val fmt = java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.US)
        return "wallhaven-${fmt.format(java.util.Date(now))}.$EXT"
    }

    suspend fun export(ctx: Context, prefs: Prefs): String {
        val payload = BackupPayload(
            exportedAt = System.currentTimeMillis(),
            filters = prefs.filters.first(),
            settings = BackupSettings(
                theme = prefs.theme.first(),
                useMirror = prefs.useMirror.first(),
                activeHost = prefs.activeHost.first(),
                layoutMode = prefs.layoutMode.first(),
                pageMode = prefs.pageMode.first(),
                libLayout = prefs.libLayout.first(),
                libListView = prefs.libListView.first(),
                adultUnlock = prefs.adultUnlock.first(),
                cacheLimitMb = prefs.cacheLimitMb.first(),
                apiKey = prefs.getApiKey(),
            ),
            favorites = prefs.favorites.first(),
            history = prefs.history.first(),
            searchHistory = prefs.searchHistory.first(),
            tagSearchHistory = prefs.tagSearchHistory.first(),
            blocklist = prefs.blocklist.first(),
        )
        return json.encodeToString(BackupPayload.serializer(), payload)
    }

    /** 解析并写回。返回 (收藏数, 记录数)，失败抛异常。 */
    suspend fun import(ctx: Context, prefs: Prefs, text: String): Pair<Int, Int> {
        val p = json.decodeFromString(BackupPayload.serializer(), text)
        require(p.format == "wallhaven-backup") { "不是有效的备份文件" }

        prefs.applySettings(p.settings)
        p.filters?.let { prefs.saveFilters(it) }
        prefs.setBlocklist(p.blocklist)
        p.searchHistory.forEach { prefs.addSearch(it) }
        p.tagSearchHistory.forEach { prefs.addTagSearch(it) }

        // 收藏与记录：合并而非覆盖，避免丢失现有数据
        prefs.mergeFavorites(p.favorites)
        prefs.mergeHistory(p.history)

        return p.favorites.size to p.history.size
    }
}
