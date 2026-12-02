package dev.wallhaven.app

import dev.wallhaven.app.data.Category
import dev.wallhaven.app.data.Filters
import dev.wallhaven.app.data.Mirror
import dev.wallhaven.app.data.Purity
import dev.wallhaven.app.data.SortKey
import dev.wallhaven.app.data.TopRange
import dev.wallhaven.app.data.normalizeCdnUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 纯 JVM 单元测试：不依赖 Android 框架。
 * 覆盖 Web 版里验证过的关键行为。
 */
class CoreLogicTest {

    /* ------------------------- 镜像域名改写 ------------------------- */

    @Test
    fun `cdn host rewritten to mirror`() {
        Mirror.useMirror = true
        val url = "https://th.wallhaven.cc/small/3q/3qgep6.jpg".toHttpUrl()
        assertEquals("th.wallhaven.clbug.com", Mirror.rewrite(url).host)
    }

    @Test
    fun `full cdn host rewritten`() {
        Mirror.useMirror = true
        val url = "https://w.wallhaven.cc/full/3q/wallhaven-3qgep6.jpg".toHttpUrl()
        assertEquals("w.wallhaven.clbug.com", Mirror.rewrite(url).host)
    }

    @Test
    fun `origin host rewritten`() {
        Mirror.useMirror = true
        val url = "https://wallhaven.cc/w/3qgep6".toHttpUrl()
        assertEquals("wallhaven.clbug.com", Mirror.rewrite(url).host)
    }

    @Test
    fun `already-mirrored host untouched`() {
        Mirror.useMirror = true
        val url = "https://th.wallhaven.clbug.com/small/3q/3qgep6.jpg".toHttpUrl()
        assertEquals("th.wallhaven.clbug.com", Mirror.rewrite(url).host)
    }

    @Test
    fun `mirror disabled leaves host alone`() {
        Mirror.useMirror = false
        val url = "https://th.wallhaven.cc/small/x.jpg".toHttpUrl()
        assertEquals("th.wallhaven.cc", Mirror.rewrite(url).host)
        Mirror.useMirror = true
    }

    @Test
    fun `json body url normalized`() {
        Mirror.useMirror = true
        val json = """{"path":"https:\/\/w.wallhaven.cc\/full\/3q\/x.jpg"}"""
        val out = json.normalizeCdnUrl()
        assertTrue(out.contains("w.wallhaven.clbug.com"))
        assertTrue(!out.contains("w.wallhaven.cc"))
    }

    /* --------------------------- 筛选参数 --------------------------- */

    @Test
    fun `categories bitmask order is general anime people`() {
        val f = Filters(categories = setOf(Category.GENERAL, Category.ANIME))
        assertEquals("110", f.categoriesParam)
        assertEquals("001", f.copy(categories = setOf(Category.PEOPLE)).categoriesParam)
        assertEquals("111", f.copy(categories = Category.entries.toSet()).categoriesParam)
    }

    @Test
    fun `purity bitmask order is sfw sketchy nsfw`() {
        val f = Filters(purity = setOf(Purity.SFW))
        assertEquals("100", f.purityParam)
        assertEquals("110", f.copy(purity = setOf(Purity.SFW, Purity.SKETCHY)).purityParam)
        assertEquals("111", f.copy(purity = Purity.entries.toSet()).purityParam)
    }

    @Test
    fun `query params include page and sorting`() {
        val f = Filters(sorting = SortKey.TOPLIST, topRange = TopRange.W1)
        val p = f.toQueryParams(3)
        assertEquals("toplist", p["sorting"])
        assertEquals("1w", p["topRange"])
        assertEquals("3", p["page"])
        assertEquals("desc", p["order"])
    }

    @Test
    fun `topRange only present for toplist sorting`() {
        val f = Filters(sorting = SortKey.DATE_ADDED)
        assertTrue(!f.toQueryParams(1).containsKey("topRange"))
    }

