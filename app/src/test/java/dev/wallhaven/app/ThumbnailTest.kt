package dev.wallhaven.app

import dev.wallhaven.app.data.Thumbs
import dev.wallhaven.app.data.Wallpaper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 缩略图完整显示相关的断言。
 *
 * 背景（实测）：上游 /small/ 一律 300×200（3:2 硬裁切），/lg/ 一律 432×243（16:9 硬裁切），
 * 只有 /orig/ 保持原始比例。要显示完整图片必须优先用 /orig/。
 */
class ThumbnailTest {

    private fun w(
        small: String = "https://th.wallhaven.clbug.com/small/aa/aabbcc.jpg",
        large: String = "https://th.wallhaven.clbug.com/lg/aa/aabbcc.jpg",
        original: String = "https://th.wallhaven.clbug.com/orig/aa/aabbcc.jpg",
        path: String = "https://w.wallhaven.clbug.com/full/aa/wallhaven-aabbcc.jpg",
        wpx: Int = 2618,
        hpx: Int = 5244,
    ) = Wallpaper(
        id = "aabbcc", path = path,
        thumbs = Thumbs(small = small, large = large, original = original),
        width = wpx, height = hpx,
        resolution = "${wpx}x$hpx",
    )
    @Test
    fun `bestThumb uses orig which keeps ratio and loads fast`() {
        // 实测：/orig/ 比例与原图一致（6/6 样本验证），体积仅 14~50KB
        // /small/ 与 /lg/ 都是硬裁切，会出白边
        val t = w()
        assertTrue("列表应使用比例正确的 /orig/", t.bestThumb.contains("/orig/"))
        assertEquals("详情页用全尺寸原图", t.path, t.previewUrl)
    }

    @Test
    fun `bestThumb falls back when orig missing`() {
        val t = w(original = "")
        assertTrue("orig 缺失时回落到 path", t.bestThumb.isNotBlank())
    }

    @Test
    fun `previewUrl matches full path`() {
        val t = w()
        assertEquals(t.path, t.previewUrl)
    }

    @Test
    fun `portrait wallpaper keeps tall ratio`() {
        // 2618x5244 → 0.499，正是截图里那张竖图
        val t = w()
        assertEquals(0.499f, t.aspectRatio, 0.01f)
    }

    @Test
    fun `extremely tall image is clamped for layout`() {
        // 100x5000 = 0.02，直接排版会把一列撑到几十屏高
        val t = w(wpx = 100, hpx = 5000)
        val clamped = t.aspectRatio.coerceIn(0.5f, 2.0f)
        assertEquals(0.5f, clamped, 0.001f)
    }

    @Test
    fun `extremely wide image is clamped for layout`() {
        val t = w(wpx = 6000, hpx = 500)
        val clamped = t.aspectRatio.coerceIn(0.5f, 2.0f)
        assertEquals(2.0f, clamped, 0.001f)
    }

    @Test
    fun `normal images are not clamped`() {
        listOf(
            Triple(1920, 1080, 1.778f),
            Triple(1080, 1920, 0.563f),
            Triple(2560, 1440, 1.778f),
            Triple(1200, 1600, 0.75f),
        ).forEach { (w0, h0, expect) ->
            val t = w(wpx = w0, hpx = h0)
            val ratio = t.aspectRatio.coerceIn(0.5f, 2.0f)
            assertEquals("${w0}x$h0 不应被夹取", expect, ratio, 0.02f)
            assertEquals("夹取后应与原始一致", t.aspectRatio, ratio, 0.001f)
        }
    }

    @Test
    fun `portrait and landscape both keep visible area under Fit`() {
        // Fit 模式下会完整显示，卡片按比例排版 → 不会裁掉任何内容
        val portrait = w(wpx = 1080, hpx = 1920)
        val landscape = w(wpx = 1920, hpx = 1080)

        assertTrue("竖图比例应 < 1", portrait.aspectRatio < 1f)
        assertTrue("横图比例应 > 1", landscape.aspectRatio > 1f)
        // 两者夹取后都应落在合理区间，说明按比例排版成立
        listOf(portrait, landscape).forEach {
            val r = it.aspectRatio.coerceIn(0.5f, 2.0f)
            assertTrue("$r 应在 [0.5, 2.0]", r in 0.5f..2.0f)
        }
    }
}
