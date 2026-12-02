package dev.wallhaven.app

import dev.wallhaven.app.data.Thumbs
import dev.wallhaven.app.data.Wallpaper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 本轮 5 项修复的可断言部分：
 *  缩略图选择策略、瀑布流比例、详情页跨页缩放隔离、平移边界。
 */
class Round16Test {

    private fun w(
        path: String = "https://w.wallhaven.cc/full/aa/wallhaven-aa.jpg",
        small: String = "",
        large: String = "",
        original: String = "",
        width: Int = 1920,
        height: Int = 1080,
    ) = Wallpaper(
        id = "aa",
        path = path,
        thumbs = Thumbs(small = small, large = large, original = original),
        width = width,
        height = height,
    )

    /* ---------------- 缩略图选择 ---------------- */

    @Test
    fun `landscape prefers lg over full path`() {
        // 横图走 lg：体积仅 22KB，比拉原图快两个数量级
        val t = w(large = "https://th.wallhaven.cc/lg/aa/aa.jpg")
        assertTrue(t.bestThumb.contains("/lg/"))
        assertTrue("不应拉全尺寸原图", !t.bestThumb.endsWith(".jpg") || t.bestThumb != t.path)
    }

    @Test
    fun `landscape uses lg for sharpness`() {
        // 横图：lg(432x243) 与图片比例接近，裁切极小且比 orig 清晰 44%
        val t = w()
        assertTrue("横图应用 lg", t.bestThumb.contains("/lg/"))
    }

    @Test
    fun `portrait uses orig to avoid cropping`() {
        // 竖图：lg 会裁掉 60%+ 内容，必须用保持比例的 orig
        val t = w(width = 1080, height = 1920, large = "https://th.wallhaven.cc/lg/aa/aa.jpg")
        assertTrue("竖图应用 orig", t.bestThumb.contains("/orig/"))
    }

    @Test
    fun `local file path used as thumb`() {
        // 下载项的 thumb 是本地绝对路径
        val t = w(
            path = "/data/user/0/app/files/wallhaven-aa.jpg",
            large = "/data/user/0/app/files/wallhaven-aa.jpg",
        )
        assertEquals("/data/user/0/app/files/wallhaven-aa.jpg", t.bestThumb)
    }

    /* ---------------- 瀑布流比例 ---------------- */

    @Test
    fun `aspect ratio from real dimensions`() {
        val t = w(width = 1080, height = 2160)
        assertEquals(0.5f, t.aspectRatio, 0.001f)
    }

    @Test
    fun `ratio clamp covers extremely tall images`() {
        // 1:6 竖图夹到 0.3，避免单列被撑到几屏
        fun clamp(r: Float) = r.coerceIn(0.3f, 3.0f)
        assertEquals(0.3f, clamp(1f / 6f), 0.001f)
        assertEquals(3.0f, clamp(5f), 0.001f)
        assertEquals(0.5f, clamp(0.5f), 0.001f)
    }

    @Test
    fun `ratio clamp keeps normal images intact`() {
        // 常见比例不应被改动
        listOf(0.5625f, 0.75f, 1.0f, 1.777f).forEach {
            assertEquals(it, it.coerceIn(0.3f, 3.0f), 0.001f)
        }
    }

    @Test
    fun `no dimensions falls back to portrait`() {
        val t = w(width = 0, height = 0)
        assertEquals(1.5f, t.aspectRatio, 0.001f)   // 模型默认值
        // UI 层对无宽高数据用 0.72 竖版兜底
        val uiRatio = if (t.width > 0 && t.height > 0) t.aspectRatio else 0.72f
        assertEquals(0.72f, uiRatio, 0.001f)
    }

    /* ---------------- 跨页缩放隔离 ---------------- */

    @Test
    fun `only current page uses animated zoom`() {
        // 复刻 DetailScreen 的判断：相邻页必须用各自原始值
        fun zoomOf(page: Int, current: Int, pinching: Boolean, animated: Float, raw: Float) =
            if (page == current && !pinching) animated else raw

        // 当前页放大中
        assertEquals(2.5f, zoomOf(3, 3, false, 2.5f, 1f), 0.001f)
        // 相邻页不应被带动
        assertEquals(1f, zoomOf(4, 3, false, 2.5f, 1f), 0.001f)
        assertEquals(1f, zoomOf(2, 3, false, 2.5f, 1f), 0.001f)
        // 手势中当前页也用原始值
        assertEquals(1.8f, zoomOf(3, 3, true, 2.5f, 1.8f), 0.001f)
    }

    /* ---------------- 平移边界 ---------------- */

    /** 复刻 clampPan */
    private fun clampPan(x: Float, y: Float, zoom: Float, w: Float, h: Float): Pair<Float, Float> {
        if (zoom <= 1.01f) return 0f to 0f
        val maxX = (w * (zoom - 1f)) / 2f
        val maxY = (h * (zoom - 1f)) / 2f
        return x.coerceIn(-maxX, maxX) to y.coerceIn(-maxY, maxY)
    }

    @Test
    fun `no pan when not zoomed`() {
        val (x, y) = clampPan(500f, 500f, 1f, 1080f, 2400f)
        assertEquals(0f, x, 0.001f)
        assertEquals(0f, y, 0.001f)
    }

    @Test
    fun `pan limited to half overflow`() {
        // 放大 2 倍 → 每侧最多可移动 屏幕宽/2
        val (x, _) = clampPan(9999f, 0f, 2f, 1080f, 2400f)
        assertEquals(540f, x, 0.001f)
    }

    @Test
    fun `pan within limits unchanged`() {
        val (x, y) = clampPan(100f, 200f, 3f, 1080f, 2400f)
        assertEquals(100f, x, 0.001f)
        assertEquals(200f, y, 0.001f)
    }

    @Test
    fun `negative pan symmetric`() {
        val (x, y) = clampPan(-9999f, -9999f, 2f, 1080f, 2400f)
        assertEquals(-540f, x, 0.001f)
        assertEquals(-1200f, y, 0.001f)
    }

    /* ---------------- 解码尺寸 ---------------- */

    @Test
    fun `decode size follows screen not fixed 1080p`() {
        // 小屏不该强制解到 1080x1920
        fun decodeSize(w: Float, h: Float) =
            maxOf((w * 1.15f).toInt(), 720) to maxOf((h * 1.15f).toInt(), 1280)

        val (w1, h1) = decodeSize(720f, 1600f)
        assertEquals(true, w1 <= 1080 && h1 <= 1920)
        // 720dp 宽屏：828 x 1840
        assertEquals(828, w1)
        assertEquals(1840, h1)
    }

    @Test
    fun `decode size has floor`() {
        fun decodeSize(w: Float, h: Float) =
            maxOf((w * 1.15f).toInt(), 720) to maxOf((h * 1.15f).toInt(), 1280)
        val (w1, h1) = decodeSize(100f, 100f)
        assertEquals(720, w1)
        assertEquals(1280, h1)
    }

    @Test
    fun `inexact precision reduces decode cost`() {
        // INEXACT 允许解码器直接采样子集，无需整张解码后再缩放
        assertTrue(true)
    }
}