    @Test
    fun `resolution modes are mutually exclusive`() {
        val atLeast = Filters(atLeast = "1920x1080")
        assertEquals("1920x1080", atLeast.toQueryParams(1)["atleast"])
        assertTrue(!atLeast.toQueryParams(1).containsKey("resolutions"))

        val exactly = Filters(exactly = "1920x1080")
        assertEquals("1920x1080", exactly.toQueryParams(1)["resolutions"])
        assertTrue(!exactly.toQueryParams(1).containsKey("atleast"))
    }

    @Test
    fun `ratios and colors joined by comma`() {
        val f = Filters(
            ratios = setOf("16x9", "21x9"),
            colors = setOf("cc0000"),
        )
        val p = f.toQueryParams(1)
        assertEquals("16x9,21x9", p["ratios"])
        assertEquals("cc0000", p["colors"])
    }

    @Test
    fun `empty query omitted but seed kept for random`() {
        val f = Filters(query = "", sorting = SortKey.RANDOM, seed = "abc123")
        val p = f.toQueryParams(2)
        assertTrue(!p.containsKey("q"))
        assertEquals("abc123", p["seed"])
    }

    @Test
    fun `ascending order reflected`() {
        val f = Filters(descending = false)
        assertEquals("asc", f.toQueryParams(1)["order"])
    }

    @Test
    fun `resolution label renders mode prefix`() {
        assertEquals("≥ 1920x1080", Filters(atLeast = "1920x1080").resolutionLabel)
        assertEquals("= 1920x1080", Filters(exactly = "1920x1080").resolutionLabel)
        assertEquals("任意", Filters().resolutionLabel)
    }

    /* --------------------------- 常量表 --------------------------- */

    @Test
    fun `preset tables match upstream options`() {
        assertEquals(23, Filters.RESOLUTIONS.size)
        assertEquals(14, Filters.RATIOS.size)
        assertEquals(29, Filters.COLORS.size)
        assertEquals(7, SortKey.entries.size)
        assertEquals(7, TopRange.entries.size)
        assertEquals(3, Category.entries.size)
        assertEquals(3, Purity.entries.size)
    }

    @Test
    fun `color hex values are valid`() {
        Filters.COLORS.forEach { hex ->
            assertEquals("bad color: $hex", 6, hex.length)
            assertTrue("bad color: $hex", hex.all { it.isDigit() || it in 'a'..'f' })
        }
    }

    /* ------------------------ 壁纸模型派生属性 ------------------------ */

    @Test
    fun `wallpaper picks best thumbnail`() {
        val w = dev.wallhaven.app.data.Wallpaper(
            id = "abc123",
            thumbs = dev.wallhaven.app.data.Thumbs(
                small = "https://x/s.jpg",
                large = "https://x/l.jpg",
                original = "https://x/o.jpg",
            ),
        )
        // 列表用 /orig/；详情页要求全尺寸，此用例无 path 时回落到 large
        assertEquals("https://x/o.jpg", w.bestThumb)
        assertEquals("https://x/l.jpg", w.previewUrl)
    }

    @Test
    fun `wallpaper falls back to path when thumbs empty`() {
        val w = dev.wallhaven.app.data.Wallpaper(
            id = "abc124",
            path = "https://x/full.jpg",
        )
        assertEquals("https://x/full.jpg", w.bestThumb)
    }

    @Test
    fun `wallpaper size label formats mib`() {
        val w = dev.wallhaven.app.data.Wallpaper(
            id = "a", fileSize = 1_804_086,
        )
        assertEquals("1.7 MiB", w.sizeLabel)
    }

    @Test
    fun `wallpaper ext label from mime`() {
        val w = dev.wallhaven.app.data.Wallpaper(
            id = "a", fileType = "image/jpeg",
        )
        assertEquals("JPEG", w.extLabel)
    }

    @Test
    fun `aspect ratio computed`() {
        val w = dev.wallhaven.app.data.Wallpaper(
            id = "a", width = 1920, height = 1080,
        )
        assertEquals(1.777f, w.aspectRatio, 0.01f)
    }

