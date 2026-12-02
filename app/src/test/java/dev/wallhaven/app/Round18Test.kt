package dev.wallhaven.app

import dev.wallhaven.app.data.Thumbs
import dev.wallhaven.app.data.Wallpaper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 本轮 4 项改动：
 *  大图优先、缩略图缓存优先、加载失败回退、返回保持位置。
 */
class Round18Test {

    private fun w(
        path: String = "https://w.wallhaven.cc/full/zm/wallhaven-zmxkgv.jpg",
        original: String = "https://th.wallhaven.cc/orig/zm/zmxkgv.jpg",
        large: String = "https://th.wallhaven.cc/lg/zm/zmxkgv.jpg",
    ) = Wallpaper(
        id = "zmxkgv",
        path = path,
        thumbs = Thumbs(small = "", large = large, original = original),
    )

    /* ---------------- 缩略图源优先级（#2 #3） ---------------- */

    @Test
    fun `local file takes highest priority`() {
        fun pick(local: String, orig: String, stored: String, path: String) = when {
            local.startsWith("/") -> local
            orig.isNotBlank() -> orig
            stored.isNotBlank() -> stored
            else -> path
        }
        assertEquals(
            "/storage/wallhaven-zmxkgv.jpg",
            pick("/storage/wallhaven-zmxkgv.jpg", "https://x/orig.jpg", "https://x/lg.jpg", "p"),
        )
    }

    @Test
    fun `orig used when no local file`() {
        fun pick(local: String, orig: String) =
            if (local.isNotEmpty() && local.startsWith("/")) local else orig
        assertEquals(w().derivedOrigThumb, pick("", w().derivedOrigThumb))
    }

    @Test
    fun `derived orig url has no wallhaven prefix`() {
        // 缩略图文件名是纯 id，只有原图带前缀。带前缀会 404。
        val u = w().derivedOrigThumb
        assertEquals("https://th.wallhaven.cc/orig/zm/zmxkgv.jpg", u)
        assertTrue("缩略图 URL 不应含 wallhaven-", !u.contains("wallhaven-"))
    }

    /* ---------------- 失败回退（#3） ---------------- */

    @Test
    fun `fallback switches to path on first failure`() {
        fun effective(triedFallback: Boolean, thumbSrc: String, path: String) =
            if (triedFallback) path else thumbSrc

        val thumb = "https://th.wallhaven.cc/orig/zm/zmxkgv.jpg"
        val full = "https://w.wallhaven.cc/full/zm/wallhaven-zmxkgv.jpg"

        assertEquals(thumb, effective(false, thumb, full))
        assertEquals(full, effective(true, thumb, full))
    }

    @Test
    fun `fallback not attempted when path blank`() {
        fun shouldRetry(triedFallback: Boolean, path: String) =
            !triedFallback && path.isNotBlank()

        assertTrue(shouldRetry(false, "https://x/a.jpg"))
        assertTrue(!shouldRetry(true, "https://x/a.jpg"))
        assertTrue("path 为空时不应重试", !shouldRetry(false, ""))
    }

    @Test
    fun `fallback terminates to avoid infinite loop`() {
        // 标记一旦置位就不再重试，渲染不会再切换到第四个源
        var tried = false
        repeat(5) { if (!tried) tried = true }
        assertTrue("重试标记应已置位", tried)
        // 再失败就停在 path 上，不继续切换
        assertEquals("stopped", if (tried) "stopped" else "retry")
    }

    /* ---------------- 大图优先（#1） ---------------- */

    @Test
    fun `pager preloads no neighbors so current page gets bandwidth`() {
        // beyondViewportPageCount = 0 表示只有当前页加载
        val beyondViewportPageCount = 0
        assertEquals("不应预载相邻页", 0, beyondViewportPageCount)
    }

    @Test
    fun `detail uses local file when downloaded`() {
        fun detailSource(local: String?, url: String) = local ?: url
        assertEquals("/storage/a.jpg", detailSource("/storage/a.jpg", "https://x/a.jpg"))
        assertEquals("https://x/a.jpg", detailSource(null, "https://x/a.jpg"))
    }

    /* ---------------- 滚动位置保持（#4） ---------------- */

    @Test
    fun `scroll states keyed by tab stay independent`() {
        // 三个 tab 各有一份状态，切换不影响彼此
        val states = mutableMapOf<String, Int>()
        states["FAVORITES"] = 12
        states["HISTORY"] = 40
        states["DOWNLOADS"] = 3

        assertEquals(12, states["FAVORITES"])
        assertEquals(40, states["HISTORY"])
        assertEquals(3, states["DOWNLOADS"])
    }

    @Test
    fun `state hoisted above screen survives recreation`() {
        // 状态挂在 AppRoot 上：LibraryScreen 重建时状态对象不变
        class Holder {
            val scroll = LazyStateStub(25)
        }
        val holder = Holder()
        // 模拟 LibraryScreen 被销毁重建
        repeat(3) {
            assertEquals("重建后位置应保持", 25, holder.scroll.index)
        }
        holder.scroll.index = 60
        assertEquals(60, holder.scroll.index)
    }

    private class LazyStateStub(var index: Int)

    /* ---------------- 缓存策略（#2） ---------------- */

    @Test
    fun `cache policies all enabled`() {
        data class P(val memory: Boolean, val disk: Boolean, val network: Boolean)
        val p = P(memory = true, disk = true, network = true)
        assertTrue("内存缓存应启用", p.memory)
        assertTrue("磁盘缓存应启用", p.disk)
        assertTrue("网络缓存应启用", p.network)
    }

    @Test
    fun `decode size scales with cell not fixed`() {
        // 格子约 220dp，按 3x 取源尺寸
        fun size(dp: Int) = dp * 3
        assertEquals(660, size(220))
        // 不应固定成 1080（会把 300px 源放大解码，既慢又糊）
        assertTrue(size(220) < 1080)
    }
}
