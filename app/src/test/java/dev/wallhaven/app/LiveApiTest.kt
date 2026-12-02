package dev.wallhaven.app

import dev.wallhaven.app.data.Mirror
import dev.wallhaven.app.data.SearchResponse
import dev.wallhaven.app.data.normalizeCdnUrl
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

/**
 * 集成测试：真实请求上游 API，验证 App 走的完整链路。
 * 网络不可用或限流时自动跳过（assume），不会造成误报失败。
 */
class LiveApiTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val base = "https://${Mirror.PRIMARY}"

    private fun get(url: String): String? = try {
        val req = Request.Builder().url(url)
            .header("User-Agent", "Wallhaven-Android-Test/1.0")
            .build()
        client.newCall(req).execute().use { r ->
            if (r.isSuccessful) r.body?.string() else null
        }
    } catch (e: Exception) {
        null
    }

    @Test
    fun `live search returns parseable wallpapers`() {
        val body = get("$base/api/v1/search?categories=110&purity=100&sorting=date_added&order=desc&page=1")
        assumeTrue("上游不可达或限流，跳过", body != null)

        val r = json.decodeFromString<SearchResponse>(body!!.normalizeCdnUrl())
        assertTrue("应有结果", r.data.isNotEmpty())
        assertTrue("总数应为正", r.meta.total > 0)
        assertEquals(1, r.meta.currentPage)

        r.data.forEach { w ->
            assertTrue("id 不应为空", w.id.isNotBlank())
            assertTrue("应有缩略图", w.bestThumb.isNotBlank())
            assertTrue("应有原图地址", w.path.isNotBlank())
            // 若启用镜像，URL 里不应残留 .cc 域名
            if (Mirror.useMirror) {
                assertTrue("URL 未改写: ${w.path}", !w.path.contains("wallhaven.cc"))
            }
            assertTrue("分辨率格式异常: ${w.resolution}", w.width > 0 && w.height > 0)
        }
        println("live search: ${r.data.size} items, total=${r.meta.total}, first=${r.data[0].id} ${r.data[0].resolution}")
    }

    @Test
    fun `live toplist respects time range`() {
        val body = get("$base/api/v1/search?categories=110&purity=100&sorting=toplist&order=desc&topRange=1w&page=1")
        assumeTrue(body != null)
        val r = json.decodeFromString<SearchResponse>(body!!.normalizeCdnUrl())
        assertTrue("排行榜应有结果", r.data.isNotEmpty())
        println("toplist 1w: total=${r.meta.total}")
    }

    @Test
    fun `live detail has full tags and uploader`() {
        val body = get("$base/api/v1/w/3qgep6")
        assumeTrue(body != null)
        val d = json.decodeFromString<dev.wallhaven.app.data.DetailResponse>(body!!.normalizeCdnUrl())
        assertTrue("应有标签", d.data.tags.isNotEmpty())
        assertTrue("应有上传者", d.data.uploader != null)
        assertTrue("应有颜色", d.data.colors.isNotEmpty())
        println("detail: ${d.data.id} tags=${d.data.tags.size} colors=${d.data.colors.size} uploader=${d.data.uploader?.username}")
    }

    @Test
    fun `live image url is fetchable after rewrite`() {
        val body = get("$base/api/v1/search?categories=110&purity=100&page=1")
        assumeTrue(body != null)
        val r = json.decodeFromString<SearchResponse>(body!!.normalizeCdnUrl())
        val thumb = r.data.first().bestThumb
        // 缩略图 URL 可能是 th.wallhaven.cc，由 MirrorInterceptor 在请求层改写为镜像

        val imgReq = Request.Builder().url(thumb)
            .header("User-Agent", "Wallhaven-Android-Test/1.0")
            .build()
        // 用带 MirrorInterceptor 的图片客户端，否则官方域名在本网络不可达
        dev.wallhaven.app.data.Http.images.newCall(imgReq).execute().use { resp ->
            assertTrue("图片应可下载，实际 HTTP ${resp.code}", resp.isSuccessful)
            val bytes = resp.body?.bytes()
            assertTrue("图片应有内容", (bytes?.size ?: 0) > 1000)
            println("image: ${bytes!!.size} bytes, type=${resp.header("Content-Type")}")
        }
    }

    @Test
    fun `live tag endpoint works`() {
        val body = get("$base/api/v1/tag/716")
        assumeTrue(body != null)
        val t = json.decodeFromString<dev.wallhaven.app.data.TagResponse>(body!!.normalizeCdnUrl())
        assertEquals(716L, t.data.id)
        assertEquals("summer", t.data.name)
        println("tag: ${t.data.name} / ${t.data.category}")
    }

    @Test
    fun `like query falls back because upstream forbids it`() {
        // 上游 like: 需要登录态；App 在 Repo.search 层拦截它，改走相似算法。
        // 这里只验证上游确实是 403，从而确认降级路径是必要的。
        val raw = try {
            val req = Request.Builder()
                .url("$base/api/v1/search?q=like:3qgep6&page=1")
                .header("User-Agent", "Wallhaven-Android-Test/1.0")
                .build()
            client.newCall(req).execute().use { it.code }
        } catch (e: Exception) {
            -1
        }
        assumeTrue("网络不可用", raw != -1)
        println("upstream like: query -> HTTP $raw")
        assertTrue("预期上游拒绝或限流，实际 $raw", raw == 403 || raw == 429)
    }
}