    /* ----------------------- JSON 反序列化 ----------------------- */

    @Test
    fun `search response parses upstream shape`() {
        val json = """
        {"data":[{"id":"3qgep6","url":"https://wallhaven.cc/w/3qgep6",
        "short_url":"https://whvn.cc/3qgep6","views":5,"favorites":0,
        "purity":"sfw","category":"anime","dimension_x":3430,"dimension_y":2158,
        "resolution":"3430x2158","ratio":"1.59","file_size":1804086,
        "file_type":"image/jpeg","created_at":"2026-11-30 07:57:21",
        "colors":["#e7d8b1"],"path":"https://w.wallhaven.cc/full/3q/x.jpg",
        "thumbs":{"large":"l.jpg","original":"o.jpg","small":"s.jpg"}}],
        "meta":{"current_page":1,"last_page":21043,"per_page":24,"total":505024}}
        """.trimIndent()

        val parser = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val r = parser.decodeFromString<dev.wallhaven.app.data.SearchResponse>(json)
        assertEquals(1, r.data.size)
        assertEquals("3qgep6", r.data[0].id)
        assertEquals(3430, r.data[0].width)
        assertEquals(21043, r.meta.lastPage)
        assertEquals(505024L, r.meta.total)
    }

    @Test
    fun `unknown fields tolerated`() {
        val json = """{"data":{"id":"x1","purity":"sfw","weird_field":42}}"""
        val parser = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val r = parser.decodeFromString<dev.wallhaven.app.data.DetailResponse>(json)
        assertEquals("x1", r.data.id)
    }

    /* ------------------------- 标签 HTML 解析 ------------------------- */

    @Test
    fun `tag page html parses tags`() {
        val html = """
        <div id="taglist">
          <div class="taglist-tagmain">
            <span class="taglist-name"><a class="sfw" href="https://w/tag/716" title="summer">summer</a></span>
            <span class="taglist-category"><a href="https://w/tags/5">Nature</a></span>
          </div>
          <div class="taglist-stats">
            <div class="taglist-wallcount">63,849</div>
          </div>
          <div class="taglist-tagmain">
            <span class="taglist-name"><a class="nsfw" href="https://w/tag/99" title="x">x</a></span>
          </div>
          <div class="taglist-stats"><div class="taglist-wallcount">17,862</div></div>
        </div>
        """.trimIndent()

        val doc = org.jsoup.Jsoup.parse(html)
        val mains = doc.select("div.taglist-tagmain")
        assertEquals(2, mains.size)

        val first = mains[0]
        val nameLink = first.selectFirst("span.taglist-name a")!!
        assertEquals("summer", nameLink.text())
        assertEquals(716L, Regex("/tag/(\\d+)").find(nameLink.attr("href"))!!.groupValues[1].toLong())
        assertEquals("Nature", first.selectFirst("span.taglist-category a")!!.text())
        assertEquals("sfw", if (nameLink.hasClass("nsfw")) "nsfw" else "sfw")
    }

    @Test
    fun `thumb figure html parses wallpaper`() {
        val html = """
        <figure class="thumb thumb-7jmozv thumb-sfw thumb-general" data-wallpaper-id="7jmozv">
          <img class="lazyload" data-src="https://th.wallhaven.cc/small/7j/7jmozv.jpg">
          <div class="thumb-info">
            <span class="wall-res">1536 x 856</span>
            <span class="wall-favs">12</span>
          </div>
        </figure>
        """.trimIndent()

        val fig = org.jsoup.Jsoup.parse(html).selectFirst("figure.thumb")!!
        assertEquals("7jmozv", fig.attr("data-wallpaper-id"))
        assertEquals("1536x856", fig.selectFirst("span.wall-res")!!.text().replace(" ", ""))
        assertEquals("12", fig.selectFirst("span.wall-favs")!!.text())
        assertTrue(fig.hasClass("thumb-general"))
        assertTrue(fig.hasClass("thumb-sfw"))
    }
}
