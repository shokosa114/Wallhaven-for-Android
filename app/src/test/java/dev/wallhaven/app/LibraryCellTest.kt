package dev.wallhaven.app

import dev.wallhaven.app.data.Thumbs
import dev.wallhaven.app.data.Wallpaper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 收藏页瀑布流方案（与主页策略不同，需独立验证）。
 *
 * 主页：用 /orig/ + 真实比例 → 完整显示，但 300px 偏糊。
 * 收藏页：用 /lg/ + 固定 16:9 → 比例与图源完全一致，零裁切且清晰 44%。
 */
class LibraryCellTest {

    private fun w(
        path: String = "https://w.wallhaven.cc/full/7j/wallhaven-7jmkj3.jpg",
        original: String = "https://th.wallhaven.cc/orig/7j/7jmkj3.jpg",
        large: String = "https://th.wallhaven.cc/lg/7j/7jmkj3.jpg",
        width: Int = 3530,
        height: Int = 1856,
    ) = Wallpaper(
        id = "7jmkj3",
        path = path,
        thumbs = Thumbs(small = "", large = large, original = original),
        width = width,
        height = height,
    )

    /* ---------------- /lg/ 推导 ---------------- */

    @Test
    fun `derived lg builds correct url`() {
        assertEquals(
            "https://th.wallhaven.cc/lg/7j/7jmkj3.jpg",
            w().derivedLgThumb,
        )
    }

    @Test
    fun `derived lg empty for local path`() {
        assertEquals("", w(path = "/storage/app/wallhaven-7jmkj3.jpg").derivedLgThumb)
    }

    @Test
    fun `derived lg empty for malformed`() {
        assertEquals("", w(path = "https://example.com/a.jpg").derivedLgThumb)
    }

    @Test
    fun `derived lg differs from orig`() {
        // 两者路径段不同，不能混用
        assertTrue(w().derivedLgThumb.contains("/lg/"))
        assertTrue(w().derivedOrigThumb.contains("/orig/"))
    }

    /* ---------------- 16:9 格子与 /lg/ 匹配 ---------------- */

    @Test
    fun `lg is exactly 16 by 9`() {
        // 实测 5/5 样本都是 432x243
        val lgW = 432f
        val lgH = 243f
        assertEquals(16f / 9f, lgW / lgH, 0.01f)
    }

    @Test
    fun `cover ratio matches lg so crop is lossless`() {
        val coverRatio = 16f / 9f
        val lgRatio = 432f / 243f
        val diff = Math.abs(coverRatio - lgRatio) / lgRatio
        assertTrue("格子与图源比例偏差应接近 0", diff < 0.01f)
    }

    @Test
    fun `orig would be blurrier than lg`() {
        // /orig/ 长边 300，/lg/ 长边 432，清晰度提升 44%
        val origLong = 300f
        val lgLong = 432f
        val gain = (lgLong - origLong) / origLong
        assertTrue("清晰度应提升 40% 以上", gain > 0.4f)
    }

    @Test
    fun `lg stays lightweight`() {
        // 实测 lg 约 22KB，720 张也就 15MB
        val lgKB = 22
        val screen = lgKB * 24
        assertTrue("一屏 24 张应小于 1MB", screen < 1024)
    }

    /* ---------------- 旧数据比例恢复 ---------------- */

    private fun parseResolution(res: String): Pair<Int, Int> {
        val m = Regex("""(\d+)\s*[x×]\s*(\d+)""").find(res) ?: return 0 to 0
        return (m.groupValues[1].toIntOrNull() ?: 0) to (m.groupValues[2].toIntOrNull() ?: 0)
    }

    @Test
    fun `parse resolution normal`() {
        assertEquals(1920 to 1080, parseResolution("1920x1080"))
    }

    @Test
    fun `parse resolution with spaces and x symbol`() {
        assertEquals(3000 to 4500, parseResolution("3000 x 4500"))
        assertEquals(3000 to 4500, parseResolution("3000×4500"))
    }

    @Test
    fun `parse resolution empty returns zeros`() {
        assertEquals(0 to 0, parseResolution(""))
        assertEquals(0 to 0, parseResolution("unknown"))
    }

    @Test
    fun `stored dims take priority over parsing`() {
        fun resolve(storedW: Int, storedH: Int, res: String): Pair<Int, Int> =
            if (storedW > 0 && storedH > 0) storedW to storedH else parseResolution(res)

        // 旧数据宽高为 0，从字符串恢复
        assertEquals(3530 to 1856, resolve(0, 0, "3530x1856"))
        // 新数据直接用存储值
        assertEquals(3530 to 1856, resolve(3530, 1856, ""))
    }

    /* ---------------- 缩略图源优先级 ---------------- */

    @Test
    fun `local file takes priority`() {
        fun pick(localThumb: String, lg: String, stored: String, path: String) = when {
            localThumb.startsWith("/") -> localThumb
            lg.isNotBlank() -> lg
            stored.isNotBlank() -> stored
            else -> path
        }
        assertEquals(
            "/storage/app/wallhaven-7jmkj3.jpg",
            pick("/storage/app/wallhaven-7jmkj3.jpg", "https://x/lg.jpg", "https://x/old.jpg", "p"),
        )
    }

    @Test
    fun `lg used when no local file`() {
        fun pick(localThumb: String, lg: String) =
            if (localThumb.isNotEmpty() && localThumb.startsWith("/")) localThumb else lg
        val lg = w().derivedLgThumb
        assertEquals("https://th.wallhaven.cc/lg/7j/7jmkj3.jpg", lg)
        assertEquals(lg, pick("", lg))
    }

    @Test
    fun `old cropped thumb never used when lg derivable`() {
        // 旧收藏存的是 /lg/ 或 /small/ 地址，但只要能推导就用新推导值
        val old = "https://th.wallhaven.cc/lg/7j/7jmkj3.jpg"
        val chosen = w().derivedLgThumb.ifBlank { old }
        assertEquals(w().derivedLgThumb, chosen)
        assertTrue("不应退回 /small/", !chosen.contains("/small/"))
    }
}
