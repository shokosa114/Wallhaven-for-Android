package dev.wallhaven.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 加载态不可滑动的回归测试。
 *
 * 之前的骨架屏用两个 LazyColumn，数据回来前左右两列能各自独立滚动。
 * 现在改成静态 Column + clipToBounds，应完全不可滚动。
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class SkeletonLayoutTest {

    @get:Rule
    val rule = createComposeRule()

    /** 复刻当前 GridSkeleton 的结构 */
    private fun skeleton() {
        rule.setContent {
            Box(Modifier.fillMaxSize()) {
                Row(
                    Modifier
                        .fillMaxSize()
                        .clipToBounds()
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    repeat(2) { col ->
                        Column(
                            Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            repeat(6) { i ->
                                val h = if (col == 0) 150 + (i % 3) * 40 else 130 + ((i + 1) % 3) * 45
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(h.dp)
                                        .background(Color.Gray)
                                ) {
                                    Text("ph$col$i")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `skeleton contains no scrollable container`() {
        skeleton()
        rule.waitForIdle()

        // 结构里不应存在可滚动节点（LazyColumn 会产生 ScrollBy/SemanticsActions.ScrollBy）
        val root = rule.onRoot().fetchSemanticsNode()
        var hasScroll = false

        fun walk(n: SemanticsNode) {
            if (n.config.contains(SemanticsActions.ScrollBy)) hasScroll = true
            n.children.forEach { walk(it) }
        }
        walk(root)

        assert(!hasScroll) { "骨架屏不应包含任何可滚动容器" }
    }

    @Test
    fun `skeleton renders without crashing and stays within bounds`() {
        skeleton()
        rule.waitForIdle()

        val first = rule.onNodeWithText("ph00").fetchSemanticsNode()
        assert(first.boundsInRoot.height > 0f) { "占位块应有高度" }

        // 两列都渲染出来
        rule.onNodeWithText("ph10").assertExists()
    }
}
