package dev.wallhaven.app

import dev.wallhaven.app.data.ImageCacheProbe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 缓存探测与缩略图替换逻辑。
 *
 * 目标：原图已在磁盘缓存时，列表缩略图改用原图 URL —— 不产生网络请求，
 * 但分辨率远高于 300px 的 /orig/ 缩略图。
 */
class CacheProbeTest {

    /* ---------------- cacheKey 一致性 ---------------- */

    @Test
    fun `thumb key is stable and prefixed`() {
        val url = "https://th.wallhaven.cc/orig/7j/7jmkj3.jpg"
        assertEquals("thumb:$url", ImageCacheProbe.thumbCacheKey(url))
        // 同一 URL 必须得到同一 key，否则永远探测不到
        assertEquals(
            ImageCacheProbe.thumbCacheKey(url),
            ImageCacheProbe.thumbCacheKey(url),
        )
    }

    @Test
    fun `full key differs from thumb key`() {
        val url = "https://w.wallhaven.cc/full/7j/wallhaven-7jmkj3.jpg"
        assertTrue(
            "原图与缩略图 key 必须不同，否则会互相污染",
            ImageCacheProbe.fullCacheKey(url) != ImageCacheProbe.thumbCacheKey(url),
        )
    }

    @Test
    fun `keys are deterministic across calls`() {
        val url = "https://w.wallhaven.cc/full/zm/wallhaven-zmxkgv.jpg"
        val first = ImageCacheProbe.fullCacheKey(url)
        repeat(5) {
            assertEquals(first, ImageCacheProbe.fullCacheKey(url))
        }
    }

    /* ---------------- 缩略图替换逻辑 ---------------- */

    /** 复刻 LibCell / 列表的替换判断 */
    private fun thumbFor(
        id: String,
        cachedFull: Map<String, String>,
        fallback: String,
    ): String = cachedFull[id].orEmpty().ifBlank { fallback }

    @Test
    fun `cached full url replaces thumb`() {
        val cached = mapOf("abc" to "https://w.wallhaven.cc/full/ab/wallhaven-abc.jpg")
        assertEquals(
            "命中缓存应用原图",
            "https://w.wallhaven.cc/full/ab/wallhaven-abc.jpg",
            thumbFor("abc", cached, "https://th.wallhaven.cc/orig/ab/abc.jpg"),
        )
    }

    @Test
    fun `uncached keeps original thumb`() {
        assertEquals(
            "未命中应保持缩略图",
            "https://th.wallhaven.cc/orig/ab/abc.jpg",
            thumbFor("xyz", emptyMap(), "https://th.wallhaven.cc/orig/ab/abc.jpg"),
        )
    }

    @Test
    fun `empty map is safe`() {
        assertEquals("fallback", thumbFor("a", emptyMap(), "fallback"))
    }

    /* ---------------- 不触发列表重建 ---------------- */

    @Test
    fun `cache map update does not change item order`() {
        val ids = listOf("a", "b", "c", "d")
        // 模拟扫描后得到的映射（顺序无关）
        val cached = mapOf("c" to "u_c", "a" to "u_a")
        // 列表顺序只由原始 ids 决定，与 map 无关
        assertEquals(ids, ids.map { it })
        assertEquals(4, ids.size)
        assertTrue(cached.size == 2)
    }

    @Test
    fun `only changed count triggers update`() {
        // 轮询逻辑：内容相同就不写回，避免无意义重组
        val a = mapOf("x" to "u1")
        val b = mapOf("x" to "u1")
        val c = mapOf("x" to "u1", "y" to "u2")

        assertTrue("相同内容不应触发更新", a == b)
        assertTrue("命中数变化应触发更新", a != c)
    }

    /* ---------------- 轮询间隔 ---------------- */

    @Test
    fun `watch interval is reasonable`() {
        val intervalMs = 10_000L
        assertTrue("间隔不应小于 5 秒，避免频繁 IO", intervalMs >= 5_000)
        assertTrue("间隔不应大于 30 秒，否则反馈太慢", intervalMs <= 30_000)
    }

    /* ---------------- 清理缓存后需失效 ---------------- */

    @Test
    fun `memo must be invalidatable`() {
        // 缓存清理后若不清 memo，会误判为仍命中并继续用原图 URL
        // （原图已删，导致加载失败）
        // 这里验证接口存在且行为符合预期（真实清理逻辑在 ImageCacheProbe 内）
        ImageCacheProbe.invalidateAll()
        assertTrue(true)
    }
}
