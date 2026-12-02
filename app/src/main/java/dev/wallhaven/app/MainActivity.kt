package dev.wallhaven.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.wallhaven.app.data.ShareCode
import dev.wallhaven.app.ui.VmFactory
import dev.wallhaven.app.ui.screens.AppRoot
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var factory: VmFactory

    /** 外部传入的搜索词 */
    private var pendingQuery by mutableStateOf<String?>(null)

    /** 待确认的口令分享 id */
    private var pendingShareId by mutableStateOf<String?>(null)

    /** 上次处理过的口令 id */
    private var lastHandledId: String? = null

    /** 上次处理的时间戳（毫秒） */
    private var lastHandledAt: Long = 0L

    /** 去重窗口：10 分钟内同一条口令不再弹窗 */
    private val dedupeWindowMs = 10 * 60 * 1000L

    /** 窗口是否已获得焦点（Android 10+ 读剪贴板的前置条件） */
    private var hasWindowFocus = false

    /** 持久化状态是否已恢复，未恢复前不检查剪贴板 */
    private var stateRestored = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        factory = VmFactory(application as WallhavenApp)

        // 先恢复去重状态，恢复完成后才允许检查剪贴板。
        // 早期在恢复前就检查，导致 lastHandledId 还是 null，
        // 旧口令被当成新口令弹窗（即使剪贴板已经清空也会读到上一次的缓存值）。
        lifecycleScope.launch {
            val saved = prefs().getLastShareCode()
            if (saved != null) {
                lastHandledId = saved.first
                lastHandledAt = saved.second
            }
            stateRestored = true
            if (hasWindowFocus) checkClipboardForCode()
        }

        // Intent 是显式传入的，不依赖剪贴板，可以立即处理
        handleIntent(intent)

        setContent {
            val settingsVm: dev.wallhaven.app.ui.SettingsViewModel =
                viewModel(factory = factory)
            val theme by settingsVm.theme.collectAsStateWithLifecycle(initialValue = "dark")

            AppRoot(
                factory = factory,
                themePref = theme,
                pendingQuery = pendingQuery,
                onQueryConsumed = { pendingQuery = null },
                pendingShareId = pendingShareId,
                onShareConsumed = {
                    val handled = pendingShareId
                    pendingShareId = null
                    if (handled != null) {
                        lastHandledId = handled
                        lastHandledAt = System.currentTimeMillis()
                        lifecycleScope.launch { prefs().setLastShareCode(handled) }
                    }
                },
            )
        }
    }

    /**
     * 窗口获得焦点后才能读剪贴板。
     *
     * Android 10+ 对剪贴板做了隐私限制：只有当前获得焦点的前台应用
     * 才能读取内容，否则返回空。
     */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        hasWindowFocus = hasFocus
        if (hasFocus) checkClipboardForCode()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
        if (hasWindowFocus) checkClipboardForCode()
    }

    /** 接收外部文本：口令分享或链接 */
    private fun handleIntent(intent: Intent?) {
        // 1. 优先识别口令（分享到 / VIEW）
        val fromIntent = ShareCode.fromIntent(this, intent)
        if (fromIntent != null) {
            offerShare(fromIntent)
            return
        }

        // 2. 兼容旧的文本分享 / 链接
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
            if (!text.isNullOrBlank()) {
                val idMatch = Regex("/w/([a-z0-9]{6,8})").find(text)
                pendingQuery = if (idMatch != null) "id:${idMatch.groupValues[1]}" else text
            }
        }
    }

    /**
     * 检查剪贴板里是否有口令。
     *
     * 必须在两件事之后才能执行：
     *   1. 持久化状态已恢复（否则去重失效）
     *   2. 窗口已获得焦点（否则读不到内容）
     */
    private fun checkClipboardForCode() {
        if (!stateRestored) return          // 状态未恢复，先不判断
        if (pendingShareId != null) return  // 已有待处理的，不覆盖

        val text = ShareCode.readClipboard(this) ?: return
        val id = ShareCode.decode(text) ?: return
        offerShare(id)
    }

    /**
     * 提议一个口令，按 10 分钟窗口去重。
     *
     * 同一条口令在窗口期内不重复弹窗；超过窗口期可以再次触发，
     * 这样用户想重新打开同一张图时不会被永久拦住。
     */
    private fun offerShare(id: String) {
        val now = System.currentTimeMillis()
        val withinWindow = id == lastHandledId && (now - lastHandledAt) < dedupeWindowMs
        if (withinWindow) return
        pendingShareId = id
    }

    private fun prefs() = (application as WallhavenApp).prefs
}
