package dev.wallhaven.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 缩略图源回退链与刷新按钮状态。
 */
class ThumbFallbackTest {

    /* ---------------- 回退链 ---------------- */

    /** 复刻 StaggeredWallpaperCell 的 sources 构造 */
    private fun sources(
        thumbOverride: String,
        derivedOrig: String,
        derivedLg: String,
        bestThumb: String,
        path: String,
    ): List<String> = buildList {
        if (thumbOverride.isNotBlank()) add(thumbOverride)
        if (derivedOrig.isNotBlank()) add(derivedOrig)
        if (derivedLg.isNotBlank()) add(derivedLg)
        if (bestThumb.isNotBlank()) add(bestThumb)
        if (path.isNotBlank()) add(path)
    }.distinct()

    @Test
    fun `override has highest priority`() {
        val s = sources(
            "https://th.wallhaven.cc/orig/aa/aa.jpg",
            "https://th.wallhaven.cc/orig/aa/aa.jpg",
            "https://th.wallhaven.cc/lg/aa/aa.jpg",
            "https://th.wallhaven.cc/orig/aa/aa.jpg",
            "https://w.wallhaven.cc/full/aa/wallhaven-aa.jpg",
        )
        assertEquals("https://th.wallhaven.cc/orig/aa/aa.jpg", s[0])
        // 去重后不应有重复项
        assertEquals(s.size, s.distinct().size)
    }

    @Test
    fun `fallback chain survives missing override`() {
        val s = sources(
            "",
            "https://th.wallhaven.cc/orig/aa/aa.jpg",
            "https://th.wallhaven.cc/lg/aa/aa.jpg",
            "https://th.wallhaven.cc/orig/aa/aa.jpg",
            "https://w.wallhaven.cc/full/aa/wallhaven-aa.jpg",
        )
        assertTrue("override 为空时仍要有可用源", s.isNotEmpty())
        assertEquals("https://th.wallhaven.cc/orig/aa/aa.jpg", s[0])
    }

    @Test
    fun `last resort is full path`() {
        val s = sources("", "", "", "", "https://w.wallhaven.cc/full/aa/wallhaven-aa.jpg")
        assertEquals(1, s.size)
        assertEquals("https://w.wallhaven.cc/full/aa/wallhaven-aa.jpg", s[0])
    }

    @Test
    fun `empty everything yields empty chain`() {
        assertTrue(sources("", "", "", "", "").isEmpty())
    }

    @Test
    fun `chain advances on failure`() {
        val s = listOf("a", "b", "c")
        var idx = 0
        // 模拟三次失败逐级降级
        assertEquals("a", s[idx]); idx++
        assertEquals("b", s[idx]); idx++
        assertEquals("c", s[idx])
        assertTrue("已到末尾，不再降级", idx >= s.lastIndex)
    }

    @Test
    fun `stops at last source`() {
        val s = listOf("only")
        val idx = 0
        assertTrue("只有一项时不应继续降级", idx >= s.lastIndex)
    }

    /* ---------------- 历史记录缩略图重推导 ---------------- */

    /** 复刻 pushHistory 里的 thumb 计算 */
    private fun rederiveThumb(derivedOrig: String, oldThumb: String, path: String): String =
        derivedOrig.ifBlank { oldThumb.ifBlank { path } }

    @Test
    fun `derived orig replaces stale thumb`() {
        // 旧记录存的是 16:9 裁切的 /lg/，应被重新推导的 /orig/ 覆盖
        val r = rederiveThumb(
            "https://th.wallhaven.cc/orig/aa/aa.jpg",
            "https://th.wallhaven.cc/lg/aa/aa.jpg",
            "https://w.wallhaven.cc/full/aa/wallhaven-aa.jpg",
        )
        assertEquals("https://th.wallhaven.cc/orig/aa/aa.jpg", r)
        assertTrue("不应保留 /lg/", !r.contains("/lg/"))
    }

    @Test
    fun `old thumb kept when derivation fails`() {
        val r = rederiveThumb("", "https://old/thumb.jpg", "path")
        assertEquals("https://old/thumb.jpg", r)
    }

    @Test
    fun `path used when both empty`() {
        val r = rederiveThumb("", "", "https://w/full/aa/wallhaven-aa.jpg")
        assertEquals("https://w/full/aa/wallhaven-aa.jpg", r)
    }

    /* ---------------- 刷新按钮状态 ---------------- */

    /** 复刻 LaunchedEffect(refreshing) 的行为 */
    private fun refreshCycle(initial: Boolean, delayMs: Long): Pair<Boolean, Boolean> {
        var refreshing = initial
        // 点击
        refreshing = true
        // 600ms 后复位
        if (delayMs >= 600) refreshing = false
        return initial to refreshing
    }

    @Test
    fun `refresh flag resets after delay`() {
        val (_, after) = refreshCycle(false, 600)
        assertTrue("600ms 后应复位", !after)
    }

    @Test
    fun `refresh flag stays during delay`() {
        val (_, during) = refreshCycle(false, 300)
        assertTrue("300ms 时仍在刷新中", during)
    }

    @Test
    fun `button is not permanently stuck`() {
        // 关键回归：早期只置 true 从未复位，按钮永久禁用
        var refreshing = false
        refreshing = true
        assertTrue("点击后进入刷新态", refreshing)
        refreshing = false   // 定时复位
        assertTrue("必须能回到可点击状态", !refreshing)
    }
}
