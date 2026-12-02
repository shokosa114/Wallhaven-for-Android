package dev.wallhaven.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 版本检查：对比 GitHub Releases 最新 tag 与本地版本。
 *
 * 只在用户主动点击时请求，不做后台轮询。
 */
object UpdateChecker {

    /** 仓库地址（与设置页「GitHub 仓库」按钮一致） */
    const val REPO_URL = "https://github.com/shokosa114/Wallhaven-for-Android"

    private const val API = "https://api.github.com/repos/shokosa114/Wallhaven-for-Android/releases/latest"

    private val json = Json { ignoreUnknownKeys = true }

    /** GitHub Release 响应里用到的字段 */
    @Serializable
    data class Release(
        @SerialName("tag_name") val tagName: String = "",
        val name: String = "",
        val body: String = "",
        @SerialName("html_url") val htmlUrl: String = "",
        @SerialName("published_at") val publishedAt: String = "",
    )

    /** 检查结果 */
    sealed interface Result {
        /** 已是最新 */
        data class UpToDate(val current: String) : Result

        /** 发现新版本 */
        data class Newer(
            val current: String,
            val latest: String,
            val notes: String,
            val url: String,
        ) : Result

        /** 失败（网络 / 接口 / 解析） */
        data class Failed(val message: String) : Result
    }

    /**
     * 查询最新版本。
     *
     * @param current 本地版本名，如 "1.0"
     */
    suspend fun check(current: String): Result = withContext(Dispatchers.IO) {
        try {
            val client = okhttp3.OkHttpClient.Builder()
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(12, TimeUnit.SECONDS)
                .build()

            val req = okhttp3.Request.Builder()
                .url(API)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Wallhaven-Android/${current}")
                .build()

            client.newCall(req).execute().use { resp ->
                when {
                    resp.code == 404 ->
                        return@withContext Result.Failed("仓库还没有发布版本")
                    resp.code == 403 ->
                        return@withContext Result.Failed("请求过于频繁，请稍后再试")
                    !resp.isSuccessful ->
                        return@withContext Result.Failed("服务器返回 ${resp.code}")
                }
                val text = resp.body?.string().orEmpty()
                if (text.isBlank()) return@withContext Result.Failed("响应为空")

                val rel = json.decodeFromString(Release.serializer(), text)
                val latest = rel.tagName.removePrefix("v").removePrefix("V").trim()
                if (latest.isBlank()) return@withContext Result.Failed("无法解析版本号")

                if (isNewer(latest, current)) {
                    Result.Newer(
                        current = current,
                        latest = latest,
                        notes = rel.body.ifBlank { rel.name },
                        url = rel.htmlUrl.ifBlank { "$REPO_URL/releases" },
                    )
                } else {
                    Result.UpToDate(current)
                }
            }
        } catch (e: IOException) {
            // 网络不可达、超时、DNS 失败等
            Result.Failed("网络连接失败，请检查网络后重试")
        } catch (e: kotlinx.serialization.SerializationException) {
            // JSON 结构与预期不符（字段缺失、类型不符、被混淆改名等）
            Result.Failed("版本信息解析失败，请稍后重试")
        } catch (e: Exception) {
            // 其他异常兜底，保留类型名便于排查
            val detail = e::class.simpleName ?: "Unknown"
            Result.Failed("检查更新失败（$detail）")
        }
    }

    /**
     * 版本比较：latest 是否比 current 新。
     *
     * 逐段比较数字（1.2.10 > 1.2.9）；非数字段按字符串比。
     * 任一段缺失视为 0，避免 "1.0" 与 "1.0.1" 比较时崩溃。
     */
    fun isNewer(latest: String, current: String): Boolean {
        val a = latest.split(".", "-", "+").map { it.trim() }
        val b = current.split(".", "-", "+").map { it.trim() }
        val n = maxOf(a.size, b.size)
        for (i in 0 until n) {
            val x = a.getOrNull(i)?.toIntOrNull()
            val y = b.getOrNull(i)?.toIntOrNull()
            if (x != null && y != null) {
                if (x != y) return x > y
            } else {
                val sx = a.getOrNull(i) ?: "0"
                val sy = b.getOrNull(i) ?: "0"
                val cmp = sx.compareTo(sy)
                if (cmp != 0) return cmp > 0
            }
        }
        return false
    }
}
