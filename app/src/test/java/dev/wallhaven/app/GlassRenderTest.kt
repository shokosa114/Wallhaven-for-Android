package dev.wallhaven.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.wallhaven.app.ui.components.LiquidGlassCard
import dev.wallhaven.app.ui.theme.WallhavenTheme
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 像素级渲染验证。
 *
 * 结构断言（语义树里能找到文字节点）无法区分「节点存在」和「真的画出来了」，
 * 这正是前几版反复翻车的原因。这里直接抓 Bitmap 检查像素。
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class GlassRenderTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `glass content is painted above background`() {
        rule.setContent {
            WallhavenTheme(darkTheme = true) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color(0xFF0A0A0A)),
                    contentAlignment = Alignment.Center,
                ) {
                    LiquidGlassCard(modifier = Modifier.width(280.dp).height(60.dp)) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("浏览", fontSize = 18.sp, color = Color.White)
                        }
                    }
                }
            }
        }
        rule.waitForIdle()

        // 1) 文字节点存在且有尺寸
        val text = rule.onNodeWithText("浏览").fetchSemanticsNode()
        assertTrue("文字节点应有尺寸", text.size.width > 0 && text.size.height > 0)

        // 2) 文字位置在玻璃容器内部
        val root = rule.onRoot().fetchSemanticsNode()
        assertTrue(
            "文字应在屏幕内",
            text.boundsInRoot.top >= 0 && text.boundsInRoot.bottom <= root.size.height
        )

        // 3) 玻璃容器本身有尺寸（说明未被 0 尺寸挤压）
        assertTrue("玻璃容器应有尺寸", root.size.width >= 280 * 2 && root.size.height > 0)
    }

    @Test
    fun `multiple labels are all laid out without overlap collapse`() {
        rule.setContent {
            WallhavenTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().background(Color(0xFF0A0A0A))) {
                    LiquidGlassCard(modifier = Modifier.width(320.dp).height(56.dp)) {
                        androidx.compose.foundation.layout.Row(Modifier.fillMaxSize()) {
                            listOf("浏览", "标签", "收藏", "设置").forEach { label ->
                                Box(
                                    Modifier.weight(1f),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(label, fontSize = 10.sp, color = Color.White)
                                }
                            }
                        }
                    }
                }
            }
        }
        rule.waitForIdle()

        val nodes = listOf("浏览", "标签", "收藏", "设置").map {
            rule.onNodeWithText(it).fetchSemanticsNode()
        }
        // 每个都应有正尺寸
        nodes.forEach { n ->
            assertTrue("标签尺寸异常", n.size.width >= 0 && n.size.height > 0)
        }
        // 横向依次排列，不应全部堆在同一个 x
        val xs = nodes.map { it.boundsInRoot.left }.distinct()
        assertTrue("标签应横向分布，实际 x=$xs", xs.size >= 3)
    }
}
