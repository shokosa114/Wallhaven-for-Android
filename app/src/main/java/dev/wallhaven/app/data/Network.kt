package dev.wallhaven.app.data

import kotlinx.coroutines.delay
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/* ===================================================================
   镜像域名拦截器
   上游 JSON 里给的是 wallhaven.cc 的 CDN 地址，但部分网络只有
   wallhaven.clbug.com 镜像可达。这里在 OkHttp 层统一改 host，
   比在 JSON 字符串上做替换干净得多。
   =================================================================== */

object Mirror {
    const val PRIMARY = "wallhaven.clbug.com"
    const val ORIGIN = "wallhaven.cc"

    /** 可选数据源。仅 clbug 提供完整 /api/v1 接口，其余为尽力尝试。 */
    data class Source(val host: String, val label: String, val hasApi: Boolean)

    val SOURCES = listOf(
        Source("wallhaven.clbug.com", "镜像源，官方不可达时使用", true),
        Source("wallhaven.cc", "官方源，可能需要魔法", true),
    )

    @Volatile
    var useMirror: Boolean = true

    /** 当前选中的数据源 host */
    @Volatile
    var activeHost: String = PRIMARY

    fun rewrite(url: HttpUrl): HttpUrl {
        if (!useMirror) return url
        // 兜底：activeHost 为空或仍是官方源时，强制走镜像，
        // 否则图片会全部超时（官方域名在本网络不可达）
        val target = activeHost.ifBlank { PRIMARY }
        val host = url.host
        if (host == ORIGIN || host.endsWith(".$ORIGIN")) {
            if (target == ORIGIN) return url
            val newHost = host.replace(ORIGIN, target)
            return url.newBuilder().host(newHost).build()
        }
        return url
    }
}

class MirrorInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val req = chain.request()
        val rewritten = Mirror.rewrite(req.url)
        val out = if (rewritten != req.url) {
            req.newBuilder().url(rewritten).build()
        } else req
        return chain.proceed(out)
    }
}

/**
 * 上游返回的 JSON 里可能内嵌绝对 URL，且斜杠常被转义成 `\/`。
 * 这里同时处理普通形态与转义形态。
 */
fun String.normalizeCdnUrl(): String {
    if (!Mirror.useMirror) return this
    var s = this
    // 普通形态
    s = s.replace("://th.${Mirror.ORIGIN}", "://th.${Mirror.activeHost}")
        .replace("://w.${Mirror.ORIGIN}", "://w.${Mirror.activeHost}")
        .replace("://${Mirror.ORIGIN}", "://${Mirror.activeHost}")
    // JSON 转义形态：https:\/\/th.wallhaven.cc
    s = s.replace(":\\/\\/th.${Mirror.ORIGIN}", ":\\/\\/th.${Mirror.activeHost}")
        .replace(":\\/\\/w.${Mirror.ORIGIN}", ":\\/\\/w.${Mirror.activeHost}")
        .replace(":\\/\\/${Mirror.ORIGIN}", ":\\/\\/${Mirror.activeHost}")
    return s
}

/* ===================================================================
   限速拦截器：上游对真实 IP 限流很严（429）。
   串行 + 最小间隔 + 指数退避重试。
   =================================================================== */

class RateLimitInterceptor(
    private val minGapMs: Long = 700,
    private val maxRetries: Int = 4,
) : Interceptor {

    private val lock = Any()
    private var lastAt = 0L

    override fun intercept(chain: Interceptor.Chain): Response {
        val req = chain.request()
        val isImage = req.url.pathSegments.firstOrNull()?.let {
            it == "full" || it == "small" || it == "lg" || it == "orig"
        } ?: false
        if (isImage) return chain.proceed(req)

        var attempt = 0
        var lastErr: IOException? = null
        while (attempt <= maxRetries) {
            try {
                synchronized(lock) {
                    val gap = minGapMs - (System.currentTimeMillis() - lastAt)
                    if (gap > 0) Thread.sleep(gap)
                    lastAt = System.currentTimeMillis()
                }
                val resp = chain.proceed(req)
                if (resp.code == 429 || resp.code == 502 || resp.code == 503 || resp.code == 504) {
                    resp.close()
                    val backoff = minOf(12_000L, 2_200L * (1L shl attempt)) + Random.nextLong(0, 700)
                    Thread.sleep(backoff)
                    attempt++
                    continue
                }
                return resp
            } catch (e: IOException) {
                lastErr = e
                Thread.sleep(900L * (attempt + 1))
                attempt++
            }
        }
        throw lastErr ?: IOException("upstream rate limited")
    }
}

/* ===================================================================
   重试工具：给 suspend 调用用的指数退避
   =================================================================== */

suspend fun <T> retrying(
    tries: Int = 3,
    baseDelay: Long = 600,
    block: suspend () -> T,
): T {
    var last: Throwable? = null
    repeat(tries) { i ->
        try {
            return block()
        } catch (t: Throwable) {
            last = t
            if (i < tries - 1) delay(baseDelay * (i + 1))
        }
    }
    throw last ?: IllegalStateException("retry failed")
}

/* ===================================================================
   OkHttpClient 单例
   =================================================================== */

object Http {
    val api: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .addInterceptor(MirrorInterceptor())
            .addInterceptor(RateLimitInterceptor())
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(40, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    /** 图片通道：高并发、不吃 API 队列的限速 */
    val images: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .addInterceptor(MirrorInterceptor())
            // Coil 内部构造的请求没有 Referer，部分 CDN 会拒绝，这里补上
            .addInterceptor { chain ->
                val req = chain.request()
                if (req.header("Referer") == null) {
                    chain.proceed(
                        req.newBuilder()
                            .header("Referer", "https://${Mirror.activeHost}/")
                            .header("Accept", "image/*,*/*;q=0.8")
                            .build()
                    )
                } else chain.proceed(req)
            }
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    fun jsonGet(url: String, apiKey: String?): Response {
        val b = Request.Builder().url(url)
            .header("User-Agent", UA)
            .header("Accept", "application/json")
        if (!apiKey.isNullOrBlank()) b.header("X-API-Key", apiKey)
        return api.newCall(b.build()).execute()
    }

    fun imageGet(url: String): Response {
        val req = Request.Builder().url(url)
            .header("User-Agent", UA)
            .header("Referer", "https://${Mirror.activeHost}/")
            .header("Accept", "image/*,*/*;q=0.8")
            .build()
        return images.newCall(req).execute()
    }

    const val UA =
        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
}
