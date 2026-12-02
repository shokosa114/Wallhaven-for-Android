package dev.wallhaven.app.data

import android.content.Context
import android.content.Intent

/**
 * 口令分享。
 *
 * 格式：`#WH<6-8位id>#`
 * 例：#WH7jmkj3#
 *
 * 选这个格式的原因：
 *   · 短，便于微信/QQ 直接发送，不会被识别成链接而折叠
 *   · 带明确前后缀，从任意聊天记录里复制整段文本都能稳定提取
 *   · 不含域名，避免被平台判定为外链拦截
 */
object ShareCode {

    private val PATTERN = Regex("""#WH([a-z0-9]{6,8})#""", RegexOption.IGNORE_CASE)

    /** 生成口令 */
    fun encode(id: String): String = "#WH$id#"

    /**
     * 从任意文本中提取壁纸 id。
     * 兼容用户复制时带上的前后文、空格、大小写变化。
     */
    fun decode(text: String): String? =
        PATTERN.find(text)?.groupValues?.get(1)?.lowercase()

    /** 是否为合法口令（用于判断是否弹窗提示） */
    fun looksLikeCode(text: String): Boolean = decode(text) != null

    /**
     * 从外部 Intent 里取出可能的壁纸 id。
     *
     * 覆盖三种进入方式：
     *   1. 从聊天软件「分享到」→ ACTION_SEND 文本
     *   2. 复制口令后打开 App → ACTION_MAIN，读剪贴板
     *   3. 其他 App 用 VIEW 打开一段文本
     */
    fun fromIntent(ctx: Context, intent: Intent?, clipboard: String? = null): String? {
        intent ?: return clipboard?.let { decode(it) }

        val sent = when (intent.action) {
            Intent.ACTION_SEND ->
                intent.getStringExtra(Intent.EXTRA_TEXT)
            Intent.ACTION_VIEW ->
                intent.dataString
            else -> null
        }

        sent?.let { decode(it) }?.let { return it }
        return clipboard?.let { decode(it) }
    }

    /**
     * 读剪贴板文本。
     *
     * Android 10+ 限制：只有持有窗口焦点的前台应用才能读，
     * 因此调用方必须在 onWindowFocusChanged(true) 之后调用。
     */
    fun readClipboard(ctx: Context): String? {
        return runCatching {
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE)
                as? android.content.ClipboardManager
            val clip = cm?.primaryClip
            if (clip == null || clip.itemCount == 0) null
            else clip.getItemAt(0).coerceToText(ctx)?.toString()
        }.getOrNull()
    }
}
