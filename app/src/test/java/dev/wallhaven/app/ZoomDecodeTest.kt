package dev.wallhaven.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 大图缩放时的解码分辨率。
 *
 * 问题：详情页按屏幕尺寸（1.15x）固定解码，
 * 16000x9000 的原图只解出约 1240x2760，放大到 2x 以上就明显发虚。
 */
class ZoomDecodeTest {

    /** 复刻 DetailScreen 里的档位映射 */
    private fun zoomTierOf(zoom: Float): Float = when {
        zoom <= 1.2f -> 1f
        zoom <= 2.5f -> 2.5f
        zoom <= 4f -> 4f
        else -> 6f
    }

    /** 复刻解码尺寸计算 */
    private fun decodeSize(
        screenW: Int,
        screenH: Int,
        zoom: Float,
        cap: Int = 8192,
    ): Pair<Int, Int> {
        val tier = zoomTierOf(zoom)
        val w = (screenW * 1.15f * tier).toInt().coerceIn(720, cap)
        val h = (screenH * 1.15f * tier).toInt().coerceIn(1280, cap)
        return w to h
    }

    /* ---------------- 档位映射 ---------------- */

    @Test
    fun `normal zoom uses base tier`() {
        assertEquals(1f, zoomTierOf(1f), 0.001f)
        assertEquals(1f, zoomTierOf(1.2f), 0.001f)
    }

    @Test
    fun `medium zoom uses 2_5x tier`() {
        assertEquals(2.5f, zoomTierOf(1.5f), 0.001f)
        assertEquals(2.5f, zoomTierOf(2.5f), 0.001f)
    }

    @Test
    fun `high zoom uses 4x tier`() {
        assertEquals(4f, zoomTierOf(3f), 0.001f)
        assertEquals(4f, zoomTierOf(4f), 0.001f)
    }

    @Test
    fun `extreme zoom uses 6x tier`() {
        assertEquals(6f, zoomTierOf(5f), 0.001f)
        assertEquals(6f, zoomTierOf(10f), 0.001f)
    }

    @Test
    fun `tiers are monotonic`() {
        var prev = 0f
        for (z in listOf(1f, 1.5f, 2.5f, 3f, 4f, 6f, 10f)) {
            val t = zoomTierOf(z)
            assertTrue("档位应随放大倍数不减", t >= prev)
            prev = t
        }
    }

    @Test
    fun `tier is discrete`() {
        // 离散化才能避免捏合过程中每帧重新解码
        val values = (10..60).map { zoomTierOf(it / 10f) }.distinct()
        assertTrue("档位数量应很少，实际 ${values.size}", values.size <= 4)
    }

    /* ---------------- 解码尺寸 ---------------- */

    @Test
    fun `zoomed decode is larger than base`() {
        val (w1, _) = decodeSize(1080, 2400, 1f)
        val (w2, _) = decodeSize(1080, 2400, 2.5f)
        val (w3, _) = decodeSize(1080, 2400, 4f)
        assertTrue("2.5x 档应解更大", w2 > w1)
        assertTrue("4x 档应更大", w3 > w2)
    }

    @Test
    fun `base decode is roughly screen size`() {
        val (w, h) = decodeSize(1080, 2400, 1f)
        assertEquals(1242, w)
        assertEquals(2760, h)
    }

    @Test
    fun `decode capped at 8192`() {
        val (w, h) = decodeSize(1440, 3200, 6f)
        assertTrue("宽度不应超过上限", w <= 8192)
        assertTrue("高度不应超过上限", h <= 8192)
    }

    @Test
    fun `decode has minimum`() {
        val (w, h) = decodeSize(100, 100, 1f)
        assertEquals(720, w)
        assertEquals(1280, h)
    }

    @Test
    fun `4x tier gives enough pixels for zoom`() {
        // 1080 屏放大 4 倍时，视觉需要约 4320 像素宽
        // 解码到 4096 已经接近，配合 INEXACT 精度够用
        val (w, _) = decodeSize(1080, 2400, 4f)
        val needed = 1080 * 4
        assertTrue(
            "解码 $w 应接近需求 $needed 的 95% 以上",
            w >= needed * 0.95f,
        )
    }

    /* ---------------- 与旧方案对比 ---------------- */

    @Test
    fun `old fixed decode was insufficient when zoomed`() {
        // 旧方案：始终按 1.15x 屏幕解码
        val oldW = (1080 * 1.15f).toInt()
        // 放大 4 倍时实际需要
        val neededW = 1080 * 4
        assertTrue(
            "旧方案 $oldW 远小于需求 $neededW",
            oldW < neededW / 3,
        )
    }

    @Test
    fun `huge source is downscaled sensibly`() {
        // 16000x9000 原图，4x 档解码约 4968 宽，远小于原图
        val (w, h) = decodeSize(1080, 2400, 4f)
        assertTrue("应小于原图 16000，实际 $w", w < 16000)
        assertTrue("应大于基础解码 1242，实际 $w", w > 1242)
        assertTrue("竖屏解码高度应大于宽度", h > w)
    }

    /* ---------------- 内存缓存键 ---------------- */

    @Test
    fun `different tiers use different cache keys`() {
        fun key(id: String, tier: Float) = "$id@${tier}x"
        val k1 = key("abc", 1f)
        val k2 = key("abc", 4f)
        assertTrue("不同档位必须用不同键，否则会命中旧的低分辨率位图", k1 != k2)
    }

    @Test
    fun `same tier reuses cache key`() {
        fun key(id: String, tier: Float) = "$id@${tier}x"
        assertEquals(key("abc", 2.5f), key("abc", 2.5f))
    }
}
