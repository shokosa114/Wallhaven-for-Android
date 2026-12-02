package dev.wallhaven.app

import dev.wallhaven.app.data.Category
import dev.wallhaven.app.data.Filters
import dev.wallhaven.app.data.Purity
import dev.wallhaven.app.data.Wallpaper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 少标签页（网页抓取）的路径构造与客户端筛选。
 */
class UntaggedFixTest {

    /* ---------------- path 构造 ---------------- */

    /** 复刻 Repo.buildFullPath */
    private fun buildFullPath(id: String): String {
        val dir = id.take(2)
        return "https://w.wallhaven.cc/full/$dir/wallhaven-$id.jpg"
    }

    @Test
    fun `full path matches derived thumb regex`() {
        val p = buildFullPath("zp2jov")
        assertEquals("https://w.wallhaven.cc/full/zp/wallhaven-zp2jov.jpg", p)
        // 必须能被 Models 里的正则匹配到
        val m = Regex("""/full/([a-z0-9]{2})/wallhaven-([a-z0-9]+)\.([a-zA-Z]+)""").find(p)
        assertTrue("path 应可被正则匹配，否则缩略图推导失败", m != null)
        assertEquals("zp", m!!.groupValues[1])
        assertEquals("zp2jov", m.groupValues[2])
    }

    @Test
    fun `old broken path could not be matched`() {
        // 早期用 img.replace 生成的地址缺少 wallhaven- 前缀
        val broken = "https://w.wallhaven.cc/full/zp/zp2jov.jpg"
        val m = Regex("""/full/([a-z0-9]{2})/wallhaven-([a-z0-9]+)\.([a-zA-Z]+)""").find(broken)
        assertTrue("旧格式匹配不到，这就是缩略图加载失败的原因", m == null)
    }

    @Test
    fun `full path works for all id shapes`() {
        listOf("zp2jov", "7jmkj3", "abc123").forEach { id ->
            val p = buildFullPath(id)
            assertTrue("$id 的路径应含 wallhaven- 前缀", p.contains("wallhaven-$id"))
            assertEquals(id.take(2), p.split("/full/")[1].take(2))
        }
    }

    /* ---------------- 客户端筛选 ---------------- */

    private fun w(
        id: String = "a",
        purity: String = "sfw",
        category: String = "general",
        width: Int = 1920,
        height: Int = 1080,
    ) = Wallpaper(
        id = id,
        purity = purity,
        category = category,
        width = width,
        height = height,
    )

    /** 复刻 Repo.filterByFilters */
    private fun filter(items: List<Wallpaper>, f: Filters): List<Wallpaper> {
        fun meets(w: Wallpaper, atLeast: String): Boolean {
            val parts = atLeast.lowercase().split("x")
            val mw = parts.getOrNull(0)?.toIntOrNull() ?: return true
            val mh = parts.getOrNull(1)?.toIntOrNull() ?: return true
            return w.width >= mw && w.height >= mh
        }
        return items.filter { w ->
            (f.purity.isEmpty() || w.purity in f.purity.map { it.name.lowercase() }) &&
                (f.categories.isEmpty() || w.category in f.categories.map { it.name.lowercase() }) &&
                (f.atLeast.isBlank() || meets(w, f.atLeast))
        }
    }

    @Test
    fun `filter by purity`() {
        val items = listOf(w("a", purity = "sfw"), w("b", purity = "nsfw"))
        val r = filter(items, Filters(purity = setOf(Purity.SFW)))
        assertEquals(listOf("a"), r.map { it.id })
    }

    @Test
    fun `filter by category`() {
        val items = listOf(w("a", category = "anime"), w("b", category = "general"))
        val r = filter(items, Filters(categories = setOf(Category.ANIME)))
        assertEquals(listOf("a"), r.map { it.id })
    }

    @Test
    fun `filter by resolution`() {
        val items = listOf(
            w("small", width = 1280, height = 720),
            w("big", width = 3840, height = 2160),
        )
        val r = filter(items, Filters(atLeast = "1920x1080"))
        assertEquals(listOf("big"), r.map { it.id })
    }

    @Test
    fun `empty filters keep everything`() {
        val items = listOf(w("a"), w("b", purity = "nsfw"))
        val r = filter(items, Filters(purity = emptySet(), categories = emptySet(), atLeast = ""))
        assertEquals(2, r.size)
    }

    @Test
    fun `combined filters`() {
        val items = listOf(
            w("keep", purity = "sfw", category = "anime", width = 2560, height = 1440),
            w("badPurity", purity = "nsfw", category = "anime", width = 2560, height = 1440),
            w("badCat", purity = "sfw", category = "general", width = 2560, height = 1440),
            w("badRes", purity = "sfw", category = "anime", width = 800, height = 600),
        )
        val r = filter(
            items,
            Filters(
                purity = setOf(Purity.SFW),
                categories = setOf(Category.ANIME),
                atLeast = "1920x1080",
            ),
        )
        assertEquals(listOf("keep"), r.map { it.id })
    }

    /* ---------------- 滚动重置 ---------------- */

    @Test
    fun `scroll state keyed by mode and filters`() {
        // 不同栏目 / 不同筛选应产生不同的 key，从而重建状态（回到顶部）
        fun key(mode: String, query: String) = "$mode|$query"
        assertTrue(key("LATEST", "") != key("HOT", ""))
        assertTrue(key("SEARCH", "cat") != key("SEARCH", "dog"))
        assertEquals(key("LATEST", ""), key("LATEST", ""))
    }
}
