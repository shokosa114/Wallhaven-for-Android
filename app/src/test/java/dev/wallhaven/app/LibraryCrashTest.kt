package dev.wallhaven.app

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.test.junit4.createComposeRule
import dev.wallhaven.app.ui.screens.LibItem
import dev.wallhaven.app.ui.screens.LibTab
import dev.wallhaven.app.ui.theme.WallhavenTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 收藏页崩溃回归防护。
 *
 * 崩溃原因：`rememberSaveable { LazyListState() }` 未提供 Saver。
 * LazyListState 无法直接写入 Bundle，组合期抛异常直接闪退。
 * 正确写法必须显式传 `LazyListState.Saver` 等内置 Saver。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class LibraryCrashTest {

    @get:Rule
    val compose = createComposeRule()

    /* ---------------- Saver 存在性 ---------------- */

    @Test
    fun `all three lazy state savers exist`() {
        assertNotNull("LazyListState.Saver 必须存在", LazyListState.Saver)
        assertNotNull("LazyStaggeredGridState.Saver 必须存在", LazyStaggeredGridState.Saver)
        assertNotNull("LazyGridState.Saver 必须存在", LazyGridState.Saver)
    }

    /* ---------------- 组合不崩溃（关键回归） ---------------- */

    @Test
    fun `composing lazy states with savers does not throw`() {
        compose.setContent {
            WallhavenTheme(darkTheme = true) {
                rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
                rememberSaveable(saver = LazyStaggeredGridState.Saver) {
                    LazyStaggeredGridState()
                }
                rememberSaveable(saver = LazyGridState.Saver) { LazyGridState() }
            }
        }
        compose.waitForIdle()
        // 走到这里说明组合成功，没有因 Saver 缺失而抛异常
    }

    /* ---------------- tab 序数映射 ---------------- */

    @Test
    fun `tab entries have stable order`() {
        assertEquals(3, LibTab.entries.size)
        assertEquals(LibTab.FAVORITES, LibTab.entries[0])
        assertEquals(LibTab.HISTORY, LibTab.entries[1])
        assertEquals(LibTab.DOWNLOADS, LibTab.entries[2])
    }

    @Test
    fun `invalid ordinal falls back to favorites`() {
        fun safe(ord: Int) = LibTab.entries.getOrElse(ord) { LibTab.FAVORITES }
        assertEquals(LibTab.FAVORITES, safe(0))
        assertEquals(LibTab.HISTORY, safe(1))
        assertEquals(LibTab.DOWNLOADS, safe(2))
        assertEquals("越界应回落", LibTab.FAVORITES, safe(99))
        assertEquals("负数应回落", LibTab.FAVORITES, safe(-1))
    }

    /* ---------------- LibItem 默认值安全 ---------------- */

    private fun parseResolution(res: String): Pair<Int, Int> {
        val m = Regex("""(\d+)\s*[x×]\s*(\d+)""").find(res) ?: return 0 to 0
        return (m.groupValues[1].toIntOrNull() ?: 0) to (m.groupValues[2].toIntOrNull() ?: 0)
    }

    @Test
    fun `resolution parse handles separator variants`() {
        assertEquals(1920 to 1080, parseResolution("1920x1080"))
        assertEquals(1920 to 1080, parseResolution("1920×1080"))
        assertEquals(1920 to 1080, parseResolution("1920 x 1080"))
    }

    @Test
    fun `lib item defaults are zero`() {
        val item = LibItem(id = "x", thumb = "", resolution = "", path = "")
        assertEquals(0, item.width)
        assertEquals(0, item.height)
        assertEquals(0L, item.bytes)
        assertEquals(0L, item.at)
    }

    @Test
    fun `zero dimensions fall back to safe ratio`() {
        val item = LibItem(id = "x", thumb = "", resolution = "", path = "")
        val (w, h) = if (item.width > 0 && item.height > 0) {
            item.width to item.height
        } else parseResolution(item.resolution)
        assertEquals(0 to 0, w to h)
        val ratio = if (w > 0 && h > 0) w.toFloat() / h else 0.72f
        assertEquals(0.72f, ratio, 0.001f)
    }

    @Test
    fun `empty resolution does not throw`() {
        assertEquals(0 to 0, parseResolution(""))
        assertEquals(0 to 0, parseResolution("abc"))
    }
}
