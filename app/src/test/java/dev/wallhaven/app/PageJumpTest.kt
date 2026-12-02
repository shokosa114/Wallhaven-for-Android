package dev.wallhaven.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 分页跳转的边界逻辑。
 * 用户可在底部输入页码跳转，输入需要被夹到合法范围。
 */
class PageJumpTest {

    private fun clamp(input: Int?, lastPage: Int): Int? {
        if (input == null) return null
        return input.coerceIn(1, lastPage)
    }

    @Test
    fun `jump clamps to valid range`() {
        assertEquals(1, clamp(0, 100))
        assertEquals(1, clamp(-5, 100))
        assertEquals(100, clamp(101, 100))
        assertEquals(100, clamp(99999, 100))
        assertEquals(50, clamp(50, 100))
    }

    @Test
    fun `invalid text yields null and no navigation`() {
        assertEquals(null, clamp(null, 100))
    }

    @Test
    fun `single page list allows only page 1`() {
        assertEquals(1, clamp(1, 1))
        assertEquals(1, clamp(7, 1))
        assertEquals(1, clamp(0, 1))
    }

    @Test
    fun `digit filter keeps only numbers`() {
        fun sanitize(s: String) = s.filter { it.isDigit() }.take(6)
        assertEquals("123", sanitize("1a2b3"))
        assertEquals("", sanitize("abc"))
        assertEquals("123456", sanitize("1234567890"))
        assertEquals("42", sanitize(" 4 2 "))
    }

    @Test
    fun `large last page stays in int range`() {
        // 上游 last_page 实测可达 21043
        val lastPage = 21043
        assertEquals(21043, clamp(21043, lastPage))
        assertEquals(21043, clamp(Int.MAX_VALUE, lastPage))
        assertTrue(lastPage > 0)
    }

    @Test
    fun `prev and next respect boundaries`() {
        fun prev(page: Int) = (page - 1).coerceAtLeast(1)
        fun next(page: Int, last: Int) = (page + 1).coerceAtMost(last)

        assertEquals(1, prev(1))
        assertEquals(4, prev(5))
        assertEquals(10, next(10, 10))
        assertEquals(2, next(1, 10))
    }
}
