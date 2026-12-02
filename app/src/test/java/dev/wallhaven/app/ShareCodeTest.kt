package dev.wallhaven.app

import dev.wallhaven.app.data.ShareCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 口令分享的编解码。 */
class ShareCodeTest {

    /* ---------------- 编码 ---------------- */

    @Test
    fun `encode wraps id with markers`() {
        assertEquals("#WH7jmkj3#", ShareCode.encode("7jmkj3"))
    }

    /* ---------------- 解码 ---------------- */

    @Test
    fun `decode plain code`() {
        assertEquals("7jmkj3", ShareCode.decode("#WH7jmkj3#"))
    }

    @Test
    fun `decode from surrounding chat text`() {
        // 用户往往复制整段消息，口令嵌在中间
        val msg = "看这个壁纸 #WH7jmkj3# 超好看"
        assertEquals("7jmkj3", ShareCode.decode(msg))
    }

    @Test
    fun `decode is case insensitive`() {
        assertEquals("7jmkj3", ShareCode.decode("#wh7jmkj3#"))
        assertEquals("7jmkj3", ShareCode.decode("#Wh7jmkj3#"))
    }

    @Test
    fun `decode tolerates whitespace`() {
        assertEquals("7jmkj3", ShareCode.decode("  #WH7jmkj3#  "))
        assertEquals("7jmkj3", ShareCode.decode("\n#WH7jmkj3#\n"))
    }

    @Test
    fun `decode handles six to eight chars`() {
        assertEquals("abc123", ShareCode.decode("#WHabc123#"))
        assertEquals("abcdef12", ShareCode.decode("#WHabcdef12#"))
    }

    @Test
    fun `reject malformed`() {
        assertNull(ShareCode.decode(""))
        assertNull(ShareCode.decode("hello"))
        assertNull(ShareCode.decode("#WH#"))
        assertNull(ShareCode.decode("#WHab#"))          // 太短
        assertNull(ShareCode.decode("#WHabcdefghi#"))   // 太长
        assertNull(ShareCode.decode("WH7jmkj3"))        // 缺井号
    }

    @Test
    fun `reject other apps markers`() {
        assertNull(ShareCode.decode("#AB7jmkj3#"))
        assertNull(ShareCode.decode("#WH7jmkj3"))
    }

    /* ---------------- 识别 ---------------- */

    @Test
    fun `looksLikeCode matches decode`() {
        assertTrue(ShareCode.looksLikeCode("#WH7jmkj3#"))
        assertTrue(!ShareCode.looksLikeCode("随便一句话"))
    }

    /* ---------------- 往返 ---------------- */

    @Test
    fun `roundtrip preserves id`() {
        listOf("7jmkj3", "abc123", "abcdef12", "zz99zz").forEach { id ->
            assertEquals(id, ShareCode.decode(ShareCode.encode(id)))
        }
    }

    @Test
    fun `clipboard text with extra content still decodes`() {
        // 复制时可能带上前后空白或说明文字
        val samples = listOf(
            "#WH7jmkj3#",
            "  #WH7jmkj3#  ",
            "口令：#WH7jmkj3#，请打开 App",
            "#WH7jmkj3#\n",
        )
        samples.forEach {
            assertEquals("样本: $it", "7jmkj3", ShareCode.decode(it))
        }
    }
}
