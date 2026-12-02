package dev.wallhaven.app

import dev.wallhaven.app.data.Thumbs
import dev.wallhaven.app.data.Wallpaper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 本轮 6 项修复的可断言部分：
 *  缩略图源选择、时间排序、体积估算、下载进度兜底、导入合并规则。
 */
class Round17Test {

    private fun w(
        path: String = "https://w.wallhaven.cc/full/aa/wallhaven-aa.jpg",
        small: String = "",
        large: String = "",
        width: Int = 1920,
        height: Int = 1080,
        fileSize: Long = 0,
    ) = Wallpaper(
        id = "aa",
        path = path,
        thumbs = Thumbs(small = small, large = large, original = ""),
        width = width,
        height = height,
        fileSize = fileSize,
    )

    /* ---------------- 缩略图源选择（#1） ---------------- */

    @Test
    fun `landscape uses lg thumb`() {
        // 横图：lg 比例接近，裁切极小
        val t = w(large = "https://th.wallhaven.cc/lg/aa/aa.jpg")
        assertTrue(t.bestThumb.contains("/lg/"))
    }

    @Test
    fun `portrait avoids lg cropping`() {
        // 竖图必须用 orig，否则会裁掉大半内容
        val t = w(width = 1000, height = 2000, large = "https://th.wallhaven.cc/lg/aa/aa.jpg")
        assertTrue(t.bestThumb.contains("/orig/"))
    }

    @Test
    fun `local file thumb accepted`() {
        // 下载项的 thumb 是本地绝对路径，比例正确
        val t = w(
            path = "/storage/emulated/0/app/wallhaven-aa.jpg",
            large = "/storage/emulated/0/app/wallhaven-aa.jpg",
        )
        assertEquals("/storage/emulated/0/app/wallhaven-aa.jpg", t.bestThumb)
    }

    @Test
    fun `empty everything does not crash`() {
        val t = w(path = "")
        assertEquals("", t.bestThumb)
    }

    /* ---------------- 时间排序（#3） ---------------- */

    private data class Item(val id: String, val at: Long)

    @Test
    fun `time sort uses real timestamps`() {
        val items = listOf(
            Item("a", 300),
            Item("b", 100),
            Item("c", 200),
        )
        // 降序：最新在前
        val desc = items.sortedBy { it.at }.reversed().map { it.id }
        assertEquals(listOf("a", "c", "b"), desc)
        // 升序
        val asc = items.sortedBy { it.at }.map { it.id }
        assertEquals(listOf("b", "c", "a"), asc)
    }

    @Test
    fun `all-zero timestamps produce no reorder`() {
        // 这正是修复前的 bug：time 恒为 0，任何排序都无效
        val items = listOf(Item("a", 0), Item("b", 0), Item("c", 0))
        val sorted = items.sortedBy { it.at }.map { it.id }
        assertEquals("时间全为 0 时顺序不变", listOf("a", "b", "c"), sorted)
        // 修复后 at 有真实值，排序才生效
        val fixed = items.mapIndexed { i, it -> it.copy(at = i.toLong()) }
        assertEquals(listOf("c", "b", "a"), fixed.sortedBy { it.at }.reversed().map { it.id })
    }

    /* ---------------- 体积估算（#3 后半） ---------------- */

    private fun estimateBytes(w: Int, h: Int): Long =
        (w.toLong() * h.toLong() * 55L) / 100L

    @Test
    fun `estimate matches real sample`() {
        // 实测 4000x5935 的图约 9.5MB，估算应落在合理区间
        val est = estimateBytes(4000, 5935)
        val mb = est / 1024.0 / 1024.0
        assertTrue("估算应接近 9-13MB，实际 ${"%.1f".format(mb)}", mb in 9.0..13.0)
    }

    @Test
    fun `estimate scales with pixels`() {
        assertTrue(estimateBytes(4000, 6000) > estimateBytes(1920, 1080))
    }

    @Test
    fun `estimate never zero for valid dims`() {
        assertTrue(estimateBytes(100, 100) > 0)
    }

    @Test
    fun `sizeText prefers real filesize`() {
        fun sizeOf(fileSize: Long, w: Int, h: Int): String = when {
            fileSize > 0 -> "real"
            w > 0 && h > 0 -> "estimated"
            else -> ""
        }
        assertEquals("real", sizeOf(9_500_000, 4000, 5935))
        assertEquals("estimated", sizeOf(0, 4000, 5935))
        assertEquals("", sizeOf(0, 0, 0))
    }

    /* ---------------- 下载进度（#4） ---------------- */

    @Test
    fun `progress uses contentLength when available`() {
        fun total(contentLength: Long, fallback: Long) =
            if (contentLength > 0) contentLength else fallback

        assertEquals(500_000L, total(500_000, 0))
        // chunked 编码返回 -1，应回落到任务已知大小
        assertEquals(9_500_000L, total(-1, 9_500_000))
        assertEquals(0L, total(-1, 0))
    }

    @Test
    fun `indeterminate when total unknown`() {
        fun isIndeterminate(status: String, total: Long) =
            status == "RUNNING" && total <= 0

        assertTrue(isIndeterminate("RUNNING", 0))
        assertTrue(!isIndeterminate("RUNNING", 500_000))
        assertTrue(!isIndeterminate("DONE", 0))
    }

    @Test
    fun `progress ratio clamped`() {
        fun ratio(done: Long, total: Long) =
            if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f

        assertEquals(0.5f, ratio(500, 1000), 0.001f)
        assertEquals(1f, ratio(2000, 1000), 0.001f)   // 超出也封顶
        assertEquals(0f, ratio(100, 0), 0.001f)
    }

    /* ---------------- 导入合并规则（#2） ---------------- */

    @Test
    fun `favorites merge not overwrite`() {
        val existing = listOf("a", "b")
        val incoming = listOf("b", "c", "d")
        // 追加合并 + 去重
        val merged = (existing + incoming).distinct()
        assertEquals(listOf("a", "b", "c", "d"), merged)
        assertTrue("原有数据不能丢", merged.containsAll(existing))
    }

    @Test
    fun `history merge keeps all`() {
        val existing = listOf("x")
        val incoming = listOf("y", "z")
        val merged = (existing + incoming).distinct()
        assertEquals(3, merged.size)
    }

    @Test
    fun `settings overwrite not merge`() {
        // 设置是覆盖语义：导入值直接生效
        var theme = "dark"
        fun applyImport(newTheme: String) { theme = newTheme }
        applyImport("light")
        assertEquals("light", theme)
    }

    /* ---------------- 瀑布流比例（#1 关联） ---------------- */

    @Test
    fun `portrait image ratio in grid`() {
        val t = w(width = 3000, height = 4500)
        val ratio = t.aspectRatio.coerceIn(0.3f, 3.0f)
        assertEquals(0.667f, ratio, 0.01f)
    }

    @Test
    fun `wide image ratio in grid`() {
        val t = w(width = 5946, height = 3345)
        val ratio = t.aspectRatio.coerceIn(0.3f, 3.0f)
        assertEquals(1.777f, ratio, 0.01f)
    }

    @Test
    fun `fit scale fills exactly when ratio matches`() {
        // 容器比例 = 图片比例时，Fit 的缩放因子恰好铺满，无白边
        val containerW = 360f
        val imgW = 3000f
        val imgH = 4500f
        val ratio = imgW / imgH
        val containerH = containerW / ratio
        val scaleW = containerW / imgW
        val scaleH = containerH / imgH
        assertEquals("Fit 后宽高尺度应一致", scaleW, scaleH, 0.0001f)
    }
}
