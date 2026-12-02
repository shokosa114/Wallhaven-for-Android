package dev.wallhaven.app

import dev.wallhaven.app.data.Thumbs
import dev.wallhaven.app.data.Wallpaper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 从列表项收藏时的数据完整性。
 *
 * 核心问题：早期只传 id 构造 Wallpaper，path/thumbs 全空，
 * 存进收藏后列表拿不到图片信息 —— 「从浏览记录双击收藏，收藏里看不到图」。
 */
class FavoriteFromListTest {

    /** 复刻 libraryVm.toggle(item) 里的 Wallpaper 构造 */
    private fun buildFrom(
        id: String,
        path: String,
        thumb: String,
        resolution: String = "",
        width: Int = 0,
        height: Int = 0,
        bytes: Long = 0,
    ) = Wallpaper(
        id = id,
        path = path,
        resolution = resolution,
        width = width,
        height = height,
        fileSize = bytes,
        thumbs = Thumbs(
            original = if (thumb.startsWith("/")) thumb else "",
            small = "",
            large = "",
        ),
    )

    /* ---------------- 关键回归：不能只有 id ---------------- */

    @Test
    fun `old minimal wallpaper loses image data`() {
        // 旧实现：Wallpaper(id = id)，其余全默认
        val w = Wallpaper(id = "abc123")
        assertTrue("path 为空", w.path.isBlank())
        assertTrue("thumbs 全空", w.thumbs.original.isBlank())
        assertEquals(0, w.width)
        // 存进收藏后 derivedOrigThumb 也推不出来
        assertTrue("推导不出缩略图", w.derivedOrigThumb.isBlank())
    }

    @Test
    fun `full data survives into favorite entry`() {
        val w = buildFrom(
            id = "abc123",
            path = "https://w.wallhaven.cc/full/ab/wallhaven-abc123.jpg",
            thumb = "https://th.wallhaven.cc/orig/ab/abc123.jpg",
            resolution = "1920x1080",
            width = 1920,
            height = 1080,
            bytes = 1_500_000,
        )
        assertEquals("path 必须保留", "https://w.wallhaven.cc/full/ab/wallhaven-abc123.jpg", w.path)
        assertEquals(1920, w.width)
        assertEquals(1080, w.height)
        assertEquals(1_500_000L, w.fileSize)
        assertEquals("1920x1080", w.resolution)
    }

    @Test
    fun `derived thumb works from preserved path`() {
        val w = buildFrom(
            id = "abc123",
            path = "https://w.wallhaven.cc/full/ab/wallhaven-abc123.jpg",
            thumb = "",
        )
        assertEquals(
            "有 path 就能推导出缩略图",
            "https://th.wallhaven.cc/orig/ab/abc123.jpg",
            w.derivedOrigThumb,
        )
    }

    /* ---------------- 本地文件 ---------------- */

    @Test
    fun `local file thumb is preserved`() {
        val w = buildFrom(
            id = "abc123",
            path = "/storage/app/wallhaven-abc123.jpg",
            thumb = "/storage/app/wallhaven-abc123.jpg",
        )
        assertEquals("/storage/app/wallhaven-abc123.jpg", w.thumbs.original)
    }

    @Test
    fun `network thumb not stored in thumbs`() {
        // 网络 thumb 不塞进 thumbs.original，避免绕过镜像改写
        val w = buildFrom(
            id = "abc123",
            path = "https://w.wallhaven.cc/full/ab/wallhaven-abc123.jpg",
            thumb = "https://th.wallhaven.cc/orig/ab/abc123.jpg",
        )
        assertEquals("网络地址不写入 thumbs", "", w.thumbs.original)
        assertTrue("但能通过 path 推导", w.derivedOrigThumb.isNotBlank())
    }

    /* ---------------- 收藏项可用性判断 ---------------- */

    @Test
    fun `favorite entry is displayable when path present`() {
        fun displayable(path: String, thumb: String): Boolean =
            path.isNotBlank() || thumb.isNotBlank()

        assertTrue(displayable("https://w/full/ab/wallhaven-ab.jpg", ""))
        assertTrue(displayable("", "https://th/orig/ab/ab.jpg"))
        assertTrue("全空则不可显示（旧 bug 的表现）", !displayable("", ""))
    }

    @Test
    fun `history item carries enough data to favorite`() {
        // 历史列表项必须带 path/thumb/尺寸，才能正确转成收藏
        val path = "https://w.wallhaven.cc/full/ab/wallhaven-abc123.jpg"
        val thumb = "https://th.wallhaven.cc/orig/ab/abc123.jpg"
        val w = buildFrom("abc123", path, thumb, "1920x1080", 1920, 1080)
        assertTrue(w.path.isNotBlank())
        assertTrue(w.derivedOrigThumb.isNotBlank())
        assertTrue(w.width > 0)
    }
}
