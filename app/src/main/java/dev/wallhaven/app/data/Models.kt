package dev.wallhaven.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/* ===================================================================
   上游 API 数据模型
   =================================================================== */

@Serializable
data class Wallpaper(
    val id: String,
    val url: String = "",
    @SerialName("short_url") val shortUrl: String = "",
    val views: Long = 0,
    val favorites: Long = 0,
    val source: String = "",
    val purity: String = "sfw",
    val category: String = "",
    @SerialName("dimension_x") val width: Int = 0,
    @SerialName("dimension_y") val height: Int = 0,
    val resolution: String = "",
    val ratio: String = "",
    @SerialName("file_size") val fileSize: Long = 0,
    @SerialName("file_type") val fileType: String = "",
    @SerialName("created_at") val createdAt: String = "",
    val colors: List<String> = emptyList(),
    val path: String = "",
    val thumbs: Thumbs = Thumbs(),
    val tags: List<Tag> = emptyList(),
    val uploader: Uploader? = null,
) {
    /**
     * 列表缩略图。
     *
     * 上游缩略图全部是硬裁切的：/small/ 300×200（3:2）、/lg/ 432×243（16:9）、
     * /orig/ 长边仅 300px。用它们做瀑布流，竖图会被裁掉大半、且放大会糊。
     *
     * 因此列表页直接用全尺寸 [path]，配合：
     *   · 卡片按原图比例排版（aspectRatio 用真实宽高）
     *   · Coil 按控件尺寸降采样 + 磁盘缓存（只真正下载一次）
     * 这样既能显示完整图片，又不会把 4K 图整张解进内存。
     */
    /**
     * 列表缩略图。
     *
     * 实测三类缩略图（竖图 1532x1600 为例）：
     *   /small/    300x200  比例 1.50  ❌ 硬裁成 3:2
     *   /large/    432x243  比例 1.78  ❌ 硬裁成 16:9
     *   /original/ 288x300  比例 0.96  ✅ 与原图 0.958 一致
     *
     * 只有 /orig/ 保持原图比例，且体积仅 14~50KB、1~2 秒可下载；
     * 全尺寸原图动辄 5~10MB，一屏 20+ 张会让列表加载拖到分钟级。
     * 所以列表一律用 /orig/，清晰度由详情页的全尺寸图保证。
     */
        /**
     * 列表缩略图。
     *
     * 上游只有两档可用：/orig/（长边 300）与 /lg/（432×243，16:9 硬裁切），
     * 没有更大的。2 列布局每格约 500px，任何缩略图都会被放大，只能尽量少放大。
     *
     * 按方向择优：
     *   · 横图（宽>=高）：/lg/ 与图片比例接近，裁切极小且分辨率高 44% → 用 lg
     *   · 竖图：/lg/ 会裁掉 60% 以上，/orig/ 虽小但完整 → 用 orig
     */
    val bestThumb: String
        get() {
            val isLandscape = width > 0 && height > 0 && width >= height
            if (isLandscape && derivedLgThumb.isNotBlank()) return derivedLgThumb
            // 竖图：优先已存的 orig，其次由 path 推导，最后回落原图
            return thumbs.original.ifBlank {
                derivedOrigThumb.ifBlank {
                    path.ifBlank { thumbs.small.ifBlank { thumbs.large } }
                }
            }
        }
/** 详情页用全尺寸原图 */
    val previewUrl: String
        get() = path.ifBlank { thumbs.large.ifBlank { thumbs.small } }
    /**
     * 由原图路径推导缩略图地址。
     *
     * 原图：https://w.wallhaven.cc/full/7j/wallhaven-7jmkj3.jpg
     * 缩略图：https://th.wallhaven.cc/orig/7j/7jmkj3.jpg      ← 注意没有 wallhaven- 前缀
     *        https://th.wallhaven.cc/lg/7j/7jmkj3.jpg
     *
     * 缩略图文件名是纯 id，原图文件名才带 "wallhaven-" 前缀。
     * 早期版本这里多拼了前缀，导致所有推导地址 404、收藏页整片空白。
     */
    private fun thumbBase(): Triple<String, String, String>? {
        val m = Regex("""/full/([a-z0-9]{2})/wallhaven-([a-z0-9]+)\.([a-zA-Z]+)""")
            .find(path) ?: return null
        return Triple(m.groupValues[1], m.groupValues[2], m.groupValues[3])
    }

    /** /orig/ 缩略图：保持原图比例，长边 300px */
    val derivedOrigThumb: String
        get() {
            val (dir, id, _) = thumbBase() ?: return ""
            return "https://th.wallhaven.cc/orig/$dir/$id.jpg"
        }

    /** /lg/ 缩略图：432x243（16:9），比 orig 清晰但上下被裁 */
    val derivedLgThumb: String
        get() {
            val (dir, id, _) = thumbBase() ?: return ""
            return "https://th.wallhaven.cc/lg/$dir/$id.jpg"
        }
    val aspectRatio: Float
        get() = if (width > 0 && height > 0) width.toFloat() / height else 1.5f

    val sizeLabel: String
        get() = when {
            fileSize >= 1024 * 1024 -> "%.1f MiB".format(fileSize / 1024.0 / 1024.0)
            fileSize > 0 -> "${fileSize / 1024} KiB"
            else -> "—"
        }

    val extLabel: String
        get() = fileType.substringAfter("image/", "").uppercase().ifBlank { "IMG" }
}

