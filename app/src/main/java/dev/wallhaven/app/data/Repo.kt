package dev.wallhaven.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.jsoup.Jsoup
import java.io.IOException

/* ===================================================================
   仓库层：所有上游访问收敛在这里
   =================================================================== */

object Repo {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private fun base(): String = "https://${Mirror.activeHost}"

    @Volatile
    var apiKey: String? = null

    /** 成人内容开关；关闭时搜索强制只取 SFW */
    @Volatile
    var adultUnlocked: Boolean = false

    /* ---------------------------- 搜索 ---------------------------- */

    suspend fun search(filters: Filters, page: Int): SearchResponse = withContext(Dispatchers.IO) {
        // like:ID 需要登录态，改用本地相似算法
        val likeMatch = Regex("^like:([a-z0-9]{6,8})$", RegexOption.IGNORE_CASE)
            .find(filters.query.trim())
        if (likeMatch != null) {
            return@withContext similar(likeMatch.groupValues[1], page)
        }

        // 未解锁时强制只请求 SFW，即使调用方传了 sketchy/nsfw 也拦下
        val safeFilters = if (adultUnlocked) filters
        else filters.copy(purity = setOf(Purity.SFW))

        val params = safeFilters.toQueryParams(page)
        val url = base() + "/api/v1/search?" +
            params.entries.joinToString("&") { "${it.key}=${enc(it.value)}" }

        val body = Http.jsonGet(url, apiKey).use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            text
        }
        val parsed = json.decodeFromString<SearchResponse>(body.normalizeCdnUrl())
        // 屏蔽词过滤：命中的壁纸直接剔除
        applyBlocklist(parsed)
    }

    /** 屏蔽词匹配（关键词 + 标签名 + 作者名，忽略大小写） */
    @Volatile
    var blocklist: List<String> = emptyList()

    fun isBlocked(w: Wallpaper, terms: List<String> = blocklist): Boolean {
        if (terms.isEmpty()) return false
        val haystack = buildString {
            append(w.resolution).append(' ')
            append(w.category).append(' ')
            w.uploader?.username?.let { append(it).append(' ') }
            w.tags.forEach { append(it.name).append(' ').append(it.alias).append(' ') }
        }.lowercase()
        return terms.any { haystack.contains(it.lowercase()) }
    }

    private fun applyBlocklist(r: SearchResponse): SearchResponse {
        if (blocklist.isEmpty()) return r
        val kept = r.data.filterNot { isBlocked(it) }
        return if (kept.size == r.data.size) r
        else r.copy(data = kept)
    }

    /* ---------------------------- 详情 ---------------------------- */

    suspend fun detail(id: String): Wallpaper = withContext(Dispatchers.IO) {
        val url = "${base()}/api/v1/w/$id"
        val body = Http.jsonGet(url, apiKey).use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            text
        }
        json.decodeFromString<DetailResponse>(body.normalizeCdnUrl()).data
    }

    /* ---------------------------- 标签 ---------------------------- */

    suspend fun tag(id: Long): Tag = withContext(Dispatchers.IO) {
        val url = "${base()}/api/v1/tag/$id"
        val body = Http.jsonGet(url, null).use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            text
        }
        json.decodeFromString<TagResponse>(body).data
    }

    /* ------------------------ 相似推荐 ---------------------------- */

    suspend fun similar(id: String, page: Int = 1): SearchResponse = withContext(Dispatchers.IO) {
        val w = detail(id)
        val color = w.colors.firstOrNull()?.removePrefix("#").orEmpty()
        val tagId = w.tags.firstOrNull()?.id

        val sp = buildMap {
            put("sorting", "relevance")
            put("page", page.toString())
            if (tagId != null) put("q", "id:$tagId")
            if (color.isNotBlank()) put("colors", color)
        }
        val url = base() + "/api/v1/search?" +
            sp.entries.joinToString("&") { "${it.key}=${enc(it.value)}" }

        val body = Http.jsonGet(url, apiKey).use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            text
        }
        val result = json.decodeFromString<SearchResponse>(body.normalizeCdnUrl())
        // 排除自身
        result.copy(data = result.data.filter { it.id != id })
    }

    /* ---------------------- 标签库（HTML 解析） -------------------- */

    suspend fun tagList(type: String, page: Int): TagListResponse = withContext(Dispatchers.IO) {
        val url = "${base()}/tags/$type?page=$page"
        val html = Http.jsonGet(url, null).use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            text
        }
        val doc = Jsoup.parse(html)

        val tags = doc.select("div.taglist-tagmain").mapNotNull { main ->
            val nameLink = main.selectFirst("span.taglist-name a") ?: return@mapNotNull null
            val href = nameLink.attr("href")
            val tid = Regex("/tag/(\\d+)").find(href)?.groupValues?.get(1)?.toLongOrNull()
                ?: return@mapNotNull null
            val stats = main.nextElementSibling()
            Tag(
                id = tid,
                name = nameLink.text(),
                purity = when {
                    nameLink.hasClass("nsfw") -> "nsfw"
                    nameLink.hasClass("sketchy") -> "sketchy"
                    else -> "sfw"
                },
                category = main.selectFirst("span.taglist-category a")?.text().orEmpty(),
                wallpapers = stats?.selectFirst("div.taglist-wallcount")
                    ?.text()?.filter { it.isDigit() }?.toIntOrNull() ?: 0,
                subs = stats?.selectFirst("div.taglist-subcount")
                    ?.text()?.filter { it.isDigit() }?.toIntOrNull() ?: 0,
            )
        }

        val categories = doc.select("nav.nav-col-1 li a").mapNotNull { a ->
            val cid = Regex("/tags/(\\d+)").find(a.attr("href"))?.groupValues?.get(1)?.toIntOrNull()
                ?: return@mapNotNull null
            TagCategory(
                id = cid,
                name = a.ownText().trim(),
                count = a.selectFirst("small")?.text()?.toIntOrNull() ?: 0,
            )
        }

        TagListResponse(type = type, page = page, tags = tags, categories = categories)
    }

    /* ---------------------- 标签搜索 ------------------------------ */

    suspend fun tagSearch(q: String): List<Tag> = withContext(Dispatchers.IO) {
        val url = "${base()}/tag/search?q=${enc(q)}"
        val html = Http.jsonGet(url, null).use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            text
        }
        Jsoup.parse(html).select("div.taglist-tagmain").mapNotNull { main ->
            val nameLink = main.selectFirst("span.taglist-name a") ?: return@mapNotNull null
            val tid = Regex("/tag/(\\d+)").find(nameLink.attr("href"))
                ?.groupValues?.get(1)?.toLongOrNull() ?: return@mapNotNull null
            Tag(
                id = tid,
                name = nameLink.text(),
                category = main.selectFirst("span.taglist-category a")?.text().orEmpty(),
            )
        }
    }

    /* ---------------------- 未打标签页 ---------------------------- */

    suspend fun untagged(page: Int, filters: Filters? = null): SearchResponse =
        withContext(Dispatchers.IO) {
            val url = "${base()}/untagged?page=$page"
            val html = Http.jsonGet(url, null).use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
                text
            }
            val parsed = parseThumbPage(html, page)
            // 网页端不支持筛选参数，这里在客户端按条件过滤
            if (filters == null) parsed else filterByFilters(parsed, filters)
        }

    /** 客户端过滤：纯度 / 分类 / 分辨率。网页抓取模式下使用。 */
    private fun filterByFilters(r: SearchResponse, f: Filters): SearchResponse {
        val kept = r.data.filter { w ->
            (f.purity.isEmpty() || w.purity in f.purity.map { it.name.lowercase() }) &&
                (f.categories.isEmpty() || w.category in f.categories.map { it.name.lowercase() }) &&
                (f.atLeast.isBlank() || meetsResolution(w, f.atLeast))
        }
        return r.copy(data = kept)
    }

    /** 是否达到最小分辨率（如 "1920x1080"） */
    private fun meetsResolution(w: Wallpaper, atLeast: String): Boolean {
        val parts = atLeast.lowercase().split("x")
        val mw = parts.getOrNull(0)?.toIntOrNull() ?: return true
        val mh = parts.getOrNull(1)?.toIntOrNull() ?: return true
        return w.width >= mw && w.height >= mh
    }

    /**
     * 由壁纸 id 构造规范的原图路径。
     *
     * 页面 HTML 里的缩略图地址是 th.wallhaven.cc/small/xx/xxxx.jpg，
     * 但 full 路径的域名是 w.wallhaven.cc 且文件名带 wallhaven- 前缀。
     */
    private fun buildFullPath(id: String): String {
        val dir = id.take(2)
        return "https://w.wallhaven.cc/full/$dir/wallhaven-$id.jpg"
    }

    private fun parseThumbPage(html: String, page: Int): SearchResponse {
        val doc = Jsoup.parse(html)
        val items = doc.select("figure.thumb").mapNotNull { fig ->
            val id = fig.attr("data-wallpaper-id").ifBlank { return@mapNotNull null }
            val img = fig.selectFirst("img.lazyload")?.attr("data-src").orEmpty()
            val res = fig.selectFirst("span.wall-res")?.text()?.replace(" ", "").orEmpty()
            val parts = res.split("x")
            val w = parts.getOrNull(0)?.toIntOrNull() ?: 0
            val h = parts.getOrNull(1)?.toIntOrNull() ?: 0
            val purity = when {
                fig.hasClass("thumb-nsfw") -> "nsfw"
                fig.hasClass("thumb-sketchy") -> "sketchy"
                else -> "sfw"
            }
            val category = when {
                fig.hasClass("thumb-anime") -> "anime"
                fig.hasClass("thumb-people") -> "people"
                else -> "general"
            }
            Wallpaper(
                id = id,
                purity = purity,
                category = category,
                width = w,
                height = h,
                resolution = res,
                favorites = fig.selectFirst("span.wall-favs")?.text()
                    ?.filter { it.isDigit() }?.toLongOrNull() ?: 0,
                thumbs = Thumbs(
                    small = img,
                    large = img.replace("/small/", "/lg/"),
                    original = img.replace("/small/", "/orig/"),
                ),
                // path 必须构造成 /full/<dir>/wallhaven-<id>.<ext> 形式，
                // 否则 derivedOrigThumb / derivedLgThumb 的正则匹配不到，
                // 缩略图会退回未经镜像改写的 th.wallhaven.cc 地址而加载失败。
                path = buildFullPath(id),
            )
        }
        return SearchResponse(
            data = items,
            meta = Meta(currentPage = page, lastPage = page, total = items.size.toLong()),
        )
    }

    /* --------------------------- 工具 ----------------------------- */

    private fun enc(s: String): String =
        java.net.URLEncoder.encode(s, "UTF-8")
            .replace("+", "%20")
            .replace("%3A", ":")
}
