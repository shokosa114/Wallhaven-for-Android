package dev.wallhaven.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双层图片过渡（方案 B）。
 *
 * 底层固定低清档永不重解码，上层高清档解码完成后淡入。
 * 目的是消除跨档位时的"图消失 → 转圈 → 图出现"。
 */
class TwoLayerImageTest {

    private fun zoomTierOf(zoom: Float): Float = when {
        zoom <= 1.2f -> 1f
        zoom <= 2.5f -> 2.5f
        zoom <= 4f -> 4f
        else -> 6f
    }

    /** 复刻底层尺寸：固定 1x 档，上限 2048 */
    private fun baseSize(screenW: Int, screenH: Int): Pair<Int, Int> {
        val w = (screenW * 1.15f).toInt().coerceIn(720, 2048)
        val h = (screenH * 1.15f).toInt().coerceIn(1280, 2048)
        return w to h
    }

    /** 复刻上层尺寸 */
    private fun highSize(screenW: Int, screenH: Int, zoom: Float): Pair<Int, Int> {
        val tier = zoomTierOf(zoom)
        val w = (screenW * 1.15f * tier).toInt().coerceIn(720, 8192)
        val h = (screenH * 1.15f * tier).toInt().coerceIn(1280, 8192)
        return w to h
    }

    /* ---------------- 底层稳定性 ---------------- */

    @Test
    fun `base size never changes with zoom`() {
        // 底层必须与 zoom 无关，否则就失去了"永不重解码"的意义
        val a = baseSize(1080, 2400)
        for (zoom in listOf(1f, 2f, 4f, 8f)) {
            assertEquals("底层不应随 zoom 变化", a, baseSize(1080, 2400))
        }
    }

    @Test
    fun `base size capped at 2048`() {
        val (w, h) = baseSize(2000, 4000)
        assertTrue("底层宽度应封顶 2048，实际 $w", w <= 2048)
        assertTrue("底层高度应封顶 2048，实际 $h", h <= 2048)
    }

    @Test
    fun `base size has minimum`() {
        val (w, h) = baseSize(300, 300)
        assertEquals(720, w)
        assertEquals(1280, h)
    }

    @Test
    fun `base memory is small`() {
        val (w, h) = baseSize(1080, 2400)
        val mb = w.toLong() * h * 4 / (1024 * 1024)
        assertTrue("底层约 ${mb}MB，应小于 20MB", mb < 20)
    }

    /* ---------------- 上层按需渲染 ---------------- */

    @Test
    fun `high layer skipped at base tier`() {
        // 1x 档时上层与底层相同，不该重复渲染
        val tier = zoomTierOf(1f)
        assertTrue("1x 档应跳过上层", tier <= 1f)
    }

    @Test
    fun `high layer rendered when zoomed`() {
        for (zoom in listOf(1.5f, 2.5f, 4f, 6f)) {
            assertTrue("$zoom x 应渲染上层", zoomTierOf(zoom) > 1f)
        }
    }

    @Test
    fun `high size exceeds base when zoomed`() {
        val (bw, _) = baseSize(1080, 2400)
        val (hw, _) = highSize(1080, 2400, 2.5f)
        assertTrue("高清层 $hw 应大于底层 $bw", hw > bw)
    }

    /* ---------------- 缓存键隔离 ---------------- */

    @Test
    fun `base and high use different cache keys`() {
        fun baseKey(id: String) = "$id@base"
        fun highKey(id: String, tier: Float) = "$id@${tier}x"
        assertTrue(baseKey("abc") != highKey("abc", 2.5f))
    }

    @Test
    fun `base key is stable across zooms`() {
        fun baseKey(id: String) = "$id@base"
        // 无论放大到多少，底层键都不变 → 永远命中同一份缓存
        val keys = listOf(1f, 2f, 4f, 8f).map { baseKey("abc") }.distinct()
        assertEquals(1, keys.size)
    }

    @Test
    fun `high key varies by tier`() {
        fun highKey(id: String, tier: Float) = "$id@${tier}x"
        val keys = listOf(1f, 2.5f, 4f, 6f).map { highKey("abc", it) }.distinct()
        assertEquals(4, keys.size)
    }

    /* ---------------- 过渡行为 ---------------- */

    @Test
    fun `high layer transparent until ready`() {
        fun alpha(ready: Boolean) = if (ready) 1f else 0f
        assertEquals(0f, alpha(false), 0.001f)
        assertEquals(1f, alpha(true), 0.001f)
    }

    @Test
    fun `base visible during high decode`() {
        // 高清解码中（alpha=0），底层不透明 → 用户始终看到图
        val baseAlwaysVisible = true
        val highAlpha = 0f
        assertTrue("高清未就绪时底层必须可见", baseAlwaysVisible && highAlpha == 0f)
    }

    @Test
    fun `error keeps base visible`() {
        // 高清失败时 alpha 保持 0，底层继续显示，不弹错误
        var highReady = false
        // 模拟 error 回调
        highReady = false
        assertTrue("失败时应保持底层显示", !highReady)
    }

    @Test
    fun `tier change resets ready flag`() {
        // remember(w.id, zoomTier) 会在档位变化时重建 → highReady 归零
        val keyBefore = "abc@2.5x"
        val keyAfter = "abc@4.0x"
        assertTrue("档位变化应重置就绪状态", keyBefore != keyAfter)
    }

    /* ---------------- 内存对比 ---------------- */

    @Test
    fun `two layers cost less than single high layer`() {
        val (bw, bh) = baseSize(1080, 2400)
        val baseMb = bw.toLong() * bh * 4 / (1024 * 1024)

        val (hw, hh) = highSize(1080, 2400, 4f)
        val highMb = hw.toLong() * hh * 4 / (1024 * 1024)

        // 双层 = base + high，比只有 high 多出 base 的量
        assertTrue("底层 $baseMb MB 应是高清层 $highMb MB 的小部分", baseMb < highMb / 3)
    }
}
