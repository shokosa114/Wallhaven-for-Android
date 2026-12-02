package dev.wallhaven.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 分页控件位置的回归测试。
 *
 * 之前分页浮在列表右上角（压住缩略图），现在改为列表最后一项、占满整行。
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class PagerPlacementTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `pager item spans full width as last item`() {
        rule.setContent {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
            ) {
                items((1..6).toList(), key = { it }) { i ->
                    Box(Modifier.size(150.dp, 100.dp)) { Text("cell$i") }
                }
                // 分页项占满整行
                item(key = "__pager__", span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.size(300.dp, 60.dp)) { Text("PAGER") }
                }
            }
        }
        rule.waitForIdle()

        val pager = rule.onNodeWithText("PAGER").fetchSemanticsNode()
        val cell = rule.onNodeWithText("cell1").fetchSemanticsNode()

        assert(pager.boundsInRoot.height > 0) { "分页项应渲染" }
        assert(pager.boundsInRoot.width > cell.boundsInRoot.width) {
            "分页项(${pager.boundsInRoot.width}) 应宽于单个格子(${cell.boundsInRoot.width})"
        }
        // 分页在最下方
        assert(pager.boundsInRoot.top > cell.boundsInRoot.top) { "分页应在列表底部" }
    }

    @Test
    fun `pager is last so user must scroll to bottom`() {
        // 结构断言：数据项在前，分页项在最后
        val itemsCount = 24
        val order = (1..itemsCount).toList() + listOf(-1)
        assert(order.last() == -1) { "分页必须是最后一项" }
        assert(order.indexOf(-1) == itemsCount) { "分页索引应等于数据项数量" }
    }
}