@Serializable
data class Thumbs(
    val large: String = "",
    val original: String = "",
    val small: String = "",
)

@Serializable
data class Tag(
    val id: Long,
    val name: String,
    val alias: String = "",
    @SerialName("category_id") val categoryId: Int = 0,
    val category: String = "",
    val purity: String = "sfw",
    @SerialName("created_at") val createdAt: String = "",
    // 标签库页额外字段
    val wallpapers: Int = 0,
    val subs: Int = 0,
)

@Serializable
data class Uploader(
    val username: String = "",
    val group: String = "User",
    val avatar: Map<String, String> = emptyMap(),
) {
    val avatar32: String
        get() = avatar["32px"] ?: avatar["128px"] ?: ""
}

@Serializable
data class Meta(
    @SerialName("current_page") val currentPage: Int = 1,
    @SerialName("last_page") val lastPage: Int = 1,
    @SerialName("per_page") val perPage: Int = 24,
    val total: Long = 0,
    /**
     * 上游的 query 字段类型不固定：
     *   - 普通搜索返回字符串，如 "sunset"
     *   - id: / @user 这类结构化查询返回对象，如 {"id":24972,"tag":"WLOP"}
     * 声明成 JsonElement 才能同时兼容两种形态。
     */
    val query: kotlinx.serialization.json.JsonElement? = null,
    val seed: String? = null,
)

@Serializable
data class SearchResponse(
    val data: List<Wallpaper> = emptyList(),
    val meta: Meta = Meta(),
)

@Serializable
data class DetailResponse(val data: Wallpaper)

@Serializable
data class TagResponse(val data: Tag)

@Serializable
data class TagListResponse(
    val type: String = "popular",
    val page: Int = 1,
    val tags: List<Tag> = emptyList(),
    val categories: List<TagCategory> = emptyList(),
)

@Serializable
data class TagCategory(
    val id: Int,
    val name: String,
    val count: Int = 0,
)

/* ===================================================================
   筛选条件
   =================================================================== */

enum class SortKey(val api: String, val label: String) {
    RELEVANCE("relevance", "相关度"),
    RANDOM("random", "随机"),
    DATE_ADDED("date_added", "最新"),
    VIEWS("views", "浏览量"),
    FAVORITES("favorites", "收藏数"),
    TOPLIST("toplist", "排行榜"),
    HOT("hot", "热门"),
}

