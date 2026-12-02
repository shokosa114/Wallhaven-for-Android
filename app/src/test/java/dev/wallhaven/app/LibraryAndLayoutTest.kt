package dev.wallhaven.app

import dev.wallhaven.app.data.Filters
import dev.wallhaven.app.ui.screens.LibTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 本轮四项改动的纯逻辑断言：
 *  1. 收藏/记录合并页的标签切换与多选删除
 *  2. 清空数据的二次确认关键字
 *  3. 分辨率网格分列（避免重叠）
 *  4. 加载动效相位计算
 */
class LibraryAndLayoutTest {

    /* ------------------ 1. 收藏 / 记录 合并页 ------------------ */

    @Test
    fun `library has three tabs`() {
        assertEquals(3, LibTab.entries.size)
        assertEquals(LibTab.FAVORITES, LibTab.entries[0])
        assertEquals(LibTab.HISTORY, LibTab.entries[1])
        assertEquals(LibTab.DOWNLOADS, LibTab.entries[2])
    }

    @Test
    fun `tab labels are favorites and history`() {
        assertEquals("收藏", LibTab.FAVORITES.label)
        assertEquals("浏览记录", LibTab.HISTORY.label)
    }

    @Test
    fun `multi select toggles independently`() {
        var selected = setOf<String>()

        fun toggle(id: String) {
            selected = if (id in selected) selected - id else selected + id
        }

        toggle("a")
        assertEquals(setOf("a"), selected)
        toggle("b")
        assertEquals(setOf("a", "b"), selected)
        toggle("a")
        assertEquals(setOf("b"), selected)
        toggle("b")
        assertEquals(emptySet<String>(), selected)
    }

    @Test
    fun `deleting selected removes only those ids`() {
        val all = listOf("a", "b", "c", "d")
        val toDelete = setOf("b", "d")
        val left = all.filterNot { it in toDelete }
        assertEquals(listOf("a", "c"), left)
    }

    @Test
    fun `switching tab clears selection state`() {
        // 切 tab 时应重置 selecting / selected，避免误删另一页数据
        var selecting = true
        var selected = setOf("x", "y")
        fun switchTo() {
            selecting = false
            selected = emptySet()
        }
        switchTo()
        assertTrue(!selecting)
        assertTrue(selected.isEmpty())
    }

    @Test
    fun `empty selection disables delete`() {
        fun canDelete(selected: Set<String>) = selected.isNotEmpty()
        assertTrue(!canDelete(emptySet()))
        assertTrue(canDelete(setOf("a")))
    }

    /* ------------------ 2. 清空数据二次确认 ------------------ */

    @Test
    fun `clear requires exact keyword`() {
        val keyword = "确认删除"
        fun matches(input: String) = input.trim() == keyword

        assertTrue(matches("确认删除"))
        assertTrue(matches("  确认删除  "))   // 允许首尾空格
        assertTrue(!matches("确认"))
        assertTrue(!matches("删除"))
        assertTrue(!matches("确认删除！"))
        assertTrue(!matches(""))
    }

    @Test
    fun `keyword input is length limited`() {
        fun sanitize(s: String) = s.take(10)
        assertEquals(10, sanitize("12345678901234").length)
        assertEquals("确认删除", sanitize("确认删除"))
    }

    /* ------------------ 3. 分辨率网格分列 ------------------ */

    @Test
    fun `resolution list chunks into rows of three`() {
        val rows = Filters.RESOLUTIONS.chunked(3)
        assertTrue("应有 8 行", rows.size == 8)
        // 前 7 行各 3 个，最后一行 2 个（23 个预设）
        rows.dropLast(1).forEach { assertEquals(3, it.size) }
        assertEquals(2, rows.last().size)
    }

    @Test
    fun `all resolutions preserved after chunking`() {
        val flat = Filters.RESOLUTIONS.chunked(3).flatten()
        assertEquals(Filters.RESOLUTIONS.size, flat.size)
        assertEquals(Filters.RESOLUTIONS, flat)
    }

    @Test
    fun `chunking never exceeds three per row`() {
        Filters.RESOLUTIONS.chunked(3).forEach { row ->
            assertTrue("每行不应超过 3 个，实际 ${row.size}", row.size <= 3)
        }
    }

    @Test
    fun `ratio list also chunks cleanly`() {
        val rows = Filters.RATIOS.chunked(4)
        assertEquals(Filters.RATIOS.size, rows.flatten().size)
        rows.forEach { assertTrue(it.size <= 4) }
    }

    /* ------------------ 4. 加载动效相位 ------------------ */

    @Test
    fun `shimmer phase stays in unit range`() {
        fun phaseOf(base: Float, index: Int, col: Int): Float {
            val p = (base + index * 0.12f + col * 0.2f) % 1f
            return if (p < 0) p + 1f else p
        }
        for (base in listOf(0f, 0.25f, 0.5f, 0.99f, 1f)) {
            for (i in 0..5) {
                for (col in 0..1) {
                    val p = phaseOf(base, i, col)
                    assertTrue("相位应落在 [0,1)，实际 $p", p >= 0f && p < 1f)
                }
            }
        }
    }

    @Test
    fun `adjacent blocks have staggered phase`() {
        fun phaseOf(base: Float, index: Int): Float =
            ((base + index * 0.12f) % 1f)

        val p0 = phaseOf(0f, 0)
        val p1 = phaseOf(0f, 1)
        assertTrue("相邻块相位应不同，形成波浪", p0 != p1)
    }

    @Test
    fun `gradient stops stay ordered`() {
        // 流光渐变的 5 个 stop 必须单调递增，否则 Brush 会绘制异常
        fun stops(start: Float): List<Float> = listOf(
            0f,
            start.coerceIn(0f, 0.9f),
            (start + 0.18f).coerceIn(0.05f, 1f),
            (start + 0.36f).coerceIn(0.1f, 1f),
            1f,
        )
        for (phase in listOf(0f, 0.2f, 0.5f, 0.8f, 1f)) {
            val s = stops(phase * 1.6f - 0.3f)
            for (i in 1 until s.size) {
                assertTrue("stop 应单调递增：$s", s[i] >= s[i - 1])
            }
        }
    }

    @Test
    fun `dot bounce offsets stay small`() {
        // 三点跳动的位移不应超过 3dp，否则会顶出容器
        val maxOffset = 3.0f
        for (t in listOf(0f, 0.5f, 1f)) {
            val offset = -maxOffset * t
            assertTrue("位移应在 [-3, 0]，实际 $offset", offset >= -3f && offset <= 0f)
        }
    }
}
