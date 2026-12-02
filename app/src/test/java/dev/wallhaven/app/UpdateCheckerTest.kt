package dev.wallhaven.app

import dev.wallhaven.app.data.UpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 版本比较逻辑（检查更新的核心判断）。 */
class UpdateCheckerTest {

    @Test
    fun `higher patch is newer`() {
        assertTrue(UpdateChecker.isNewer("1.0.1", "1.0"))
        assertTrue(UpdateChecker.isNewer("1.0.2", "1.0.1"))
    }

    @Test
    fun `same version is not newer`() {
        assertTrue(!UpdateChecker.isNewer("1.0", "1.0"))
        assertTrue(!UpdateChecker.isNewer("1.0.0", "1.0"))
    }

    @Test
    fun `lower version is not newer`() {
        assertTrue(!UpdateChecker.isNewer("0.9", "1.0"))
        assertTrue(!UpdateChecker.isNewer("1.0", "1.1"))
    }

    @Test
    fun `numeric comparison not string`() {
        // 字符串比较会认为 "9" > "10"，必须按数字
        assertTrue(UpdateChecker.isNewer("1.2.10", "1.2.9"))
        assertTrue(!UpdateChecker.isNewer("1.2.9", "1.2.10"))
    }

    @Test
    fun `v prefix handled by caller`() {
        // UpdateChecker.check 里会 removePrefix("v")
        assertEquals("1.2.0", "v1.2.0".removePrefix("v"))
        assertEquals("1.2.0", "V1.2.0".removePrefix("v").removePrefix("V"))
    }

    @Test
    fun `missing segments treated as zero`() {
        assertTrue(!UpdateChecker.isNewer("1.0", "1.0.0"))
        assertTrue(!UpdateChecker.isNewer("1.0.0", "1.0"))
    }

    @Test
    fun `pre-release suffix does not crash`() {
        // 1.1.0-beta 这类 tag 不应抛异常
        assertTrue(UpdateChecker.isNewer("1.1.0-beta", "1.0"))
    }

    @Test
    fun `empty strings do not crash`() {
        assertTrue(!UpdateChecker.isNewer("", ""))
        assertTrue(UpdateChecker.isNewer("1.0", ""))
    }

    @Test
    fun `major bump detected`() {
        assertTrue(UpdateChecker.isNewer("2.0", "1.9.9"))
    }

    @Test
    fun `repo url is well formed`() {
        assertTrue(UpdateChecker.REPO_URL.startsWith("https://github.com/"))
        assertTrue(UpdateChecker.REPO_URL.endsWith("Wallhaven-for-Android"))
    }
}
