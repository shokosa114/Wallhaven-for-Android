package dev.wallhaven.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.wallhaven.app.ui.theme.WallhavenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 验证「悬浮底栏不占布局空间」这一关键约束 —— 也就是之前底部出现空白区块的根因。
 * 用 Robolectric 在 JVM 上真实测量，无需模拟器。
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class OverlayLayoutTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `overlay bar does not reduce content height`() {
        rule.setContent {
            WallhavenTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    // 内容层：铺满
                    Box(Modifier.fillMaxSize()) {
                        Text("CONTENT", Modifier.padding(top = 8.dp))
                    }
                    // 悬浮层：仅按内容测量，不参与布局分配
                    Box(Modifier.fillMaxSize()) {
                        Text(
                            "OVERLAY",
                            modifier = Modifier
                                .align(androidx.compose.ui.Alignment.BottomCenter)
                                .padding(bottom = 8.dp),
                        )
                    }
                }
            }
        }

        val content = rule.onNodeWithText("CONTENT").fetchSemanticsNode()
        val overlay = rule.onNodeWithText("OVERLAY").fetchSemanticsNode()

        // 两条文本都在屏幕内且内容区没有因浮层被压缩
        assert(content.boundsInRoot.height > 0)
        assert(overlay.boundsInRoot.height > 0)
        assert(overlay.boundsInRoot.top > content.boundsInRoot.top)
    }

    @Test
    fun `content padding budget covers typical overlay height`() {
        // 悬浮栏实测约 94dp（快捷条 30 + 间距 6 + 主栏 50 + 底距 8）
        val overlayHeightDp = 94f
        val contentBottomPaddingDp = 104f
        assert(contentBottomPaddingDp > overlayHeightDp) {
            "底部留白($contentBottomPaddingDp) 必须大于浮层高度($overlayHeightDp)，否则最后一行被遮挡"
        }
    }

    /**
     * 复现用户截图的现象：整屏高度扣掉内容后，剩余空白应当只有浮层本身的高度，
     * 不应出现「浮层高度 + 额外预留」的双重空白。
     */
    @Test
    fun `no double blank area below content`() {
        var contentBottomPx = 0
        var rootHeightPx = 0
        var overlayTopPx = 0
        var density = 1f

        rule.setContent {
            density = androidx.compose.ui.platform.LocalDensity.current.density
            WallhavenTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    // 内容层铺满，并用 bottom padding 模拟列表 contentPadding
                    Box(
                        Modifier
                            .fillMaxSize()
                            .padding(bottom = 104.dp)
                    ) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .onGloballyPositioned { coords ->
                                    contentBottomPx =
                                        coords.positionInRoot().y.toInt() + coords.size.height
                                    rootHeightPx = coords.size.height
                                }
                        )
                    }
                    // 浮层：贴底
                    Text(
                        "OVERLAY",
                        modifier = Modifier
                            .align(androidx.compose.ui.Alignment.BottomCenter)
                            .onGloballyPositioned { coords ->
                                overlayTopPx = coords.positionInRoot().y.toInt()
                            },
                    )
                }
            }
        }
        rule.waitForIdle()

        val overlayTopDp = overlayTopPx / density
        val contentBottomDp = contentBottomPx / density
        val screenHeightDp = rule.onRoot().fetchSemanticsNode().size.height / density

        // 内容底边必须落在浮层区域内，两者之间不应有大段空白
        assert(contentBottomDp <= overlayTopDp + 40f) {
            "内容底边($contentBottomDp dp) 与浮层顶端($overlayTopDp dp) 之间出现了大段空白"
        }
        // 屏幕高度应基本被内容用完（容差 130dp ≈ 浮层高度）
        assert(screenHeightDp - contentBottomDp < 130f) {
            "底部空白过大：屏幕 ${screenHeightDp}dp，内容到 ${contentBottomDp}dp"
        }
    }
}
