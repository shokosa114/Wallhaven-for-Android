package dev.wallhaven.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy
import dev.wallhaven.app.data.Http
import dev.wallhaven.app.data.ImageCacheProbe
import dev.wallhaven.app.data.Mirror
import dev.wallhaven.app.data.Prefs
import dev.wallhaven.app.data.Repo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class WallhavenApp : Application(), ImageLoaderFactory {

    lateinit var prefs: Prefs
        private set

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 图片缓存上限（字节）。默认 5GB，可由设置修改。 */
    @Volatile
    private var cacheLimitBytes: Long = 5120L * 1024 * 1024

    /**
     * 更新缓存上限并按新上限淘汰。
     *
     * Coil 的 DiskCache 上限在 ImageLoader 创建时固定，改设置后不会生效。
     *
     * 早期实现直接删缓存文件，绕过了 Coil 的 journal 索引 —— journal 里会残留
     * 指向已删文件的记录，后续读取该 key 时失败一次。现在改为重建 ImageLoader：
     * Coil 打开 DiskCache 时会按新上限做 LRU 裁剪，journal 与数据文件始终一致。
     */
    fun updateCacheLimit(mb: Int) {
        val newLimit = mb.toLong() * 1024 * 1024
        if (newLimit == cacheLimitBytes) return
        cacheLimitBytes = newLimit
        appScope.launch {
            runCatching {
                // 重建：新 DiskCache 打开时按 maxSizeBytes 自动裁剪最旧条目
                coil.Coil.setImageLoader(buildImageLoader())
                ImageCacheProbe.invalidateAll()
            }
        }
    }

    /** 当前图片缓存占用（字节） */
    fun imageCacheSize(): Long {
        val d = cacheDir.resolve("image_cache")
        if (!d.exists()) return 0L
        return d.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun clearImageCache() {
        val d = cacheDir.resolve("image_cache")
        d.deleteRecursively()
        d.mkdirs()
        // 清掉探测缓存，否则会误判为仍命中而继续引用已删除的原图
        ImageCacheProbe.invalidateAll()
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        prefs = Prefs(this)

        appScope.launch {
            Mirror.useMirror = prefs.getUseMirror()
            Mirror.activeHost = prefs.getActiveHost()
            Repo.adultUnlocked = prefs.getAdultUnlock()
            Repo.blocklist = prefs.getBlocklist()
            updateCacheLimit(prefs.getCacheLimitMb())
            val key = prefs.getApiKey()
            Repo.apiKey = key.ifBlank { null }
            // 修复历史记录里失效的缩略图地址（老数据迁移，一次性）
            runCatching { prefs.repairHistoryThumbs() }
        }
    }

    /**
     * Coil：图片走专门的高并发 OkHttp + 独立磁盘缓存，
     * 等价于 Web 版里 /img 代理 + 7 天缓存的那一层。
     */
    override fun newImageLoader(): ImageLoader = buildImageLoader()

    private fun buildImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .okHttpClient { Http.images }
        .memoryCache {
            MemoryCache.Builder(this)
                // 内存缓存占 1/3：详情页大图命中后翻页/返回几乎瞬开
                .maxSizePercent(0.33)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(cacheDir.resolve("image_cache"))
                .maxSizeBytes(cacheLimitBytes)
                .build()
        }
        .diskCachePolicy(CachePolicy.ENABLED)
        .memoryCachePolicy(CachePolicy.ENABLED)
        .allowHardware(true)
        .crossfade(220)
        .respectCacheHeaders(false)
        .build()

    companion object {
        lateinit var instance: WallhavenApp
            private set
    }
}
