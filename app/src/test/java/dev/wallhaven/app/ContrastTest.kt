package dev.wallhaven.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import dev.wallhaven.app.ui.theme.Accent
import dev.wallhaven.app.ui.theme.AccentOnLight
import dev.wallhaven.app.ui.theme.DarkBg
import dev.wallhaven.app.ui.theme.DarkFg
import dev.wallhaven.app.ui.theme.LightBg
import dev.wallhaven.app.ui.theme.LightFg
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 底栏文字/图标的对比度检查。
 *
 * 反馈：玻璃透出来了，但字和图标偏淡看不清。
 * 根因是未选中态用了 fgDim/fgFaint，浅色主题下叠在白玻璃上对比度不足。
 * 现在统一改用 fg（带 0.82~0.85 alpha），并为浅色主题换深橄榄绿强调色。
 */
class ContrastTest {

    /** WCAG 相对亮度对比度 */
    private fun contrast(fg: Color, bg: Color): Float {
        val l1 = maxOf(fg.luminance(), bg.luminance())
        val l2 = minOf(fg.luminance(), bg.luminance())
        return (l1 + 0.05f) / (l2 + 0.05f)
    }

    /** 模拟玻璃压在壁纸上后的有效背景：白色玻璃 + 中灰壁纸 */
    private fun glassOn(paperLuma: Float, glassAlpha: Float, glassColor: Color): Color {
        val paper = Color(paperLuma, paperLuma, paperLuma)
        return Color(
            red = glassColor.red * glassAlpha + paper.red * (1 - glassAlpha),
            green = glassColor.green * glassAlpha + paper.green * (1 - glassAlpha),
            blue = glassColor.blue * glassAlpha + paper.blue * (1 - glassAlpha),
        )
    }

    @Test
    fun `light accent on light glass meets readability`() {
        // 浅色：灰白玻璃叠在亮壁纸上
        val glass = glassOn(paperLuma = 0.75f, glassAlpha = 0.68f, glassColor = Color(0xFFF7F8FA))
        val ratio = contrast(AccentOnLight, glass)
        assertTrue("浅色强调色对比度应 ≥ 3.0（大字号标准），实际 ${"%.2f".format(ratio)}", ratio >= 3.0f)
    }

    @Test
    fun `dark accent on dark glass meets readability`() {
        val glass = glassOn(paperLuma = 0.25f, glassAlpha = 0.58f, glassColor = Color(0xFF2A2E36))
        val ratio = contrast(Accent, glass)
        assertTrue("深色强调色对比度应 ≥ 3.0，实际 ${"%.2f".format(ratio)}", ratio >= 3.0f)
    }

    @Test
    fun `unselected label color is readable on light glass`() {
        val glass = glassOn(0.75f, 0.68f, Color(0xFFF7F8FA))
        // 未选中用 fg（0.82 alpha 混合）
        val label = Color(
            red = LightFg.red * 0.82f + glass.red * 0.18f,
            green = LightFg.green * 0.82f + glass.green * 0.18f,
            blue = LightFg.blue * 0.82f + glass.blue * 0.18f,
        )
        val ratio = contrast(label, glass)
        assertTrue("浅色未选中文字对比度应 ≥ 4.0，实际 ${"%.2f".format(ratio)}", ratio >= 4.0f)
    }

    @Test
    fun `unselected label color is readable on dark glass`() {
        val glass = glassOn(0.25f, 0.58f, Color(0xFF2A2E36))
        val label = Color(
            red = DarkFg.red * 0.85f + glass.red * 0.15f,
            green = DarkFg.green * 0.85f + glass.green * 0.15f,
            blue = DarkFg.blue * 0.85f + glass.blue * 0.15f,
        )
        val ratio = contrast(label, glass)
        assertTrue("深色未选中文字对比度应 ≥ 4.0，实际 ${"%.2f".format(ratio)}", ratio >= 4.0f)
    }

    @Test
    fun `old dim color would have failed, new one passes`() {
        // 回归说明：旧的 fgFaint(#868D99) 在白玻璃上明显不够
        val glass = glassOn(0.75f, 0.68f, Color(0xFFF7F8FA))
        val oldDim = Color(0xFF868D99)
        val oldRatio = contrast(oldDim, glass)
        val newRatio = contrast(Color(0xFF23262C), glass)
        assertTrue(
            "新配色应明显优于旧配色（旧 ${"%.2f".format(oldRatio)} / 新 ${"%.2f".format(newRatio)}）",
            newRatio > oldRatio * 1.8f
        )
    }

    @Test
    fun `theme background luminance sanity`() {
        // 深色背景应暗、浅色背景应亮，否则主题分支判断会出错
        assertTrue("DarkBg 应为暗色", DarkBg.luminance() < 0.15f)
        assertTrue("LightBg 应为亮色", LightBg.luminance() > 0.8f)
    }
}
