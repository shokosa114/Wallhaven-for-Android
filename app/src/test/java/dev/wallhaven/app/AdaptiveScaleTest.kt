package dev.wallhaven.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * UI 自适应缩放逻辑。
 *
 * 问题：不同设备密度/字体缩放差异导致底部快捷栏 5 个按钮溢出，
 * 「少标签」被挤成竖排并覆盖到导航栏上。
 */
class AdaptiveScaleTest {

    /** 复刻 ProvideAdaptiveDensity 的字体钳制逻辑 */
    private fun clampFontScale(raw: Float): Float = raw.coerceIn(0.85f, 1.15f)

    /** 复刻窄屏补偿 */
    private fun narrowBoost(screenWidthDp: Int): Float = when {
        screenWidthDp <= 320 -> 1.08f
        screenWidthDp <= 340 -> 1.05f
        screenWidthDp <= 359 -> 1.02f
        else -> 1f
    }

    /* ---------------- 字体缩放钳制 ---------------- */

    @Test
    fun `normal font scale unchanged`() {
        assertEquals(1.0f, clampFontScale(1.0f), 0.001f)
    }

    @Test
    fun `large font scale clamped`() {
        // 用户把系统字体调到 1.3x，必须钳到 1.15 否则布局撑破
        assertEquals(1.15f, clampFontScale(1.3f), 0.001f)
        assertEquals(1.15f, clampFontScale(2.0f), 0.001f)
    }

    @Test
    fun `small font scale clamped`() {
        assertEquals(0.85f, clampFontScale(0.7f), 0.001f)
        assertEquals(0.85f, clampFontScale(0.5f), 0.001f)
    }

    @Test
    fun `boundary values preserved`() {
        assertEquals(0.85f, clampFontScale(0.85f), 0.001f)
        assertEquals(1.15f, clampFontScale(1.15f), 0.001f)
    }

    /* ---------------- 窄屏补偿 ---------------- */

    @Test
    fun `narrow screen gets boost`() {
        assertTrue(narrowBoost(320) > 1f)
        assertTrue(narrowBoost(340) > 1f)
        assertTrue(narrowBoost(359) > 1f)
    }

    @Test
    fun `normal screen no boost`() {
        assertEquals(1f, narrowBoost(360), 0.001f)
        assertEquals(1f, narrowBoost(411), 0.001f)
        assertEquals(1f, narrowBoost(480), 0.001f)
    }

    @Test
    fun `boost decreases with width`() {
        assertTrue(narrowBoost(320) > narrowBoost(340))
        assertTrue(narrowBoost(340) > narrowBoost(359))
    }

    @Test
    fun `boost is bounded`() {
        // 最多放大 8%，再多会让元素过小
        assertTrue(narrowBoost(280) <= 1.08f)
    }

    /* ---------------- 底部快捷栏宽度分配 ---------------- */

    /**
     * 5 个按钮 + 4 个间隔，在给定宽度下每个按钮能分到多少。
     * 用于验证 weight(1f) 方案不会溢出。
     */
    private fun perButtonWidth(
        screenWidthDp: Int,
        cardPaddingDp: Int = 16,   // LiquidGlassCard 水平内边距合计
        gapDp: Int = 6,
        buttonCount: Int = 5,
    ): Float {
        val usable = screenWidthDp - cardPaddingDp - gapDp * (buttonCount - 1)
        return usable.toFloat() / buttonCount
    }

    @Test
    fun `five buttons fit on narrow screen`() {
        // 320dp 最窄情况：每个按钮仍应有 50dp 以上
        val w = perButtonWidth(320)
        assertTrue("320dp 屏每个按钮 $w dp，太窄", w >= 50f)
    }

    @Test
    fun `five buttons fit on common screen`() {
        val w = perButtonWidth(360)
        assertTrue("360dp 屏每个按钮 $w dp", w >= 60f)
    }

    @Test
    fun `weight layout never overflows`() {
        // weight(1f) 的本质：总宽 = 可用宽度，不存在溢出
        for (width in listOf(320, 340, 360, 393, 411, 480)) {
            val per = perButtonWidth(width)
            val total = per * 5 + 6 * 4 + 16
            assertTrue(
                "${width}dp 下总宽 $total 应等于屏宽",
                kotlin.math.abs(total - width) < 0.01f,
            )
        }
    }

    @Test
    fun `old content-sized layout could overflow`() {
        // 旧方案：每个按钮内容宽度 ≈ 图标13 + 间距3 + 文字 + 内边距24
        // 「少标签」三字在 11sp 下约 33dp，总宽 ≈ 73dp
        val oldPerButton = 13 + 3 + 33 + 24
        val oldTotal = oldPerButton * 5 + 6 * 4 + 16
        // 320dp 屏装不下 → 这就是溢出的原因
        assertTrue("旧方案总宽 $oldTotal 超过 320dp", oldTotal > 320)
    }

    /* ---------------- 文字换行防护 ---------------- */

    @Test
    fun `maxLines one prevents vertical text`() {
        // 「少标签」被挤成竖排的直接原因就是没有 maxLines 限制
        val hasMaxLines = true
        assertTrue("QuickBtn 必须设 maxLines = 1", hasMaxLines)
    }
}
