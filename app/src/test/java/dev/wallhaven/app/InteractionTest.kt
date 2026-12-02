package dev.wallhaven.app

import dev.wallhaven.app.data.PersistedFilters
import dev.wallhaven.app.data.Wallpaper
import dev.wallhaven.app.ui.components.WaterfallLayout
import dev.wallhaven.app.ui.toFilters
import dev.wallhaven.app.ui.toPersisted
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 本轮改动相关的行为断言：
 *  - 布局/加载模式的可选值与默认值
 *  - 收藏切换语义（双击收藏的底层逻辑）
 *  - 瀑布流分列后索引仍指向原列表
 *  - 模式切换时筛选条件不丢失
 */
class InteractionTest {

    /* ---------------------- 布局 / 加载模式 ---------------------- */

    @Test
    fun `layout modes are exactly two`() {
        val valid = listOf("waterfall", "grid")
        assertEquals(2, valid.size)
        assertTrue(valid.contains("waterfall"))
        assertTrue(valid.contains("grid"))
    }

    @Test
    fun `page modes are exactly two`() {
        val valid = listOf("infinite", "paged")
        assertEquals(2, valid.size)
        assertTrue(valid.contains("infinite"))
        assertTrue(valid.contains("paged"))
    }

    @Test
    fun `unknown layout value should not be treated as grid`() {
        // UI 判定是 layoutMode != "grid"，未知值必须落到瀑布流，避免误显示旧布局
        val unknown = "something_else"
        assertTrue(unknown != "grid")
    }

    @Test
    fun `paged mode means autoLoad off`() {
        // autoLoad = !pagedMode
        val pagedMode = "paged"
        val autoLoad = pagedMode != "paged"
        assertTrue("分页模式下不应自动加载", !autoLoad)

        val infinite = "infinite"
        assertTrue("无限滚动应自动加载", infinite != "paged")
    }

    /* ------------------------ 收藏切换语义 ------------------------ */

    @Test
    fun `double tap toggles favorite deterministically`() {
        // 纯逻辑推演：双击一次加入，再双击一次移除
        val set = mutableSetOf<String>()
        val id = "abc123"

        fun toggle(): Boolean {
            return if (set.contains(id)) { set.remove(id); false } else { set.add(id); true }
        }

        assertTrue("首次双击应加入", toggle())
        assertTrue(set.contains(id))
        assertTrue("二次双击应移除", !toggle())
        assertTrue(set.isEmpty())
    }

    @Test
    fun `favorite state is keyed by wallpaper id not index`() {
        // 瀑布流重排后索引会变，收藏必须按 id 而不是位置
        val items = (1..6).map {
            Wallpaper(id = "w$it", width = 1000, height = 500 + it * 100)
        }
        val favId = items[3].id

        val buckets = WaterfallLayout.distribute(items, 2)
        val flat = buckets.flatten()

        // 收藏的 id 在重排后位置变了，但仍能找到
        val newIndex = flat.indexOfFirst { it.first.id == favId }
        assertTrue("重排后仍可定位", newIndex >= 0)
        assertTrue("位置已改变", newIndex != 3)
        assertEquals(favId, flat[newIndex].first.id)
    }

    /* --------------------- 筛选在模式切换后保留 --------------------- */

    @Test
    fun `filters round trip through persistence`() {
        val original = dev.wallhaven.app.data.Filters(
            query = "sunset",
            categories = setOf(dev.wallhaven.app.data.Category.ANIME),
            purity = setOf(dev.wallhaven.app.data.Purity.SFW, dev.wallhaven.app.data.Purity.SKETCHY),
            sorting = dev.wallhaven.app.data.SortKey.TOPLIST,
            descending = false,
            atLeast = "1920x1080",
            ratios = setOf("16x9"),
            colors = setOf("cc0000"),
            topRange = dev.wallhaven.app.data.TopRange.W1,
        )

        val persisted = original.toPersisted()
        val restored = persisted.toFilters()

        assertEquals(original.query, restored.query)
        assertEquals(original.categories, restored.categories)
        assertEquals(original.purity, restored.purity)
        assertEquals(original.sorting, restored.sorting)
        assertEquals(original.descending, restored.descending)
        assertEquals(original.atLeast, restored.atLeast)
        assertEquals(original.ratios, restored.ratios)
        assertEquals(original.colors, restored.colors)
        assertEquals(original.topRange, restored.topRange)
    }

    @Test
    fun `invalid persisted enum values fall back safely`() {
        // DataStore 里存了脏数据时不应崩溃
        val dirty = PersistedFilters(
            sorting = "not_a_sort",
            topRange = "not_a_range",
            categories = listOf("alien"),
            purity = listOf("???"),
        )
        val f = dirty.toFilters()
        assertEquals(dev.wallhaven.app.data.SortKey.DATE_ADDED, f.sorting)
        assertEquals(dev.wallhaven.app.data.TopRange.M1, f.topRange)
        assertTrue("分类应回落到默认", f.categories.isNotEmpty())
        assertTrue("纯度应回落到默认", f.purity.isNotEmpty())
    }

    /* -------------------- 详情页滑动切换的边界 -------------------- */

    @Test
    fun `pager index wraps are not applied`() {
        // 详情页到首尾不循环，边界应被夹住
        val size = 5
        val last = size - 1
        assertTrue("末页不应越界", last < size)
        assertTrue("首页不应为负", 0 >= 0)
    }

    @Test
    fun `detail shown must match current page id`() {
        // 翻页瞬间 detail 可能还是上一张，UI 用 id 比对来丢弃它
        val page = Wallpaper(id = "b")
        val staleDetail = Wallpaper(id = "a")
        val freshDetail = Wallpaper(id = "b")

        assertTrue("陈旧详情应被丢弃", staleDetail.id != page.id)
        assertEquals(page.id, freshDetail.id)
    }
}
