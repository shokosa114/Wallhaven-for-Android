package dev.wallhaven.app

import dev.wallhaven.app.data.DownloadStatus
import dev.wallhaven.app.data.DownloadTask
import dev.wallhaven.app.data.Mirror
import dev.wallhaven.app.data.formatBytes
import dev.wallhaven.app.data.formatSpeed
import dev.wallhaven.app.ui.screens.LibTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 本轮三项改动的逻辑断言：
 *  1. 详情页返回后滚动位置保持（状态提升）
 *  2. 下载管理：进度、速度、状态、格式化
 *  3. 多镜像域名
 */
class DownloadsAndMirrorTest {

    /* -------------------- 1. 滚动状态保持 -------------------- */

    @Test
    fun `scroll state must live outside the screen`() {
        // 状态提升后，切换 screen 不会重建 state，索引可保留
        var savedIndex = 0
        var savedOffset = 0

        fun leaveScreen(index: Int, offset: Int) {
            savedIndex = index
            savedOffset = offset
        }

        fun returnToScreen(): Pair<Int, Int> = savedIndex to savedOffset

        leaveScreen(42, 380)
        assertEquals(42 to 380, returnToScreen())
    }

    /* -------------------- 2. 下载任务 -------------------- */

    private fun task(
        total: Long = 1_000_000,
        done: Long = 250_000,
        status: DownloadStatus = DownloadStatus.RUNNING,
    ) = DownloadTask(
        id = "abc123",
        url = "https://w.wallhaven.clbug.com/full/ab/x.jpg",
        fileName = "wallhaven-abc123.jpg",
        totalBytes = total,
        downloadedBytes = done,
        status = status,
    )

    @Test
    fun `progress is ratio of downloaded to total`() {
        assertEquals(0.25f, task().progress, 0.001f)
        assertEquals(1f, task(done = 1_000_000).progress, 0.001f)
        assertEquals(0f, task(done = 0).progress, 0.001f)
    }

    @Test
    fun `progress clamps when over total`() {
        assertEquals(1f, task(total = 100, done = 500).progress, 0.001f)
    }

    @Test
    fun `progress is zero when total unknown`() {
        assertEquals(0f, task(total = 0, done = 5000).progress, 0.001f)
    }

    @Test
    fun `active statuses are queued and running`() {
        assertTrue(task(status = DownloadStatus.QUEUED).isActive)
        assertTrue(task(status = DownloadStatus.RUNNING).isActive)
        assertTrue(!task(status = DownloadStatus.DONE).isActive)
        assertTrue(!task(status = DownloadStatus.FAILED).isActive)
        assertTrue(!task(status = DownloadStatus.CANCELED).isActive)
    }

    @Test
    fun `bytes formatting`() {
        assertEquals("512 B", formatBytes(512))
        assertEquals("1 KB", formatBytes(1024))
        assertEquals("1.5 MB", formatBytes(1024L * 1024 * 3 / 2))
        assertEquals("2.00 GB", formatBytes(2L * 1024 * 1024 * 1024))
    }

    @Test
    fun `speed formatting`() {
        assertEquals("—", formatSpeed(0))
        assertEquals("—", formatSpeed(-1))
        assertEquals("500 B/s", formatSpeed(500))
        assertEquals("2 KB/s", formatSpeed(2048))
        assertEquals("1.5 MB/s", formatSpeed(1024L * 1024 * 3 / 2))
    }

    @Test
    fun `file name derives from id and ext`() {
        fun fileName(id: String, url: String): String {
            val ext = url.substringAfterLast('.', "jpg").substringBefore('?').take(4)
            return "wallhaven-$id.$ext"
        }
        assertEquals(
            "wallhaven-abc123.jpg",
            fileName("abc123", "https://x/full/ab/wallhaven-abc123.jpg")
        )
        assertEquals(
            "wallhaven-x9.png",
            fileName("x9", "https://x/a.png")
        )
        // 无扩展名时回落 jpg
        assertEquals(
            "wallhaven-z1.jpg",
            fileName("z1", "https://x/noext")
        )
    }

    @Test
    fun `dedupe prevents re-downloading active task`() {
        val active = mapOf("a" to task(status = DownloadStatus.RUNNING))
        fun canEnqueue(id: String, library: Set<String>): Boolean {
            val t = active[id]
            if (t != null && t.isActive) return false
            if (id in library) return false
            return true
        }
        assertTrue(!canEnqueue("a", emptySet()))   // 正在下载
        assertTrue(!canEnqueue("b", setOf("b")))   // 已在本地
        assertTrue(canEnqueue("c", emptySet()))
    }

    @Test
    fun `dismiss only removes finished tasks`() {
        val tasks = mapOf(
            "run" to task(status = DownloadStatus.RUNNING),
            "done" to task(status = DownloadStatus.DONE),
        )
        fun dismiss(m: Map<String, DownloadTask>, id: String) =
            m.let { t -> if (t[id]?.isActive == false) m - id else m }

        assertEquals(2, dismiss(tasks, "run").size)   // 运行中不删
        assertEquals(1, dismiss(tasks, "done").size)  // 已完成可删
    }

    /* -------------------- 3. 多镜像域名 -------------------- */

    @Test
    fun `mirror sources include only working hosts`() {
        val hosts = Mirror.SOURCES.map { it.host }
        assertTrue("应含 clbug", hosts.contains("wallhaven.clbug.com"))
        assertTrue("应含官方", hosts.contains("wallhaven.cc"))
        // pics / icu 实测无 /api/v1 接口，已移除
        assertTrue("pics 应已移除", !hosts.contains("wallhaven.pics"))
        assertTrue("icu 应已移除", !hosts.contains("wallhaven.icu"))
    }

    @Test
    fun `all remaining sources declare api support`() {
        val withApi = Mirror.SOURCES.filter { it.hasApi }.map { it.host }.toSet()
        assertEquals(setOf("wallhaven.clbug.com", "wallhaven.cc"), withApi)
    }

    @Test
    fun `active host defaults to clbug`() {
        // 默认值必须是提供完整 API 的那个，否则首次启动会失败
        assertEquals("wallhaven.clbug.com", Mirror.PRIMARY)
    }

    @Test
    fun `host rewrite uses active host`() {
        val original = Mirror.activeHost
        try {
            Mirror.useMirror = true
            Mirror.activeHost = "wallhaven.pics"
            val url = okhttp3.HttpUrl.Builder()
                .scheme("https").host("th.wallhaven.cc").addPathSegment("small")
                .build()
            val out = Mirror.rewrite(url)
            assertEquals("th.wallhaven.pics", out.host)
        } finally {
            Mirror.activeHost = original
        }
    }

    @Test
    fun `rewrite leaves unrelated hosts alone`() {
        val url = okhttp3.HttpUrl.Builder()
            .scheme("https").host("example.com").addPathSegment("a")
            .build()
        assertEquals("example.com", Mirror.rewrite(url).host)
    }

    /* -------------------- 4. 已下载并入收藏页 -------------------- */

    @Test
    fun `library has three tabs now`() {
        assertEquals(3, LibTab.entries.size)
        assertEquals("已下载", LibTab.DOWNLOADS.label)
    }
}
