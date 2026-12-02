package dev.wallhaven.app

import dev.wallhaven.app.data.LibSort
import dev.wallhaven.app.data.LibViewConfig
import dev.wallhaven.app.data.applyLibSort
import dev.wallhaven.app.data.reorderManual
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 收藏/记录排序与位置锁定。
 *
 * 核心规则：锁定项在任何排序下都保持原位，其余项按规则重排后填入空槽。
 */
class LibSortTest {

    private data class Item(
        val id: String,
        val name: String,
        val time: Long,
        val size: Long,
    )

    private fun sort(items: List<Item>, cfg: LibViewConfig): List<String> =
        applyLibSort(
            items = items,
            cfg = cfg,
            id = { it.id },
            name = { it.name },
            time = { it.time },
            size = { it.size },
        ).map { it.id }

    private val sample = listOf(
        Item("a", "zebra", 300, 50),
        Item("b", "apple", 100, 900),
        Item("c", "mango", 200, 10),
        Item("d", "banana", 400, 400),
    )

    /* ---------------- 基本排序 ---------------- */

    @Test
    fun `sort by name ascending`() {
        val r = sort(sample, LibViewConfig(sort = LibSort.NAME, ascending = true))
        assertEquals(listOf("b", "d", "c", "a"), r)
    }

    @Test
    fun `sort by name descending`() {
        val r = sort(sample, LibViewConfig(sort = LibSort.NAME, ascending = false))
        assertEquals(listOf("a", "c", "d", "b"), r)
    }

    @Test
    fun `sort by time`() {
        val r = sort(sample, LibViewConfig(sort = LibSort.TIME, ascending = true))
        assertEquals(listOf("b", "c", "a", "d"), r)
    }

    @Test
    fun `sort by size`() {
        val r = sort(sample, LibViewConfig(sort = LibSort.SIZE, ascending = true))
        assertEquals(listOf("c", "a", "d", "b"), r)
    }

    /* ---------------- 位置锁定 ---------------- */

    @Test
    fun `locked item keeps its slot when sorting by name`() {
        // c 锁在索引 2，其余按名称排（apple, banana, zebra）
        val cfg = LibViewConfig(sort = LibSort.NAME, ascending = true, locked = setOf("c"))
        val r = sort(sample, cfg)
        assertEquals("c", r[2])
        assertEquals(listOf("b", "d", "c", "a"), r)
    }

    @Test
    fun `locked item keeps slot across different sorts`() {
        val locked = setOf("a")   // a 在索引 0
        listOf(LibSort.NAME, LibSort.TIME, LibSort.SIZE).forEach { s ->
            val r = sort(sample, LibViewConfig(sort = s, ascending = true, locked = locked))
            assertEquals("锁定的 a 应始终在索引 0（排序=$s）", "a", r[0])
        }
    }

    @Test
    fun `multiple locked items keep all slots`() {
        val cfg = LibViewConfig(
            sort = LibSort.SIZE,
            ascending = true,
            locked = setOf("a", "d"),   // 索引 0 和 3
        )
        val r = sort(sample, cfg)
        assertEquals("a", r[0])
        assertEquals("d", r[3])
        // 剩下 b、c 按大小升序填入 1、2 槽
        assertEquals(listOf("a", "c", "b", "d"), r)
    }

    @Test
    fun `no locked behaves like plain sort`() {
        val cfg = LibViewConfig(sort = LibSort.NAME, ascending = true, locked = emptySet())
        assertEquals(sort(sample, LibViewConfig(sort = LibSort.NAME, ascending = true)), sort(sample, cfg))
    }

    /* ---------------- 手动顺序 ---------------- */

    @Test
    fun `manual order overrides base order`() {
        val cfg = LibViewConfig(
            sort = LibSort.NAME,
            ascending = true,
            manualOrder = listOf("d", "c", "b", "a"),
        )
        val r = sort(sample, cfg)
        // 手动顺序作为基础，再按名称排（锁定为空 → 直接排）
        assertEquals(listOf("b", "d", "c", "a"), r)
    }

    /* ---------------- 拖动重排 ---------------- */

    @Test
    fun `reorder moves item forward`() {
        val order = listOf("a", "b", "c", "d")
        val r = reorderManual(order, emptySet(), fromId = "d", toId = "a")
        assertEquals(listOf("d", "a", "b", "c"), r)
    }

    @Test
    fun `reorder moves item backward`() {
        val order = listOf("a", "b", "c", "d")
        val r = reorderManual(order, emptySet(), fromId = "a", toId = "c")
        assertEquals(listOf("b", "c", "a", "d"), r)
    }

    @Test
    fun `reorder skips locked items`() {
        val order = listOf("a", "b", "c", "d")
        // 锁定 c，尝试把它移动 → 应无变化
        assertEquals(order, reorderManual(order, setOf("c"), "c", "a"))
        // 锁定 b，尝试把 a 移到 b 位置 → 也应被拒绝
        assertEquals(order, reorderManual(order, setOf("b"), "a", "b"))
    }

    @Test
    fun `reorder same id is noop`() {
        val order = listOf("a", "b")
        assertEquals(order, reorderManual(order, emptySet(), "a", "a"))
    }

    @Test
    fun `reorder unknown id is noop`() {
        val order = listOf("a", "b")
        assertEquals(order, reorderManual(order, emptySet(), "zzz", "a"))
    }

    /* ---------------- 边界 ---------------- */

    @Test
    fun `empty list returns empty`() {
        assertTrue(sort(emptyList(), LibViewConfig()).isEmpty())
    }

    @Test
    fun `single item unchanged`() {
        val one = listOf(Item("x", "x", 1, 1))
        assertEquals(listOf("x"), sort(one, LibViewConfig(sort = LibSort.SIZE)))
    }

    @Test
    fun `sort never loses or duplicates items`() {
        listOf(LibSort.NAME, LibSort.TIME, LibSort.SIZE).forEach { s ->
            val r = sort(sample, LibViewConfig(sort = s, locked = setOf("b")))
            assertEquals("排序 $s 后数量应一致", sample.size, r.size)
            assertEquals("排序 $s 后不应有重复", sample.size, r.toSet().size)
        }
    }
}
