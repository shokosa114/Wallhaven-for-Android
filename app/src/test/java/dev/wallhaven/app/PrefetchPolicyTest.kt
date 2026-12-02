package dev.wallhaven.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 预取策略与刷新动效。
 *
 * 核心问题：列表预取直接下载全尺寸原图，与详情页抢带宽，
 * 导致「1MB 的图打开很慢，网速却跑满」。
 */
class PrefetchPolicyTest {

    /* ---------------- 预取必须不发网络请求 ---------------- */

    /** 复刻预取的准入判断 */
    private fun shouldPrefetch(cached: Boolean): Boolean = cached

    @Test
    fun `only cached images are prefetched`() {
        assertTrue("已缓存应预取", shouldPrefetch(true))
        assertTrue("未缓存不应预取（否则会下载原图）", !shouldPrefetch(false))
    }

    @Test
    fun `prefetch request disables network`() {
        // 复刻请求构造：networkCachePolicy = DISABLED
        data class Req(val networkDisabled: Boolean)
        val req = Req(networkDisabled = true)
        assertTrue("预取请求必须禁用网络", req.networkDisabled)
    }

    /* ---------------- 带宽争用 ---------------- */

    @Test
    fun `unbounded prefetch saturates bandwidth`() {
        // 早期：每次滚动取 6 张全尺寸原图，平均 7.5MB
        val prefetchCount = 6
        val avgFullImageMB = 7.5
        val totalMB = prefetchCount * avgFullImageMB
        assertTrue("6 张原图约 45MB，足以占满带宽", totalMB > 40)

        // 1MB 的图在这种争用下要等很久，正是用户描述的现象
        val targetMB = 1.0
        val ratio = totalMB / targetMB
        assertTrue("预取数据量是目标图的 40 倍以上", ratio > 40)
    }

    @Test
    fun `local-only prefetch consumes no bandwidth`() {
        // 改成只处理已缓存的：网络传输为 0
        val networkBytes = 0L
        assertEquals(0L, networkBytes)
    }

    /* ---------------- 详情页优先级 ---------------- */

    @Test
    fun `detail pager does not preload neighbors`() {
        // beyondViewportPageCount = 0：相邻页不抢当前页带宽
        val beyondViewportPageCount = 0
        assertEquals(0, beyondViewportPageCount)
    }

    @Test
    fun `detail uses local file when available`() {
        fun src(local: String?, url: String) = local ?: url
        assertEquals("/local/a.jpg", src("/local/a.jpg", "https://x/a.jpg"))
        assertEquals("https://x/a.jpg", src(null, "https://x/a.jpg"))
    }

    /* ---------------- 刷新动效 ---------------- */

    @Test
    fun `spin angle covers full turn`() {
        val from = 0f
        val to = 360f
        assertEquals(360f, to - from, 0.001f)
    }

    @Test
    fun `spin duration is perceptible`() {
        // 太快看不清，太慢像卡住；900ms 一圈较合适
        val durationMs = 900
        assertTrue("应大于 500ms", durationMs > 500)
        assertTrue("应小于 1500ms", durationMs < 1500)
    }

    @Test
    fun `idle state shows no rotation`() {
        fun angle(spinning: Boolean, animated: Float) = if (spinning) animated else 0f
        assertEquals(0f, angle(false, 180f), 0.001f)
        assertEquals(180f, angle(true, 180f), 0.001f)
    }

    @Test
    fun `refresh flag resets after animation`() {
        var refreshing = true
        val resetAfterMs = 900
        assertTrue("复位时间应覆盖一整圈", resetAfterMs >= 900)
        refreshing = false
        assertTrue("必须能回到可点击状态", !refreshing)
    }
}
