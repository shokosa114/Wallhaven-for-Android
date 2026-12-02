package dev.wallhaven.app

import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 用**真实抓取的上游 HTML** 验证解析逻辑。
 * fixture: src/test/resources/tags_popular.html
 */
class HtmlParseTest {

    private fun fixture(name: String): String =
        javaClass.classLoader!!.getResourceAsStream(name)
            ?.bufferedReader(Charsets.UTF_8)?.readText()
            ?: error("fixture not found: $name")

    @Test
    fun `parses real tags page`() {
        val html = fixture("tags_popular.html")
        val doc = Jsoup.parse(html)

        val mains = doc.select("div.taglist-tagmain")
        assertTrue("应当解析出标签，实际 ${mains.size}", mains.size >= 40)

        data class Parsed(val id: Long, val name: String, val cat: String, val walls: Int)

        val tags = mains.mapNotNull { main ->
            val nameLink = main.selectFirst("span.taglist-name a") ?: return@mapNotNull null
            val tid = Regex("/tag/(\\d+)").find(nameLink.attr("href"))
                ?.groupValues?.get(1)?.toLongOrNull() ?: return@mapNotNull null
            val stats = main.nextElementSibling()
            Parsed(
                id = tid,
                name = nameLink.text().trim(),
                cat = main.selectFirst("span.taglist-category a")?.text()?.trim().orEmpty(),
                walls = stats?.selectFirst("div.taglist-wallcount")
                    ?.text()?.filter { it.isDigit() }?.toIntOrNull() ?: 0,
            )
        }

        assertEquals("标签数应与 DOM 数一致", mains.size, tags.size)

        val first = tags.first()
        assertTrue("id 应为正数", first.id > 0)
        assertTrue("名称不应为空", first.name.isNotBlank())
        assertTrue("分类不应为空", first.cat.isNotBlank())

        // 实际首页第一个标签是 black background
        assertEquals("black background", first.name)
        assertEquals(2575L, first.id)
        assertEquals("Art & Design", first.cat)
        assertTrue("壁纸数应 > 1000，实际 ${first.walls}", first.walls > 1000)

        // 全部条目都要有合法数据
        tags.forEach { t ->
            assertTrue("bad id: $t", t.id > 0)
            assertTrue("bad name: $t", t.name.isNotBlank())
        }

        println("parsed ${tags.size} tags, first=${first.name}(${first.id}) cat=${first.cat} walls=${first.walls}")
    }

    @Test
    fun `parses tag categories from real page`() {
        val html = fixture("tags_popular.html")
        val doc = Jsoup.parse(html)

        val cats = doc.select("nav.nav-col-1 li a").mapNotNull { a ->
            val cid = Regex("/tags/(\\d+)").find(a.attr("href"))
                ?.groupValues?.get(1)?.toIntOrNull() ?: return@mapNotNull null
            cid to a.ownText().trim()
        }

        assertTrue("应解析出分类，实际 ${cats.size}", cats.size >= 8)
        cats.forEach { (id, name) ->
            assertTrue("bad cat id: $id", id > 0)
            assertTrue("bad cat name: $name", name.isNotBlank())
        }
        println("categories: ${cats.joinToString { "${it.second}(${it.first})" }}")
    }

    @Test
    fun `real tag page has no html entities left unescaped`() {
        val html = fixture("tags_popular.html")
        val doc = Jsoup.parse(html)
        val names = doc.select("div.taglist-tagmain span.taglist-name a").map { it.text() }
        names.forEach { n ->
            assertTrue("实体未解析: $n", !n.contains("&amp;") && !n.contains("&quot;"))
        }
    }
}
