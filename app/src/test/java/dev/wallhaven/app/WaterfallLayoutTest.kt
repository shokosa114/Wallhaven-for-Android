package dev.wallhaven.app

import dev.wallhaven.app.data.Wallpaper
import dev.wallhaven.app.ui.components.WaterfallLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 瀑布流列分配与分页/布局相关逻辑的单元测试。
 */
class WaterfallLayoutTest {

    private fun wall(id: String, w: Int, h: Int) = Wallpaper(
        id = id, width = w, height = h,
        resolution = "${w}x$h",
    )

    @Test
    fun `every item appears exactly once across columns`() {
        val items = (1..20).map { wall("w$it", 1920, 1080 + it * 40) }
        val cols = WaterfallLayout.distribute(items, 2)

        val flat = cols.flatten()
        assertEquals("总数应一致", items.size, flat.size)
        assertEquals("不应有重复", items.size, flat.map { it.first.id }.toSet().size)

        // 原索引必须保真，否则点开详情会定位错图
        flat.forEach { (w, idx) ->
            assertEquals(w.id, items[idx].id)
        }
    }

    @Test
    fun `column heights stay balanced`() {
        val items = (1..40).map { i ->
            // 宽高比在 0.5 ~ 2.0 之间波动（确定性取值，避免 flaky）
            wall("w$i", 1000, 500 + (i * 137) % 1500)
        }
        val h = WaterfallLayout.columnHeights(items, 2)
        val max = h.max()
        val min = h.min()
        assertTrue(
            "两列高度差应小于 40%，实际 max=$max min=$min",
            (max - min) / max < 0.4f
        )
    }

    @Test
    fun `portrait images weigh more than landscape`() {
        val portrait = wall("p", 1080, 1920)   // 0.5625
        val landscape = wall("l", 1920, 1080)  // 1.78
        assertTrue(
            "竖图应占更高权重",
            WaterfallLayout.weightOf(portrait) > WaterfallLayout.weightOf(landscape)
        )
    }

    @Test
    fun `extreme aspect ratios are clamped`() {
        // 超长竖图
        val tall = wall("t", 100, 5000)
        val w = WaterfallLayout.weightOf(tall)
        assertTrue("权重不应爆炸，实际 $w", w.isFinite() && w < 3f)

        // 超宽横图
        val wide = wall("w", 5000, 100)
        val w2 = WaterfallLayout.weightOf(wide)
        assertTrue("权重不应归零，实际 $w2", w2 > 0.3f)
    }

    @Test
    fun `zero dimension does not crash`() {
        val broken = Wallpaper(id = "b", width = 0, height = 0)
        val cols = WaterfallLayout.distribute(listOf(broken), 2)
        assertEquals(1, cols.flatten().size)
    }

    @Test
    fun `single column mode returns one bucket`() {
        val items = (1..5).map { wall("w$it", 1000, 1000) }
        val cols = WaterfallLayout.distribute(items, 1)
        assertEquals(1, cols.size)
        assertEquals(5, cols[0].size)
    }

    @Test
    fun `empty list yields empty buckets`() {
        val cols = WaterfallLayout.distribute(emptyList(), 2)
        assertEquals(2, cols.size)
        assertTrue(cols.all { it.isEmpty() })
    }

    @Test
    fun `three columns also distribute all items`() {
        val items = (1..30).map { wall("w$it", 1000, 800 + it * 30) }
        val cols = WaterfallLayout.distribute(items, 3)
        assertEquals(3, cols.size)
        assertEquals(30, cols.flatten().size)
        assertTrue("应每列都有内容", cols.all { it.isNotEmpty() })
    }
}
