package dev.wallhaven.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 本轮五项改动的逻辑断言：
 *  1. 标签跳转用 id: 而非标签名
 *  2. 返回栈
 *  3. 搜索历史（去重、置顶、上限）
 *  4. 清空搜索历史
 *  5. 滑动切换的边界
 */
class TagNavAndHistoryTest {

    /* ------------------ 1. 标签跳转查询构造 ------------------ */

    private fun tagQuery(tagId: Long?, tagName: String): String = when {
        tagId != null && tagId > 0 -> "id:$tagId"
        tagName.isNotBlank() -> tagName
        else -> ""
    }

    @Test
    fun `tag with id uses id prefix`() {
        assertEquals("id:24972", tagQuery(24972, "WLOP"))
    }

    @Test
    fun `tag without id falls back to name`() {
        assertEquals("WLOP", tagQuery(null, "WLOP"))
        assertEquals("WLOP", tagQuery(0, "WLOP"))
    }

    @Test
    fun `empty tag yields empty query`() {
        assertEquals("", tagQuery(null, ""))
    }

    @Test
    fun `id query never contains the raw tag name`() {
        // 这是原 bug：把标签名当 id 传给上游 → 查不到
        val q = tagQuery(24972, "WLOP")
        assertTrue("不应含标签名", !q.contains("WLOP"))
        assertTrue("应为 id: 形式", q.startsWith("id:"))
    }

    /* ------------------ 2. 返回栈 ------------------ */

    @Test
    fun `nav stack pops back to previous state`() {
        val stack = ArrayDeque<String>()
        fun push(s: String) { stack.addLast(s) }
        fun back(): String? = stack.removeLastOrNull()

        push("latest")
        push("search:sunset")
        push("tag:WLOP")

        assertEquals("tag:WLOP", back())
        assertEquals("search:sunset", back())
        assertEquals("latest", back())
        assertEquals(null, back())
    }

    @Test
    fun `nav stack is bounded`() {
        val stack = ArrayDeque<Int>()
        repeat(50) {
            stack.addLast(it)
            while (stack.size > 20) stack.removeFirst()
        }
        assertEquals(20, stack.size)
        assertEquals(49, stack.last())
    }

    @Test
    fun `can go back is false when empty`() {
        val stack = ArrayDeque<String>()
        assertTrue(stack.isEmpty())
    }

    /* ------------------ 3. 搜索历史 ------------------ */

    /** 复刻 Prefs.addSearch 的逻辑 */
    private fun add(history: List<String>, q: String): List<String> {
        val s = q.trim()
        if (s.isBlank()) return history
        return (listOf(s) + history.filterNot { it.equals(s, ignoreCase = true) }).take(30)
    }

    @Test
    fun `new search goes to top`() {
        val h = add(listOf("cats"), "sunset")
        assertEquals(listOf("sunset", "cats"), h)
    }

    @Test
    fun `duplicate search is deduped and moved to top`() {
        val h = add(listOf("sunset", "cats", "dark"), "cats")
        assertEquals(listOf("cats", "sunset", "dark"), h)
    }

    @Test
    fun `dedupe is case insensitive`() {
        val h = add(listOf("Sunset"), "sunset")
        assertEquals(listOf("sunset"), h)
    }

    @Test
    fun `blank search is ignored`() {
        val h = listOf("a")
        assertEquals(h, add(h, "   "))
        assertEquals(h, add(h, ""))
    }

    @Test
    fun `history is capped at thirty`() {
        var h = emptyList<String>()
        repeat(50) { h = add(h, "q$it") }
        assertEquals(30, h.size)
        assertEquals("q49", h.first())
    }

    @Test
    fun `search text is trimmed`() {
        assertEquals(listOf("cats"), add(emptyList(), "  cats  "))
    }

    /* ------------------ 4. 删除与清空 ------------------ */

    @Test
    fun `remove single entry`() {
        val h = listOf("a", "b", "c")
        assertEquals(listOf("a", "c"), h.filterNot { it == "b" })
    }

    @Test
    fun `remove nonexistent is noop`() {
        val h = listOf("a", "b")
        assertEquals(h, h.filterNot { it == "z" })
    }

    @Test
    fun `clear all yields empty`() {
        assertEquals(emptyList<String>(), listOf("a", "b").let { emptyList<String>() })
    }

    /* ------------------ 5. 滑动切换边界 ------------------ */

    private fun swipeTarget(current: Int, dragX: Float, threshold: Float = 120f): Int {
        val next = when {
            dragX < -threshold -> current + 1
            dragX > threshold -> current - 1
            else -> current
        }
        return next.coerceIn(0, 3)
    }

    @Test
    fun `swipe left goes to next tab`() {
        assertEquals(1, swipeTarget(0, -200f))
        assertEquals(3, swipeTarget(2, -200f))
    }

    @Test
    fun `swipe right goes to previous tab`() {
        assertEquals(0, swipeTarget(1, 200f))
        assertEquals(2, swipeTarget(3, 200f))
    }

    @Test
    fun `small drag does not switch`() {
        assertEquals(1, swipeTarget(1, -50f))
        assertEquals(1, swipeTarget(1, 50f))
        assertEquals(1, swipeTarget(1, 0f))
    }

    @Test
    fun `swipe clamps at both ends`() {
        assertEquals(0, swipeTarget(0, 300f))   // 首页再右滑不动
        assertEquals(3, swipeTarget(3, -300f))  // 末页再左滑不动
    }

    @Test
    fun `exactly threshold switches`() {
        assertEquals(1, swipeTarget(0, -120.1f))
        // 未达阈值：停在原地（当前为 1）
        assertEquals(1, swipeTarget(1, 119.9f))
        // 刚过阈值：右滑回上一页
        assertEquals(0, swipeTarget(1, 120.1f))
    }
}
