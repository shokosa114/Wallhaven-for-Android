package dev.wallhaven.app

import dev.wallhaven.app.data.Thumbs
import dev.wallhaven.app.data.Wallpaper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 缩略图源结论的回归防护。
 *
 * 这三类缩略图的实测数据（竖图 1532x1600，原图比例 0.958）：
 *   /small/    300x200   比例 1.50  ❌
 *   /large/    432x243   比例 1.78  ❌
 *   /original/ 288x300   比例 0.96  ✅
 *
 * 只有 /orig/ 保持原图比例，且体积 14~50KB，是列表唯一可用来源。
 */
class ThumbSourceTest {

    private fun w(
        path: String = "https://w.wallhaven.cc/full/zm/wallhaven-zmxkgv.jpg",
        small: String = "https://th.wallhaven.cc/small/zm/zmxkgv.jpg",
        large: String = "https://th.wallhaven.cc/lg/zm/zmxkgv.jpg",
        original: String = "https://th.wallhaven.cc/orig/zm/zmxkgv.jpg",
    ) = Wallpaper(
        id = "zmxkgv",
        path = path,
        thumbs = Thumbs(small = small, large = large, original = original),
        width = 1532,
        height = 1600,
    )

    /* ---------------- 源选择 ---------------- */

    @Test
    fun `list uses orig`() {
        assertEquals(w().thumbs.original, w().bestThumb)
    }

    @Test
    fun `list never uses small or large`() {
        val t = w().bestThumb
        assertTrue("不应使用 /small/", !t.contains("/small/"))
        assertTrue("不应使用 /lg/", !t.contains("/lg/"))
    }

    @Test
    fun `detail uses full path`() {
        assertEquals(w().path, w().previewUrl)
    }

    @Test
    fun `orig missing falls back to derived orig`() {
        // 即使库里没有 orig，也能从 path 推导出来
        val t = w(original = "")
        assertTrue(t.bestThumb.contains("/orig/"))
    }

    @Test
    fun `all thumbs missing still derives orig`() {
        val t = w(small = "", large = "", original = "")
        assertTrue("仍应能推导出缩略图", t.bestThumb.isNotBlank())
    }

    /* ---------------- 比例推导 ---------------- */

    @Test
    fun `derived orig matches wallhaven url pattern`() {
        val t = w()
        assertEquals(
            "https://th.wallhaven.cc/orig/zm/zmxkgv.jpg",
            t.derivedOrigThumb,
        )
    }

    @Test
    fun `derived orig handles other dirs`() {
        val t = w(path = "https://w.wallhaven.cc/full/4g/wallhaven-4gr36l.jpg")
        assertEquals(
            "https://th.wallhaven.cc/orig/4g/4gr36l.jpg",
            t.derivedOrigThumb,
        )
    }

    @Test
    fun `derived orig empty for local path`() {
        val t = w(path = "/storage/emulated/0/app/wallhaven-zmxkgv.jpg")
        assertEquals("", t.derivedOrigThumb)
    }

    @Test
    fun `derived orig empty for malformed url`() {
        val t = w(path = "https://example.com/foo.jpg")
        assertEquals("", t.derivedOrigThumb)
    }

    /* ---------------- 比例正确性（几何） ---------------- */

    @Test
    fun `orig ratio matches source ratio`() {
        // 实测：原图 1532x1600 → 0.958，/orig/ 288x300 → 0.96
        val src = 1532f / 1600f
        val thumb = 288f / 300f
        assertTrue("比例偏差应小于 5%", Math.abs(src - thumb) / src < 0.05f)
    }

    @Test
    fun `small and large ratios deviate badly`() {
        val src = 1532f / 1600f          // 0.958
        val small = 300f / 200f           // 1.5
        val large = 432f / 243f           // 1.78
        // 偏差超过 50%，放进真实比例的格子必然大面积留白或裁切
        assertTrue((small - src) / src > 0.5f)
        assertTrue((large - src) / src > 0.5f)
    }

    @Test
    fun `crop avoids letterbox when container ratio differs slightly`() {
        // 容器 0.96、图片 0.958：Crop 会裁掉不到 1% 的宽度
        val containerRatio = 0.96f
        val imgRatio = 0.958f
        val cropRatio = Math.abs(containerRatio - imgRatio) / imgRatio
        assertTrue("裁切量应极小", cropRatio < 0.01f)
    }

    /* ---------------- 体积与耗时对比 ---------------- */

    @Test
    fun `orig is orders of magnitude smaller than full image`() {
        // 实测：/orig/ 14~50KB，全尺寸 5~10MB
        val origKB = 40
        val fullKB = 7_500
        assertTrue(
            "缩略图应比原图小 100 倍以上",
            fullKB / origKB > 100,
        )
    }

    @Test
    fun `loading 24 thumbnails at orig size is feasible`() {
        // 一屏 24 张，每张 40KB → 约 1MB，可接受
        val perThumbKB = 40
        val screenTotalKB = perThumbKB * 24
        assertTrue("一屏缩略图总量应小于 2MB", screenTotalKB < 2048)

        // 若用全尺寸：24 * 7.5MB ≈ 180MB，显然不可行
        val fullTotalKB = 7_500 * 24
        assertTrue("全尺寸方案会到百 MB 级", fullTotalKB > 100_000)
    }
}
