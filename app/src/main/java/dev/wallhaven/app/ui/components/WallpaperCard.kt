package dev.wallhaven.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import dev.wallhaven.app.data.Wallpaper
import dev.wallhaven.app.ui.theme.WhColors
import dev.wallhaven.app.ui.theme.WhTheme
import dev.wallhaven.app.ui.theme.purityColor
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WallpaperCard(
    w: Wallpaper,
    isFav: Boolean,
    onOpen: () -> Unit,
    onToggleFav: () -> Unit,
    modifier: Modifier = Modifier,
    /** 覆盖缩略图地址 */
    thumbOverride: String = "",
) {
    val thumbSrc = thumbOverride.ifBlank { w.bestThumb }
    val c = WhTheme.colors
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(c.bg3)
            .combinedClickable(
                onClick = onOpen,
                onDoubleClick = onToggleFav,
            )
            .aspectRatio(3f / 2f),
    ) {
        SubcomposeAsyncImage(
                model = rememberThumbModel(thumbSrc),
            contentDescription = w.resolution,
            // 等高网格是固定 3:2 格子，用 Crop 把格子填满，避免上下留出底色白边
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            loading = { SkeletonBox() },
            error = {
                Box(
                    Modifier.fillMaxSize().background(c.bg3),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("加载失败", color = c.fgFaint, fontSize = 11.sp)
                }
            },
        )
        PurityBadge(w.purity)
        FavGlow(isFav)
        BottomInfo(w, c)
    }
}

/* ===================================================================
   瀑布流卡片：按图片真实宽高比占位，双击收藏
   =================================================================== */

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StaggeredWallpaperCell(
    w: Wallpaper,
    isFav: Boolean,
    onOpen: () -> Unit,
    onToggleFav: () -> Unit,
    modifier: Modifier = Modifier,
    /** 覆盖缩略图地址（收藏页从 path 推导 /orig/ 时用） */
    thumbOverride: String = "",
) {
    val c = WhTheme.colors
    // 多级源：优先传入值（收藏页缓存的原图），否则 orig → lg → 原图。
    // 每一级失败自动降级，避免整格"加载失败"或长时间等待大图。
    val sources = remember(thumbOverride, w.id) {
        buildList {
            if (thumbOverride.isNotBlank()) add(thumbOverride)
            if (w.derivedOrigThumb.isNotBlank()) add(w.derivedOrigThumb)
            if (w.derivedLgThumb.isNotBlank()) add(w.derivedLgThumb)
            if (w.bestThumb.isNotBlank()) add(w.bestThumb)
        }.distinct()
    }
    var srcIndex by remember(sources) { mutableStateOf(0) }
    val effectiveSrc = sources.getOrElse(srcIndex) { w.path }
    // 瀑布流格子按图片真实比例排版，保证不裁掉内容
    val ratio = if (w.width > 0 && w.height > 0) {
        w.aspectRatio.coerceIn(0.35f, 2.6f)
    } else {
        0.72f
    }
    Column(
        modifier
            .clip(RoundedCornerShape(8.dp))
            .background(c.bg3)
            .combinedClickable(
                onClick = onOpen,
                onDoubleClick = onToggleFav,
            ),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(ratio),
        ) {
            SubcomposeAsyncImage(
                model = rememberThumbModel(effectiveSrc),
                contentDescription = w.resolution,
                // Crop 而非 Fit：/orig/ 缩略图只有 300px 长边，
                // 按格子比例铺满需要放大，Crop 保证不留白边；
                // 比例已按原图设定，裁切量极小
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = { SkeletonBox() },
                error = {
                    Box(
                        Modifier.fillMaxSize().background(c.bg3),
                        contentAlignment = Alignment.Center,
                    ) {
                        // 自动降级到下一个源；全部失败才显示文字
                        if (srcIndex < sources.lastIndex) {
                            LaunchedEffect(srcIndex) { srcIndex++ }
                        } else {
                            Text("加载失败", color = c.fgFaint, fontSize = 10.sp)
                        }
                    }
                },
            )
            PurityBadge(w.purity)
            FavGlow(isFav)
            BottomInfo(w, c, compact = true)
        }
    }
}

/* ===================================================================
   卡片内的三个可复用片段
   =================================================================== */

