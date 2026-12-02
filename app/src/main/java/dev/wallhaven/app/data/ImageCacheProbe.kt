package dev.wallhaven.app.data

import android.content.Context
import coil.Coil
import java.util.concurrent.ConcurrentHashMap

/**
 * 图片磁盘缓存探测。
 *
 * Coil 的缩略图请求用 URL 作为 diskCacheKey（见 [thumbCacheKey]），
 * 因此可以直接用同一个 key 查询缓存是否已有副本。
 *
 * 用途：列表刷新时，若某张图的**原图**已在缓存里，
 * 就把缩略图源换成该原图 URL —— 命中缓存不产生网络请求，
 * 但分辨率比 300px 的 /orig/ 缩略图高得多，显示更清晰。
 */
@OptIn(coil.annotation.ExperimentalCoilApi::class)
object ImageCacheProbe {

    /** 缓存命中结果的内存缓存，避免每次刷新都打开 snapshot */
    private val memo = ConcurrentHashMap<String, Boolean>()

    /** 统一的 diskCacheKey：直接用 URL，便于跨组件复用 */
    fun thumbCacheKey(url: String): String = "thumb:$url"

    fun fullCacheKey(url: String): String = "full:$url"

    /**
     * 原图是否已在磁盘缓存中。
     *
     * 注意：只缓存「命中」结果，不缓存 miss。
     * 早期版本用 getOrPut 把 false 也记下来，导致首次扫描（缓存为空）之后
     * 即使图片已经下载进缓存，仍然一直返回 false —— 刷新按钮因此完全失效。
     */
    fun hasFull(ctx: Context, url: String): Boolean {
        if (url.isBlank()) return false
        val key = fullCacheKey(url)
        if (memo[key] == true) return true
        val hit = probe(ctx, key)
        if (hit) memo[key] = true else memo.remove(key)
        return hit
    }

    /** 缩略图是否已在磁盘缓存中（同样只缓存命中） */
    fun hasThumb(ctx: Context, url: String): Boolean {
        if (url.isBlank()) return false
        val key = thumbCacheKey(url)
        if (memo[key] == true) return true
        val hit = probe(ctx, key)
        if (hit) memo[key] = true else memo.remove(key)
        return hit
    }

    /**
     * 清理某张图在缓存里的副本（下载到本地后调用）。
     *
     * 本地已有原图，缓存那份不再需要，留着只会占空间、
     * 并在列表里与本地文件竞争显示。
     */
    fun evictFromCache(ctx: Context, url: String) {
        if (url.isBlank()) return
        runCatching {
            val cache = Coil.imageLoader(ctx).diskCache
            // 两种 key 都要清：缩略图与原图
            cache?.remove(thumbCacheKey(url))
            cache?.remove(fullCacheKey(url))
        }
        invalidate(url)
    }

    private fun probe(ctx: Context, key: String): Boolean = runCatching {
        val cache = Coil.imageLoader(ctx).diskCache ?: return false
        val snapshot = cache.openSnapshot(key) ?: return false
        val ok = snapshot.data.toFile().length() > 0L
        snapshot.close()
        ok
    }.getOrDefault(false)

    /** 清空探测结果（清理缓存后必须调用，否则会误判为仍命中） */
    fun invalidateAll() = memo.clear()

    fun invalidate(url: String) {
        memo.remove(thumbCacheKey(url))
        memo.remove(fullCacheKey(url))
    }
}
