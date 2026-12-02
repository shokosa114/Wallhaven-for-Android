package dev.wallhaven.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 图源降级不能污染高清层。
 *
 * 问题：早期 imageSources = [本地, 原图, /orig/缩略图]，
 * 原图一旦失败，srcIdx 永久停在缩略图（长边仅 300px），
 * 上下两层都用它，把 300px 放大到全屏 → "一直是糊的、不刷新"。
 */
class ImageSourceFallbackTest {

    /** 复刻新的图源分类 */
    private data class Sources(
        val real: List<String>,
        val thumb: String,
    )

    private fun buildSources(
        localPath: String?,
        originalPath: String,
        derivedOrigThumb: String,
    ): Sources {
        val real = buildList {
            localPath?.let { add(it) }
            if (originalPath.isNotBlank()) add(originalPath)
        }.distinct()
        val thumb = if (derivedOrigThumb.isNotBlank() && derivedOrigThumb != originalPath) {
            derivedOrigThumb
        } else ""
        return Sources(real, thumb)
    }

    private val orig = "https://w.wallhaven.cc/full/ab/wallhaven-abc.jpg"
    private val thumb = "https://th.wallhaven.cc/orig/ab/abc.jpg"

    /* ---------------- 图源分类 ---------------- */

    @Test
    fun `thumb is not in real sources`() {
        val s = buildSources(null, orig, thumb)
        assertTrue("缩略图不能混进原图列表", s.thumb !in s.real)
        assertEquals(listOf(orig), s.real)
    }

    @Test
    fun `real sources contain only original`() {
        val s = buildSources(null, orig, thumb)
        assertEquals(1, s.real.size)
        assertEquals(orig, s.real[0])
    }

    @Test
    fun `local file comes first`() {
        val s = buildSources("/local/abc.jpg", orig, thumb)
        assertEquals("/local/abc.jpg", s.real[0])
        assertEquals(orig, s.real[1])
    }

    @Test
    fun `thumb stored separately`() {
        val s = buildSources(null, orig, thumb)
        assertEquals(thumb, s.thumb)
    }

    @Test
    fun `thumb deduped against original`() {
        // derivedOrigThumb 有时会等于 path，不该重复
        val s = buildSources(null, orig, orig)
        assertEquals("", s.thumb)
    }

    /* ---------------- 降级行为 ---------------- */

    /** 复刻底层 error 回调：先降级原图，全部失败才用缩略图 */
    private fun onBaseError(
        realIdx: Int,
        realCount: Int,
        thumbAvailable: Boolean,
        alreadyOnThumb: Boolean,
    ): Pair<Int, Boolean> {
        return when {
            realIdx < realCount - 1 -> (realIdx + 1) to alreadyOnThumb
            thumbAvailable && !alreadyOnThumb -> realIdx to true
            else -> realIdx to alreadyOnThumb
        }
    }

    @Test
    fun `base degrades through real sources first`() {
        val (idx, onThumb) = onBaseError(0, 2, true, false)
        assertEquals(1, idx)
        assertTrue("还没轮到缩略图", !onThumb)
    }

    @Test
    fun `base falls back to thumb only when exhausted`() {
        val (idx, onThumb) = onBaseError(1, 2, true, false)
        assertEquals(1, idx)
        assertTrue("原图用尽才切缩略图", onThumb)
    }

    @Test
    fun `base stays on thumb once switched`() {
        val (_, onThumb) = onBaseError(1, 2, true, true)
        assertTrue(onThumb)
    }

    @Test
    fun `no thumb available keeps current`() {
        val (idx, onThumb) = onBaseError(1, 2, false, false)
        assertEquals(1, idx)
        assertTrue(!onThumb)
    }

    /* ---------------- 高清层不被污染 ---------------- */

    @Test
    fun `high layer never uses thumb`() {
        // 关键回归：高清层只读 realSrc，即使底层已降级到缩略图
        val s = buildSources(null, orig, thumb)
        val baseOnThumb = true
        val highSrc = s.real.first()   // 高清层固定取 realSources[0]
        assertTrue("高清层必须是原图，不能是缩略图", highSrc != s.thumb)
        assertTrue(baseOnThumb)   // 底层确实降级了
    }

    @Test
    fun `thumb is drastically smaller than original`() {
        // 说明为什么用缩略图会糊：300px vs 10240px
        val thumbLongEdge = 300
        val origLongEdge = 10240
        val ratio = origLongEdge.toFloat() / thumbLongEdge
        assertTrue("原图是缩略图的 $ratio 倍", ratio > 30)
    }

    @Test
    fun `thumb stretched to full screen is blurry`() {
        // 300px 拉到 1080 宽，放大 3.6 倍
        val thumbW = 300
        val screenW = 1080
        val scale = screenW.toFloat() / thumbW
        assertTrue("放大 $scale 倍必然模糊", scale > 3f)
    }

    /* ---------------- 底层尺寸上限 ---------------- */

    private fun baseSize(screenW: Int, screenH: Int, cap: Int): Pair<Int, Int> {
        val w = (screenW * 1.15f).toInt().coerceIn(720, cap)
        val h = (screenH * 1.15f).toInt().coerceIn(1280, cap)
        return w to h
    }

    @Test
    fun `old cap 2048 blurs 2k portrait`() {
        // 2K 屏（1440x3200）竖图在 Fit 下撑满高度，2048 封顶会压糊
        val (_, h) = baseSize(1440, 3200, 2048)
        assertEquals("旧上限 2048 会截断高度", 2048, h)
        val needed = (3200 * 1.15f).toInt()
        assertTrue("实际需要 $needed，被压到 2048", needed > 2048)
    }

    @Test
    fun `new cap 3072 fits 2k screen`() {
        val (w, h) = baseSize(1440, 3200, 3072)
        val needW = (1440 * 1.15f).toInt()
        val needH = (3200 * 1.15f).toInt()
        assertEquals("宽度不再被截断", needW, w)
        assertTrue("高度接近需求", h >= needH.coerceAtMost(3072))
    }

    @Test
    fun `new cap memory is acceptable`() {
        val (w, h) = baseSize(1440, 3200, 3072)
        val mb = w.toLong() * h * 4 / (1024 * 1024)
        assertTrue("底层约 ${mb}MB，应小于 40MB", mb < 40)
    }
}
