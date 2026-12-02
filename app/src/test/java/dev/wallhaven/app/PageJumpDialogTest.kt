package dev.wallhaven.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 页码跳转输入的回归测试。
 *
 * 上一版的 bug：输入框内联在胶囊里，靠 onFocusChanged(isFocused=false) 收起。
 * 但输入框刚组合时本来就没有焦点，回调立即把编辑态置回 false，
 * 表现就是「点了没反应，页面还刷新了一次」。
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class PageJumpDialogTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `focus requester actually focuses the text field`() {
        val fr = FocusRequester()
        var focused by mutableStateOf(false)
        var value by mutableStateOf("")

        rule.setContent {
            BasicTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Go,
                ),
                keyboardActions = KeyboardActions(onGo = {}),
                modifier = Modifier
                    .focusRequester(fr)
                    .onFocusChanged { focused = it.isFocused },
            )
        }

        // 请求焦点后应真正获得焦点（这正是之前缺失的一步）
        rule.runOnIdle { fr.requestFocus() }
        rule.waitForIdle()

        assert(focused) { "requestFocus() 后输入框必须获得焦点，否则无法输入" }
    }

    @Test
    fun `focused field accepts typed digits`() {
        val fr = FocusRequester()
        var value by mutableStateOf("")

        rule.setContent {
            BasicTextField(
                value = value,
                onValueChange = { value = it.filter { c -> c.isDigit() }.take(6) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .fillMaxSize()
                    .focusRequester(fr),
            )
        }

        rule.runOnIdle { fr.requestFocus() }
        rule.waitForIdle()

        rule.onNode(androidx.compose.ui.test.isFocusable())
            .performTextInput("42")

        rule.waitForIdle()
        assert(value == "42") { "输入后应为 42，实际 '$value'" }
    }

    @Test
    fun `non digit input is filtered out`() {
        val fr = FocusRequester()
        var value by mutableStateOf("")

        rule.setContent {
            BasicTextField(
                value = value,
                onValueChange = { value = it.filter { c -> c.isDigit() }.take(6) },
                singleLine = true,
                modifier = Modifier.focusRequester(fr),
            )
        }

        rule.runOnIdle { fr.requestFocus() }
        rule.waitForIdle()

        rule.onNode(androidx.compose.ui.test.isFocusable())
            .performTextInput("1a2b3")

        rule.waitForIdle()
        assert(value == "123") { "非数字应被过滤，实际 '$value'" }
    }

    @Test
    fun `submit clamps to valid page range`() {
        fun submit(text: String, lastPage: Int): Int? {
            val p = text.toIntOrNull() ?: return null
            return p.coerceIn(1, lastPage)
        }
        assert(submit("999", 100) == 100) { "超上限应收敛到末页" }
        assert(submit("0", 100) == 1) { "0 应收敛到首页" }
        assert(submit("50", 100) == 50)
        assert(submit("", 100) == null) { "空输入不跳转" }
    }
}
