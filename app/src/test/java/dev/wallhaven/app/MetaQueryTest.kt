package dev.wallhaven.app

import dev.wallhaven.app.data.SearchResponse
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * meta.query 的类型兼容性。
 *
 * 实测上游行为：
 *   - 普通搜索 q=sunset  → meta.query = "sunset"（字符串）
 *   - 结构化搜索 q=id:24972 → meta.query = {"id":24972,"tag":"WLOP"}（对象）
 *
 * 之前把 query 声明成 String? 导致标签搜索直接抛
 * "Expected beginning of the string, but got { at path: $.meta.query"。
 */
class MetaQueryTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private fun parse(s: String) = json.decodeFromString<SearchResponse>(s)

    @Test
    fun `string query parses`() {
        val r = parse(
            """{"data":[],"meta":{"current_page":1,"last_page":5,"total":100,"query":"sunset"}}"""
        )
        val q = r.meta.query
        assertTrue("应为字符串节点", q is JsonPrimitive)
        assertEquals("sunset", (q as JsonPrimitive).content)
    }

    @Test
    fun `object query parses`() {
        val r = parse(
            """{"data":[],"meta":{"current_page":1,"last_page":1,"total":586,
               "query":{"id":24972,"tag":"WLOP"}}}"""
        )
        val q = r.meta.query
        assertTrue("应为对象节点", q is JsonObject)
        val obj = q as JsonObject
        assertEquals("24972", obj["id"]!!.toString())
        assertEquals("\"WLOP\"", obj["tag"].toString())
    }

    @Test
    fun `null query parses`() {
        val r = parse(
            """{"data":[],"meta":{"current_page":1,"last_page":1,"total":0,"query":null}}"""
        )
        assertEquals(null, r.meta.query)
    }

    @Test
    fun `missing query field parses`() {
        val r = parse(
            """{"data":[],"meta":{"current_page":1,"last_page":1,"total":0}}"""
        )
        assertEquals(null, r.meta.query)
    }

    @Test
    fun `tag search payload with data also parses`() {
        // 贴近真实响应：既含 data 数组也含对象型 query
        val r = parse(
            """
            {"data":[{"id":"abc123","purity":"sfw","category":"people",
              "dimension_x":1920,"dimension_y":1080,"resolution":"1920x1080",
              "path":"https://w/a.jpg","thumbs":{"small":"s.jpg","large":"l.jpg","original":"o.jpg"}}],
             "meta":{"current_page":1,"last_page":25,"per_page":24,"total":586,
              "query":{"id":24972,"tag":"WLOP"},"seed":null}}
            """.trimIndent()
        )
        assertEquals(1, r.data.size)
        assertEquals(586L, r.meta.total)
        assertEquals(25, r.meta.lastPage)
        assertNotNull(r.meta.query)
    }

    @Test
    fun `author query object parses`() {
        val r = parse(
            """{"data":[],"meta":{"current_page":1,"last_page":1,"total":32,
               "query":{"user":"neifua"}}}"""
        )
        assertTrue(r.meta.query is JsonObject)
    }
}
