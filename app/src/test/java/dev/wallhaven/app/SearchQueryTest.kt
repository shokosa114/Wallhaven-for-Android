package dev.wallhaven.app

import dev.wallhaven.app.data.Category
import dev.wallhaven.app.data.Filters
import dev.wallhaven.app.data.Purity
import dev.wallhaven.app.data.SortKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 搜索页的查询词保持。
 *
 * 核心问题：筛选面板不管理查询词，它传来的 Filters.query 是空的。
 * 若整体覆盖，会把搜索词清掉 —— 表现为
 *   · 筛选后结果被重置成全站列表
 *   · 翻页翻出别的作者的图
 */
class SearchQueryTest {

    /* ---------------- applyFilters 保留 query ---------------- */

    /** 复刻 ListingViewModel.applyFilters 的合并逻辑 */
    private fun applyFilters(current: Filters, incoming: Filters): Filters =
        incoming.copy(query = current.query)

    @Test
    fun `filter panel does not clear search query`() {
        val current = Filters(query = "@Javv", sorting = SortKey.DATE_ADDED)
        val fromPanel = Filters(
            query = "",                       // 面板不管查询词
            purity = setOf(Purity.SFW, Purity.SKETCHY),
            atLeast = "1920x1080",
        )
        val merged = applyFilters(current, fromPanel)

        assertEquals("搜索词必须保留", "@Javv", merged.query)
        assertEquals(setOf(Purity.SFW, Purity.SKETCHY), merged.purity)
        assertEquals("1920x1080", merged.atLeast)
    }

    @Test
    fun `tag query also preserved`() {
        val current = Filters(query = "id:24972")
        val merged = applyFilters(current, Filters(purity = setOf(Purity.SFW)))
        assertEquals("id:24972", merged.query)
    }

    @Test
    fun `empty query stays empty for normal modes`() {
        val merged = applyFilters(Filters(query = ""), Filters(purity = setOf(Purity.SFW)))
        assertEquals("", merged.query)
    }

    @Test
    fun `reset filters keeps query`() {
        // 用户点「重置」只应清筛选条件，不该清搜索词
        val current = Filters(query = "@Javv", purity = setOf(Purity.SFW, Purity.NSFW))
        val merged = applyFilters(current, Filters())
        assertEquals("@Javv", merged.query)
        assertEquals(setOf(Purity.SFW), merged.purity)  // Filters() 的默认纯度
    }

    /* ---------------- load 兜底 ---------------- */

    /** 复刻 load 里的 effective 计算 */
    private fun effective(
        mode: String,
        f: Filters,
        lastQuery: String,
    ): Filters {
        val needGuard = (mode == "SEARCH" || mode == "TAG") &&
            f.query.isBlank() && lastQuery.isNotBlank()
        return if (needGuard) f.copy(query = lastQuery) else f
    }

    @Test
    fun `empty query in search mode falls back`() {
        val f = Filters(query = "")
        val r = effective("SEARCH", f, "@Javv")
        assertEquals("应回退到上次查询词，否则会请求全站", "@Javv", r.query)
    }

    @Test
    fun `empty query in tag mode falls back`() {
        val r = effective("TAG", Filters(query = ""), "id:24972")
        assertEquals("id:24972", r.query)
    }

    @Test
    fun `non-empty query is untouched`() {
        val r = effective("SEARCH", Filters(query = "@Other"), "@Javv")
        assertEquals("@Other", r.query)
    }

    @Test
    fun `latest mode not guarded`() {
        // 最新/热门等栏目本来就没有查询词，不该被兜底
        val r = effective("LATEST", Filters(query = ""), "@Javv")
        assertEquals("", r.query)
    }

    @Test
    fun `no history means no fallback`() {
        val r = effective("SEARCH", Filters(query = ""), "")
        assertEquals("", r.query)
    }

    /* ---------------- 翻页一致性 ---------------- */

    @Test
    fun `pagination uses same query as first page`() {
        // loadMore 走 load，load 读 _filters.value
        // 只要 applyFilters 不清 query，翻页就会保持一致
        val filters = Filters(query = "@Javv", purity = setOf(Purity.SFW))
        val page1 = filters.toQueryParams(1)
        val page2 = filters.toQueryParams(2)

        assertEquals(page1["q"], page2["q"])
        assertEquals("@Javv", page1["q"])
        assertEquals("1", page1["page"])
        assertEquals("2", page2["page"])
    }

    @Test
    fun `query present in params only when non-blank`() {
        assertTrue(!Filters(query = "").toQueryParams(1).containsKey("q"))
        assertEquals("@Javv", Filters(query = "@Javv").toQueryParams(1)["q"])
    }

    @Test
    fun `filters combine with query in params`() {
        val f = Filters(
            query = "@Javv",
            purity = setOf(Purity.SFW, Purity.SKETCHY),
            categories = setOf(Category.ANIME),
            atLeast = "1920x1080",
        )
        val p = f.toQueryParams(1)
        assertEquals("@Javv", p["q"])
        // 位序：purity=SFW,SKETCHY,NSFW；categories=GENERAL,ANIME,PEOPLE
        assertEquals("110", p["purity"])     // sfw + sketchy
        assertEquals("010", p["categories"]) // anime only
        assertEquals("1920x1080", p["atleast"])
    }
}