enum class TopRange(val api: String, val label: String) {
    D1("1d", "一天"),
    D3("3d", "三天"),
    W1("1w", "一周"),
    M1("1M", "一月"),
    M3("3M", "三月"),
    M6("6M", "半年"),
    Y1("1y", "一年"),
}

enum class Purity(val key: String, val label: String) {
    SFW("sfw", "SFW"),
    SKETCHY("sketchy", "Sketchy"),
    NSFW("nsfw", "NSFW"),
}

enum class Category(val key: String, val label: String) {
    GENERAL("general", "General"),
    ANIME("anime", "Anime"),
    PEOPLE("people", "People"),
}

data class Filters(
    val query: String = "",
    val categories: Set<Category> = setOf(Category.GENERAL, Category.ANIME),
    val purity: Set<Purity> = setOf(Purity.SFW),
    val sorting: SortKey = SortKey.DATE_ADDED,
    val descending: Boolean = true,
    val atLeast: String = "",
    val exactly: String = "",
    val ratios: Set<String> = emptySet(),
    val colors: Set<String> = emptySet(),
    val topRange: TopRange = TopRange.M1,
    val seed: String? = null,
) {
    val categoriesParam: String
        get() = listOf(Category.GENERAL, Category.ANIME, Category.PEOPLE)
            .joinToString("") { if (it in categories) "1" else "0" }

    val purityParam: String
        get() = listOf(Purity.SFW, Purity.SKETCHY, Purity.NSFW)
            .joinToString("") { if (it in purity) "1" else "0" }

    val hasResolution: Boolean get() = atLeast.isNotBlank() || exactly.isNotBlank()

    val resolutionLabel: String
        get() = when {
            atLeast.isNotBlank() -> "≥ $atLeast"
            exactly.isNotBlank() -> "= $exactly"
            else -> "任意"
        }

    fun toQueryParams(page: Int): Map<String, String> = buildMap {
        if (query.isNotBlank()) put("q", query)
        put("categories", categoriesParam)
        put("purity", purityParam)
        put("sorting", sorting.api)
        put("order", if (descending) "desc" else "asc")
        if (atLeast.isNotBlank()) put("atleast", atLeast)
        if (exactly.isNotBlank()) put("resolutions", exactly)
        if (ratios.isNotEmpty()) put("ratios", ratios.joinToString(","))
        if (colors.isNotEmpty()) put("colors", colors.joinToString(","))
        if (sorting == SortKey.TOPLIST) put("topRange", topRange.api)
        if (sorting == SortKey.RANDOM) seed?.let { put("seed", it) }
        put("page", page.toString())
    }

    companion object {
        val RESOLUTIONS = listOf(
            "2560x1080", "1280x720", "1280x800", "1280x960", "1280x1024",
            "3440x1440", "1600x900", "1600x1000", "1600x1200", "1600x1280",
            "3840x1600", "1920x1080", "1920x1200", "1920x1440", "1920x1536",
            "2560x1440", "2560x1600", "2560x1920", "2560x2048",
            "3840x2160", "3840x2400", "3840x2880", "3840x3072",
        )

        val RATIOS = listOf(
            "landscape" to "横向",
            "portrait" to "纵向",
            "16x9" to "16:9",
            "16x10" to "16:10",
            "21x9" to "21:9",
            "32x9" to "32:9",
            "48x9" to "48:9",
            "9x16" to "9:16",
            "10x16" to "10:16",
            "9x18" to "9:18",
            "1x1" to "1:1",
            "3x2" to "3:2",
            "4x3" to "4:3",
            "5x4" to "5:4",
        )

        val COLORS = listOf(
            "660000", "990000", "cc0000", "cc3333", "ea4c88", "993399", "663399",
            "333399", "0066cc", "0099cc", "66cccc", "77cc33", "669900", "336600",
            "666600", "999900", "cccc33", "ffff00", "ffcc33", "ff9900", "ff6600",
            "cc6633", "996633", "663300", "000000", "999999", "cccccc", "ffffff",
            "424153",
        )
    }
}
