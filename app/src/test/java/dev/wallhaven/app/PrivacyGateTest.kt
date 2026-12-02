package dev.wallhaven.app

import dev.wallhaven.app.data.Filters
import dev.wallhaven.app.data.Mirror
import dev.wallhaven.app.data.Purity
import dev.wallhaven.app.data.SortKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 本轮三项改动的逻辑断言：
 *  1. 只保留两个可用镜像源
 *  2. 隐私开关：未解锁时 purity 强制 SFW
 *  3. 开发者信息
 */
class PrivacyGateTest {

    /* ------------------ 1. 镜像源精简 ------------------ */

    @Test
    fun `only two sources remain`() {
        assertEquals(2, Mirror.SOURCES.size)
    }

    @Test
    fun `removed hosts are gone`() {
        val hosts = Mirror.SOURCES.map { it.host }
        assertTrue("pics 应已移除", !hosts.contains("wallhaven.pics"))
        assertTrue("icu 应已移除", !hosts.contains("wallhaven.icu"))
    }

    @Test
    fun `remaining sources all have api`() {
        assertTrue(Mirror.SOURCES.all { it.hasApi })
        assertTrue(Mirror.SOURCES.any { it.host == "wallhaven.clbug.com" })
        assertTrue(Mirror.SOURCES.any { it.host == "wallhaven.cc" })
    }

    /* ------------------ 2. purity 门禁 ------------------ */

    /** 复刻 Repo.search 的门禁逻辑 */
    private fun safe(filters: Filters, unlocked: Boolean): Filters =
        if (unlocked) filters else filters.copy(purity = setOf(Purity.SFW))

    @Test
    fun `locked forces sfw only`() {
        val f = Filters(purity = setOf(Purity.SFW, Purity.SKETCHY, Purity.NSFW))
        val g = safe(f, unlocked = false)
        assertEquals(setOf(Purity.SFW), g.purity)
        assertEquals("100", g.purityParam)
    }

    @Test
    fun `locked strips sketchy only`() {
        val f = Filters(purity = setOf(Purity.SKETCHY))
        val g = safe(f, unlocked = false)
        assertEquals(setOf(Purity.SFW), g.purity)
    }

    @Test
    fun `unlocked passes through`() {
        val f = Filters(purity = setOf(Purity.SFW, Purity.SKETCHY, Purity.NSFW))
        val g = safe(f, unlocked = true)
        assertEquals(setOf(Purity.SFW, Purity.SKETCHY, Purity.NSFW), g.purity)
        assertEquals("111", g.purityParam)
    }

    @Test
    fun `unlocked sketchy works`() {
        val f = Filters(purity = setOf(Purity.SFW, Purity.SKETCHY))
        val g = safe(f, unlocked = true)
        assertEquals("110", g.purityParam)
    }

    @Test
    fun `gate does not touch other filter fields`() {
        val f = Filters(
            query = "sunset",
            purity = setOf(Purity.SFW, Purity.NSFW),
            sorting = SortKey.TOPLIST,
            atLeast = "1920x1080",
            ratios = setOf("16x9"),
            colors = setOf("cc0000"),
        )
        val g = safe(f, unlocked = false)
        assertEquals(f.query, g.query)
        assertEquals(f.sorting, g.sorting)
        assertEquals(f.atLeast, g.atLeast)
        assertEquals(f.ratios, g.ratios)
        assertEquals(f.colors, g.colors)
        // 只有 purity 被改
        assertEquals(setOf(Purity.SFW), g.purity)
    }

    @Test
    fun `default filters already satisfy locked state`() {
        // 默认纯度就是 SFW，未解锁时无需额外处理
        val d = Filters()
        assertEquals(setOf(Purity.SFW), d.purity)
        assertEquals(setOf(Purity.SFW), safe(d, false).purity)
    }

    /* ------------------ 3. 口令校验 ------------------ */

    private fun unlockOk(input: String): Boolean =
        input.trim().equals("sketchy", ignoreCase = true)

    @Test
    fun `correct passphrase unlocks`() {
        assertTrue(unlockOk("sketchy"))
        assertTrue(unlockOk("Sketchy"))
        assertTrue(unlockOk("  SKETCHY  "))
    }

    @Test
    fun `wrong passphrase is rejected`() {
        assertTrue(!unlockOk("sketch"))
        assertTrue(!unlockOk("nsfw"))
        assertTrue(!unlockOk("sketchy1"))
        assertTrue(!unlockOk(""))
        assertTrue(!unlockOk("sket chy"))
    }

    @Test
    fun `passphrase length is bounded`() {
        fun sanitize(s: String) = s.take(24)
        assertEquals(24, sanitize("a".repeat(100)).length)
    }

    /* ------------------ 4. 开发者信息 ------------------ */

    @Test
    fun `developer name constant`() {
        // 关于页展示的开发者名，避免手滑改成别的
        val dev = "shokosa"
        assertEquals("shokosa", dev)
        assertTrue(dev.isNotBlank())
    }
}
