package dev.wallhaven.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 口令去重窗口逻辑。
 *
 * 规则：同一条口令在 10 分钟内不重复弹窗；超过窗口期可再次触发。
 */
class ShareDedupeTest {

    private val windowMs = 10 * 60 * 1000L

    /** 复刻 MainActivity.offerShare 的判断 */
    private fun shouldOffer(
        id: String,
        lastId: String?,
        lastAt: Long,
        now: Long,
    ): Boolean {
        val withinWindow = id == lastId && (now - lastAt) < windowMs
        return !withinWindow
    }

    /* ---------------- 窗口内抑制 ---------------- */

    @Test
    fun `same code within window is suppressed`() {
        val now = 1_000_000L
        // 刚处理完 1 秒
        assertTrue(!shouldOffer("abc123", "abc123", now - 1_000, now))
        // 5 分钟
        assertTrue(!shouldOffer("abc123", "abc123", now - 5 * 60_000, now))
        // 9 分 59 秒
        assertTrue(!shouldOffer("abc123", "abc123", now - (10 * 60_000 - 1_000), now))
    }

    @Test
    fun `same code after window can trigger again`() {
        val now = 1_000_000L
        // 正好 10 分钟
        assertTrue(shouldOffer("abc123", "abc123", now - windowMs, now))
        // 11 分钟
        assertTrue(shouldOffer("abc123", "abc123", now - 11 * 60_000, now))
        // 一小时
        assertTrue(shouldOffer("abc123", "abc123", now - 60 * 60_000, now))
    }

    /* ---------------- 不同口令 ---------------- */

    @Test
    fun `different code always triggers`() {
        val now = 1_000_000L
        // 即使刚处理过别的口令，新口令应立即弹窗
        assertTrue(shouldOffer("new999", "abc123", now - 1_000, now))
    }

    @Test
    fun `no history always triggers`() {
        val now = 1_000_000L
        assertTrue(shouldOffer("abc123", null, 0L, now))
    }

    /* ---------------- 边界 ---------------- */

    @Test
    fun `exactly at window boundary triggers`() {
        val now = 1_000_000L
        // 恰好等于窗口长度时应允许（用 < 判断）
        assertTrue(shouldOffer("abc123", "abc123", now - windowMs, now))
    }

    @Test
    fun `one ms before boundary suppressed`() {
        val now = 1_000_000L
        assertTrue(!shouldOffer("abc123", "abc123", now - windowMs + 1, now))
    }

    @Test
    fun `clock going backwards still suppresses`() {
        // 系统时间被调早：now - lastAt 为负，仍小于窗口 → 继续抑制。
        // 这是可接受的降级：宁可少弹一次，也不要在时间异常时疯狂弹窗。
        val now = 1_000_000L
        assertTrue(!shouldOffer("abc123", "abc123", now + 60_000, now))
    }

    /* ---------------- 持久化格式 ---------------- */

    @Test
    fun `persisted format roundtrip`() {
        val id = "7jmkj3"
        val ts = 1_700_000_000_000L
        val raw = "$id|$ts"
        val parts = raw.split("|")
        assertEquals(2, parts.size)
        assertEquals(id, parts[0])
        assertEquals(ts, parts[1].toLong())
    }

    @Test
    fun `malformed persisted value is ignored`() {
        listOf("", "abc", "abc|", "abc|xyz").forEach { raw ->
            val parts = raw.split("|")
            // 与 Prefs.getLastShareCode 一致：先判段数，再解析时间戳
            val valid = parts.size == 2 && parts[1].toLongOrNull() != null
            assertTrue("应判为无效: [$raw]", !valid)
        }
    }

    @Test
    fun `empty id with timestamp is treated as no history`() {
        // "|123" 能拆成 ["", "123"]，但 id 为空，调用方应视为无记录
        val parts = "|123".split("|")
        assertEquals(2, parts.size)
        assertTrue("id 为空应视为无效", parts[0].isBlank())
    }

    @Test
    fun `window is ten minutes`() {
        assertEquals(600_000L, windowMs)
    }
}
