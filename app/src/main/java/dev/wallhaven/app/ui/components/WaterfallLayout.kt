package dev.wallhaven.app.ui.components

import dev.wallhaven.app.data.Wallpaper

/**
 * 瀑布流列分配算法（纯函数，便于单元测试）。
 *
 * 每次把壁纸放进当前累计高度最矮的一列，
 * 权重取 `1 / 宽高比`（纵向图片权重更大），保证两列视觉平衡。
 */
object WaterfallLayout {

    /** 单张壁纸在列内占用的相对高度权重 */
    fun weightOf(w: Wallpaper): Float =
        1f / w.aspectRatio.coerceIn(0.4f, 2.6f)

    /**
     * 把列表分配到 [cols] 列。
     * @return 每列一个 `(壁纸, 原索引)` 列表；原索引用于打开详情时定位。
     */
    fun distribute(
        items: List<Wallpaper>,
        cols: Int = 2,
    ): List<List<Pair<Wallpaper, Int>>> {
        require(cols > 0) { "cols must be positive" }
        val buckets = List(cols) { mutableListOf<Pair<Wallpaper, Int>>() }
        val heights = FloatArray(cols)

        items.forEachIndexed { idx, w ->
            val target = heights.indices.minBy { heights[it] }
            buckets[target].add(w to idx)
            heights[target] += weightOf(w)
        }
        return buckets
    }

    /** 各列高度权重，便于断言均衡性 */
    fun columnHeights(
        items: List<Wallpaper>,
        cols: Int = 2,
    ): FloatArray {
        val h = FloatArray(cols)
        items.forEach { w ->
            val target = h.indices.minBy { h[it] }
            h[target] += weightOf(w)
        }
        return h
    }
}