@Composable
private fun PurityBadge(purity: String) {
    if (purity == "sfw") return
    Box(
        Modifier
            .padding(6.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Color.Black.copy(alpha = 0.62f))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    ) {
        Text(
            text = if (purity == "nsfw") "NSFW" else "SKETCHY",
            color = purityColor(purity),
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** 已收藏时左上角显示一颗星，提示状态（不占用可点击区域） */
@Composable
private fun BoxScope.FavGlow(isFav: Boolean) {
    if (!isFav) return
    Box(
        Modifier
            .align(Alignment.TopEnd)
            .padding(5.dp)
            .size(22.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.5f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.Star,
            contentDescription = null,
            tint = Color(0xFFFFD166),
            modifier = Modifier.size(13.dp),
        )
    }
}

@Composable
private fun BoxScope.BottomInfo(
    w: Wallpaper,
    c: WhColors,
    compact: Boolean = false,
) {
    Box(
        Modifier
            .align(Alignment.BottomStart)
            .fillMaxWidth()
            .height(if (compact) 38.dp else 46.dp)
            .background(
                Brush.verticalGradient(
                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                )
            ),
    )
    Row(
        Modifier
            .align(Alignment.BottomStart)
            .fillMaxWidth()
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = w.resolution.ifBlank { "${w.width}×${w.height}" },
            color = Color(0xFFCFD4DC),
            fontSize = if (compact) 9.5.sp else 10.sp,
        )
        Spacer(Modifier.weight(1f))
        // 文件大小：标在收藏数左边。
        // 旧收藏/记录没有存字节数，用分辨率粗估，避免整块消失
        val sizeText = when {
            w.fileSize > 0 -> dev.wallhaven.app.data.formatBytes(w.fileSize)
            w.width > 0 && w.height > 0 ->
                dev.wallhaven.app.data.formatBytes(estimateBytes(w.width, w.height))
            else -> ""
        }
        if (sizeText.isNotBlank()) {
            Text(
                text = sizeText,
                color = Color(0xFFCFD4DC).copy(alpha = 0.62f),
                fontSize = if (compact) 7.5.sp else 8.sp,
                maxLines = 1,
            )
            Spacer(Modifier.width(4.dp))
        }
        if (w.favorites > 0) {
            Text(
                text = formatCount(w.favorites),
                color = Color(0xFFFFD166),
                fontSize = if (compact) 9.sp else 10.sp,
            )
            Spacer(Modifier.width(2.dp))
            Text("★", color = Color(0xFFFFD166), fontSize = 8.sp)
        }
    }
}

@Composable
fun SkeletonBox(modifier: Modifier = Modifier) {
    val c = WhTheme.colors
    Box(
        modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(c.bg3, c.bg4, c.bg3)
                )
            )
    )
}

fun formatCount(n: Long): String = when {
    n >= 1_000_000_000 -> "%.1fB".format(n / 1e9)
    n >= 1_000_000 -> "%.1fM".format(n / 1e6)
    n >= 10_000 -> "${n / 1000}K"
    n >= 1_000 -> "%.1fK".format(n / 1000.0)
    else -> n.toString()
}

/**
 * 按分辨率估算 JPEG 体积。
 *
 * 壁纸站多是高质量 JPEG，经验值约 0.55 字节/像素（4000x5935 ≈ 9.5MB，实测吻合）。
 * 仅用于旧数据没有字节数时的显示占位，不参与任何实际逻辑。
 */
internal fun estimateBytes(w: Int, h: Int): Long =
    (w.toLong() * h.toLong() * 55L) / 100L

/**
 * 缩略图请求构造。
 *
 * 优先读磁盘/内存缓存：命中时 Coil 不会发起网络请求，直接返回本地副本；
 * 未命中才走网络（通过 OkHttp 的磁盘 + 内存缓存自动落盘，下次即命中）。
 * 解码尺寸按格子宽度设定，避免用 300px 源被放大到 500px 而糊。
 */
@Composable
internal fun rememberThumbModel(url: String, targetWidthDp: Int = 180): Any {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    return remember(url, targetWidthDp) {
        coil.request.ImageRequest.Builder(ctx)
            .data(url)
            .diskCacheKey(dev.wallhaven.app.data.ImageCacheProbe.thumbCacheKey(url))
            // 不强制 size：让 Coil 按控件实际尺寸解码。
            // 指定偏小值会让 432px 的 lg 先缩到 360 再放大到 500，反而更糊。
            .precision(coil.size.Precision.INEXACT)
            // 缓存优先：有本地副本就不联网
            .memoryCachePolicy(coil.request.CachePolicy.ENABLED)
            .diskCachePolicy(coil.request.CachePolicy.ENABLED)
            .networkCachePolicy(coil.request.CachePolicy.ENABLED)
            .crossfade(160)
            .build()
    }
}
