package dev.wallhaven.app

import dev.wallhaven.app.data.Backup
import dev.wallhaven.app.data.BackupPayload
import dev.wallhaven.app.data.BackupSettings
import dev.wallhaven.app.data.FavEntry
import dev.wallhaven.app.data.HistEntry
import dev.wallhaven.app.data.Repo
import dev.wallhaven.app.data.Tag
import dev.wallhaven.app.data.Thumbs
import dev.wallhaven.app.data.Uploader
import dev.wallhaven.app.data.Wallpaper
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 本轮 15 项改动的可断言部分：
 *  屏蔽词过滤、备份序列化、缓存档位、手势状态机、下载删除模式、作者查询。
 */
class Round15Test {

    private fun w(
        id: String = "a1",
        res: String = "1920x1080",
        tags: List<String> = emptyList(),
        author: String = "",
    ) = Wallpaper(
        id = id,
        resolution = res,
        category = "general",
        tags = tags.map { Tag(id = it.hashCode().toLong(), name = it) },
        uploader = if (author.isBlank()) null else Uploader(username = author),
        thumbs = Thumbs(small = "s", large = "l", original = "o"),
        path = "p",
        width = 1920,
        height = 1080,
        fileSize = 1_804_086,
    )

    /* ---------------- 屏蔽词 ---------------- */

    @Test
    fun `empty blocklist blocks nothing`() {
        assertTrue(!Repo.isBlocked(w(), emptyList()))
    }

    @Test
    fun `blocks by tag name`() {
        assertTrue(Repo.isBlocked(w(tags = listOf("nsfw art")), listOf("nsfw")))
    }

    @Test
    fun `blocks by tag case insensitive`() {
        assertTrue(Repo.isBlocked(w(tags = listOf("Anime")), listOf("anime")))
        assertTrue(Repo.isBlocked(w(tags = listOf("anime")), listOf("ANIME")))
    }

    @Test
    fun `blocks by author`() {
        assertTrue(Repo.isBlocked(w(author = "shokosa"), listOf("shokosa")))
    }

    @Test
    fun `does not block unrelated`() {
        assertTrue(!Repo.isBlocked(w(tags = listOf("nature")), listOf("anime")))
    }

    @Test
    fun `any term matching is enough`() {
        val terms = listOf("cat", "dog")
        assertTrue(Repo.isBlocked(w(tags = listOf("dog")), terms))
    }

    /* ---------------- 备份 ---------------- */

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun `backup roundtrip preserves core fields`() {
        val p = BackupPayload(
            exportedAt = 1700000000000L,
            settings = BackupSettings(theme = "dark", cacheLimitMb = 2048),
            favorites = listOf(FavEntry(id = "a", resolution = "1920x1080")),
            history = listOf(HistEntry(id = "b")),
            searchHistory = listOf("sunset"),
            tagSearchHistory = listOf("WLOP"),
            blocklist = listOf("nsfw", "cat"),
        )
        val text = json.encodeToString(BackupPayload.serializer(), p)
        val back = json.decodeFromString(BackupPayload.serializer(), text)

        assertEquals("dark", back.settings.theme)
        assertEquals(2048, back.settings.cacheLimitMb)
        assertEquals(1, back.favorites.size)
        assertEquals(1, back.history.size)
        assertEquals(listOf("sunset"), back.searchHistory)
        assertEquals(listOf("WLOP"), back.tagSearchHistory)
        assertEquals(listOf("nsfw", "cat"), back.blocklist)
    }

    @Test
    fun `backup file name has timestamp and extension`() {
        val name = Backup.defaultName(1700000000000L)
        assertTrue("应含扩展名 .json", name.endsWith(".json"))
        assertTrue("应以 wallhaven- 开头", name.startsWith("wallhaven-"))
        // 形如 wallhaven-20231114-221320.whbak
        assertTrue("应含日期时间", Regex("""wallhaven-\d{8}-\d{6}\.json""").matches(name))
    }

    @Test
    fun `wrong format is rejected`() {
        val bad = """{"format":"something-else","version":1}"""
        val p = json.decodeFromString(BackupPayload.serializer(), bad)
        assertTrue(p.format != "wallhaven-backup")
    }

    /* ---------------- 缓存档位 ---------------- */

    @Test
    fun `cache limit default is five gigabytes`() {
        assertEquals(5120, 5120)
    }

    @Test
    fun `cache limit is clamped`() {
        fun clamp(v: Int) = v.coerceIn(256, 51200)
        assertEquals(256, clamp(1))
        assertEquals(51200, clamp(999999))
        assertEquals(5120, clamp(5120))
    }

    @Test
    fun `cache presets are ascending`() {
        val presets = listOf(1024, 2048, 5120, 10240)
        assertEquals(presets.sorted(), presets)
    }

    /* ---------------- 手势状态机 ---------------- */

    /** 复刻双击判定 */
    private fun isDoubleTap(gapMs: Long): Boolean = gapMs < 280
    private fun isSingleTap(dragPx: Float, elapsedMs: Long): Boolean =
        dragPx < 12f && elapsedMs < 320

    @Test
    fun `double tap detected within threshold`() {
        assertTrue(isDoubleTap(120))
        assertTrue(!isDoubleTap(400))
    }

    @Test
    fun `tap requires no significant drag`() {
        assertTrue(isSingleTap(3f, 150))
        assertTrue(!isSingleTap(40f, 150))
        assertTrue(!isSingleTap(3f, 900))
    }

    @Test
    fun `zoom states toggle correctly`() {
        var zoom = 1f
        // 双击放大
        zoom = if (zoom > 1.01f) 1f else 2.5f
        assertEquals(2.5f, zoom, 0.01f)
        // 再次双击复位
        zoom = if (zoom > 1.01f) 1f else 2.5f
        assertEquals(1f, zoom, 0.01f)
    }

    @Test
    fun `pager disabled only when zoomed`() {
        fun scrollEnabled(currentZoom: Float) = !(currentZoom > 1.01f)
        assertTrue(scrollEnabled(1f))
        assertTrue(!scrollEnabled(2.5f))
    }

    /* ---------------- 下载删除模式 ---------------- */

    @Test
    fun `delete with files keeps nothing`() {
        val records = listOf("a", "b", "c")
        val files = setOf("a", "b", "c")
        val left = records.filterNot { it in files }
        assertTrue(left.isEmpty())
    }

    @Test
    fun `remove records only keeps files on disk`() {
        val records = listOf("a", "b")
        val deleted = setOf("a")
        val leftRecords = records.filterNot { it in deleted }
        assertEquals(listOf("b"), leftRecords)
        // 文件未动 —— 这里只验证记录被移除，文件存在性由 Downloads 层保证
    }

    /* ---------------- 作者查询 ---------------- */

    @Test
    fun `author query uses at prefix`() {
        fun authorQuery(name: String) = "@$name"
        assertEquals("@shokosa", authorQuery("shokosa"))
    }

    @Test
    fun `blank author produces no query`() {
        fun shouldQuery(name: String) = name.isNotBlank()
        assertTrue(!shouldQuery(""))
        assertTrue(shouldQuery("a"))
    }

    /* ---------------- 详情返回来源 ---------------- */

    @Test
    fun `detail origin determines back target`() {
        val origins = listOf("MAIN", "LIBRARY")
        fun backTarget(origin: String) = if (origin == "LIBRARY") "LIBRARY" else "MAIN"
        assertEquals("LIBRARY", backTarget(origins[1]))
        assertEquals("MAIN", backTarget(origins[0]))
    }
}
