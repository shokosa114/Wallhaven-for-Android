package dev.wallhaven.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import dev.wallhaven.app.data.Wallpaper
import dev.wallhaven.app.ui.components.formatCount
import dev.wallhaven.app.ui.theme.Accent
import dev.wallhaven.app.ui.theme.WhTheme
import dev.wallhaven.app.ui.theme.purityColor
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(
    items: List<Wallpaper>,
    startIndex: Int,
    detail: Wallpaper?,
    isFav: Boolean,
    loadingDetail: Boolean,
    onBack: () -> Unit,
    onPageChanged: (Wallpaper) -> Unit,
    onToggleFav: () -> Unit,
    onDownload: (Wallpaper) -> Unit,
    onSetWallpaper: (Wallpaper) -> Unit,
    onShare: (Wallpaper) -> Unit,
    onOpenSource: (String) -> Unit,
    onTagClick: (Long, String) -> Unit,
    onColorClick: (String) -> Unit,
    onSimilar: () -> Unit,
    onCopyLink: (Wallpaper) -> Unit,
    onAuthorClick: (String) -> Unit = {},
) {
    // 是否已切到全尺寸原图

    // 屏幕像素尺寸，用于按需重采样解码（避免直接拉原图）
    val density = androidx.compose.ui.platform.LocalDensity.current
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val screenW = with(density) { config.screenWidthDp.dp.toPx() }
    val screenH = with(density) { config.screenHeightDp.dp.toPx() }
    val c = WhTheme.colors
    val pagerState = rememberPagerState(initialPage = startIndex, pageCount = { items.size })
    val scope = rememberCoroutineScope()
    val current = items.getOrNull(pagerState.currentPage)

    // detail 仅在与当前页 id 一致时采用，避免翻页瞬间显示上一张的标签/来源
    val shown = detail?.takeIf { it.id == current?.id } ?: current

    // 更多菜单 / 设壁纸二次确认
    var showMore by remember { mutableStateOf(false) }
    var pendingWallpaper by remember { mutableStateOf<Wallpaper?>(null) }

    // 每页独立的缩放与平移状态，翻页不串
    val zoomByPage = remember { mutableStateMapOf<Int, Float>() }
    val panByPage = remember { mutableStateMapOf<Int, Offset>() }

    // 双击时的动画缩放：手势缩放走原始值，双击走动画值再写回
    // 缩放动画：用 Animatable 精确控制。
    // 手势期间用 snapTo 立即对齐（跟手），松手不产生补间回弹；
    // 双击时才走 animateTo 做平滑过渡。
    val zoomAnim = remember { androidx.compose.animation.core.Animatable(1f) }
    val animatedZoomValue = zoomAnim.value
    var pinching by remember { mutableStateOf(false) }

    // 单击隐藏 UI（纯净看图）
    var chromeVisible by remember { mutableStateOf(true) }
    // 双击检测
    var lastTapAt by remember { mutableLongStateOf(0L) }
    val coroutineScope = rememberCoroutineScope()

    // 供"已下载优先"查询本地清单
    val appCtx = androidx.compose.ui.platform.LocalContext.current.applicationContext


    LaunchedEffect(pagerState.currentPage) {
        // 翻页时把动画值对齐到该页的缩放状态，避免带着上一页的比例跳变
        val z = zoomByPage[pagerState.currentPage] ?: 1f
        zoomAnim.snapTo(z)
        pinching = false
        items.getOrNull(pagerState.currentPage)?.let { onPageChanged(it) }
    }

    Box(Modifier.fillMaxSize().background(Color(0xFF07080A))) {

        /* ------------------- 图片区 ------------------- */
        // 放大状态时禁止 Pager 翻页，让单指拖动用于平移图片
        val anyZoomed = zoomByPage[pagerState.currentPage] ?: 1f > 1.01f
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            // 不预载相邻页：让当前页独占带宽，打开更快。
            // 用户滑到下一页时才创建，配合磁盘缓存基本无感。
            beyondViewportPageCount = 0,
        ) { page ->
            val base = items[page]
            // 当前页优先用 detail（完整数据）：口令跳转时 items 里只是占位对象，
            // 其 path 是推测出来的，可能加载失败。detail 更新后会自动替换。
            val w = if (page == pagerState.currentPage && detail != null) detail else base
            // 已下载优先：走本地磁盘，避免重复下载
            val localFile = remember(w.id) {
                dev.wallhaven.app.data.Downloads.localPathOf(appCtx, w.id)?.let { java.io.File(it) }
            }
            // 图源分两类，必须分开维护：
            //   realSources  = 本地文件 → 原图 URL。真正的原图，不含缩略图。
            //   thumbFallback = /orig/ 缩略图，长边仅 300px，只作最后兜底。
            //
            // 早期把缩略图混在同一个 imageSources 里，原图一旦失败就永久降级，
            // 把 300px 的图放大到全屏，表现为"一直是糊的、不刷新"。
            val realSources = remember(w.id, w.path, localFile) {
                buildList {
                    localFile?.let { add(it.absolutePath) }
                    if (w.path.isNotBlank()) add(w.path)
                }.distinct()
            }
            var realIdx by remember(realSources) { mutableStateOf(0) }
            val realSrc = realSources.getOrElse(realIdx) { w.path }
            // 原图全部失败后才启用缩略图兜底
            var baseOnThumb by remember(w.id) { mutableStateOf(false) }
            val thumbFallback = w.derivedOrigThumb
            val rawZoom = zoomByPage[page] ?: 1f
            // 当前页用动画值，非当前页用原始值（避免后台页也跑动画）
            // 只有当前页用动画值；相邻页用各自的原始值，否则缩放会串页叠加
            val isCurrent = page == pagerState.currentPage
            val pageZoom = if (isCurrent && !pinching) animatedZoomValue else rawZoom
            val offset = panByPage[page] ?: Offset.Zero
            val offsetClamped = clampPan(offset, rawZoom, screenW, screenH)

            // 解码尺寸跟随放大倍数：
            // 固定按屏幕尺寸解码时，16000x9000 的原图只解出 ~1240x2760，
            // 放大到 2x 以上像素就不够，画面发虚。
            //
            // 上限取 8192 而非 4096：1080 宽屏放大 4 倍需要 4320 像素，
            // 4096 会让 4x 档差一截。8192 在多数设备的 GPU 纹理上限内，
            // 超出时 Coil 会自动降级为软件位图，不影响正确性。
            val zoomTier = zoomTierOf(rawZoom)
            val decodeW = (screenW * 1.15f * zoomTier).toInt().coerceIn(720, 8192)
            val decodeH = (screenH * 1.15f * zoomTier).toInt().coerceIn(1280, 8192)
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(w.id) {
                        awaitEachGesture {
                            val first = awaitFirstDown(requireUnconsumed = false)
                            var zooming = false
                            var dragged = false
                            var totalDrag = Offset.Zero
                            var lastPos = first.position
                            val downTime = System.currentTimeMillis()

                            do {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount >= 2) { zooming = true; pinching = true }

                                if (zooming) {
                                    val zoomChange = event.calculateZoom()
                                    if (zoomChange != 1f) {
                                        val cur = zoomByPage[page] ?: 1f
                                        val next = (cur * zoomChange).coerceIn(1f, 6f)
                                        zoomByPage[page] = next
                                        if (next <= 1.01f) panByPage[page] = Offset.Zero
                                        // 手势中立即对齐动画值，松手不回弹
                                        coroutineScope.launch { zoomAnim.snapTo(next) }
                                        event.changes.forEach { it.consume() }
                                    }
                                    // 双指时同时允许平移
                                    val pan = event.calculatePan()
                                    if (pan != Offset.Zero) {
                                        val cur = panByPage[page] ?: Offset.Zero
                                        panByPage[page] = clampPan(cur + pan, zoomByPage[page] ?: 1f, screenW, screenH)
                                        event.changes.forEach { it.consume() }
                                    }
                                } else if ((zoomByPage[page] ?: 1f) > 1.01f) {
                                    // 已放大：单指拖动 = 平移图片
                                    val change = event.changes.firstOrNull() ?: break
                                    val delta = change.position - lastPos
                                    lastPos = change.position
                                    if (delta != Offset.Zero) {
                                        val cur = panByPage[page] ?: Offset.Zero
                                        panByPage[page] = clampPan(cur + delta, zoomByPage[page] ?: 1f, screenW, screenH)
                                        totalDrag += delta
                                        dragged = true
                                        change.consume()
                                    }
                                } else {
                                    val change = event.changes.firstOrNull()
                                    if (change != null) {
                                        totalDrag += change.position - lastPos
                                        lastPos = change.position
                                    }
                                }
                            } while (event.changes.any { it.pressed })

                            // 手势结束：保持当前缩放值，不要让动画层再去追旧目标
                            // （否则松手瞬间会从“手势结束时的值”补间回“上一个动画目标”，产生回弹）
                            if (zooming) {
                                // 触发动效层的目标值与手势结果对齐
                                val cur = zoomByPage[page] ?: 1f
                                zoomByPage[page] = cur
                            }
                            pinching = false

                            if (!zooming) {
                                val elapsed = System.currentTimeMillis() - downTime
                                val isTap = !dragged && totalDrag.getDistance() < 12f && elapsed < 320
                                if (isTap) {
                                    val now = System.currentTimeMillis()
                                    if (now - lastTapAt < 280) {
                                        // 双击：放大 / 复位（走动画，平滑过渡）
                                        val cur = zoomByPage[page] ?: 1f
                                        val target = if (cur > 1.01f) 1f else 2.5f
                                        zoomByPage[page] = target
                                        if (target <= 1.01f) panByPage[page] = Offset.Zero
                                        pinching = false
                                        coroutineScope.launch {
                                            zoomAnim.animateTo(
                                                target,
                                                androidx.compose.animation.core.tween(
                                                    260,
                                                    easing = androidx.compose.animation.core.FastOutSlowInEasing
                                                )
                                            )
                                        }
                                        lastTapAt = 0
                                    } else {
                                        lastTapAt = now
                                        // 单击：延迟确认不是双击后，切换 UI 显隐
                                        coroutineScope.launch {
                                            delay(300)
                                            if (lastTapAt != 0L && System.currentTimeMillis() - lastTapAt >= 280) {
                                                lastTapAt = 0
                                                chromeVisible = !chromeVisible
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                // 双层图片：
                //   底层 = 固定低清档，永不重新解码，负责"永远有东西显示"
                //   上层 = 当前缩放档，解码完成后淡入覆盖
                //
                // 这样跨档位重新解码时不会出现转圈或白屏，
                // 用户看到的是"低清拉伸 → 平滑变清晰"，而非"图消失 → 转圈 → 图出现"。
                // 底层尺寸：屏幕的 1.15 倍，上限 3072。
                // 上限不能太低 —— 竖图在 Fit 模式下撑满高度，
                // 2048 的封顶会让 2K 屏的竖图在 1x 时就已经被压糊。
                val baseW = (screenW * 1.15f).toInt().coerceIn(720, 3072)
                val baseH = (screenH * 1.15f).toInt().coerceIn(1280, 3072)
                val sameAsBase = zoomTier <= 1f

                Box(Modifier.fillMaxSize()) {
                    // ---------- 底层：低清常驻 ----------
                    SubcomposeAsyncImage(
                        model = coil.request.ImageRequest.Builder(appCtx)
                            .data(if (baseOnThumb && thumbFallback.isNotBlank()) thumbFallback else realSrc)
                            .diskCacheKey(dev.wallhaven.app.data.ImageCacheProbe.fullCacheKey(w.path))
                            .size(baseW, baseH)
                            // 固定键：这一层永远只解一次
                            .memoryCacheKey("${w.id}@base")
                            .precision(coil.size.Precision.INEXACT)
                            .crossfade(false)
                            .build(),
                        contentScale = ContentScale.Fit,
                        contentDescription = null,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = pageZoom,
                                scaleY = pageZoom,
                                translationX = offsetClamped.x,
                                translationY = offsetClamped.y,
                            ),
                        loading = {
                            // 首次进入：低清还没解出来，显示转圈
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(
                                    color = Accent, strokeWidth = 2.dp,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                        },
                        error = {
                            // 先降级到下一个原图源；全部失败才启用缩略图兜底
                            if (realIdx < realSources.lastIndex) {
                                LaunchedEffect(realIdx) { realIdx++ }
                            } else if (thumbFallback.isNotBlank() && !baseOnThumb) {
                                LaunchedEffect(Unit) { baseOnThumb = true }
                            }
                        },
                    )
                    // ---------- 上层：高清档，解码完成淡入 ----------
                    // 与底层同档时不渲染，避免重复解码和多余合成
                    if (!sameAsBase) {
                        var highReady by remember(w.id, zoomTier) { mutableStateOf(false) }
                        SubcomposeAsyncImage(
                            model = coil.request.ImageRequest.Builder(appCtx)
                                .data(realSrc)
                                .size(decodeW, decodeH)
                                .memoryCacheKey("${w.id}@${zoomTier}x")
                                .precision(coil.size.Precision.INEXACT)
                                .crossfade(false)
                                .build(),
                            contentScale = ContentScale.Fit,
                            contentDescription = w.resolution,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(
                                    scaleX = pageZoom,
                                    scaleY = pageZoom,
                                    translationX = offsetClamped.x,
                                    translationY = offsetClamped.y,
                                    // 未就绪时透明：底层低清继续显示
                                    alpha = if (highReady) 1f else 0f,
                                ),
                            onSuccess = { highReady = true },
                            loading = {
                                // 高清解码中：什么都不画，让底层透上来
                                LaunchedEffect(Unit) { highReady = false }
                            },
                            error = {
                                // 高清失败：保持底层低清，不显示错误
                                LaunchedEffect(Unit) { highReady = false }
                            },
                        )
                    }
                }
            }
        }

        /* ------------------- 顶部操作 ------------------- */
        androidx.compose.animation.AnimatedVisibility(
            visible = chromeVisible,
            enter = fadeIn(androidx.compose.animation.core.tween(180)),
            exit = fadeOut(androidx.compose.animation.core.tween(180)),
        ) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                    )
                )
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回", tint = Color.White)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    shown?.resolution ?: "",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    "${pagerState.currentPage + 1} / ${items.size}",
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 11.sp,
                )
            }
            IconButton(onClick = { shown?.let { onToggleFav() } }) {
                Icon(
                    if (isFav) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    "收藏",
                    tint = if (isFav) Color(0xFFFFD166) else Color.White,
                )
            }
            IconButton(onClick = { shown?.let { onDownload(it) } }) {
                Icon(Icons.Filled.Download, "下载", tint = Color.White)
            }
            IconButton(onClick = { shown?.let { onShare(it) } }) {
                Icon(Icons.Filled.Share, "分享", tint = Color.White)
            }
            // 更多：设置壁纸、复制链接、打开原站等收纳在这里
            IconButton(onClick = { showMore = true }) {
                Icon(Icons.Filled.MoreVert, "更多", tint = Color.White)
            }
        }
        }

        /* ------------------- 底部信息面板 ------------------- */
        androidx.compose.animation.AnimatedVisibility(
            visible = chromeVisible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(androidx.compose.animation.core.tween(180)),
            exit = fadeOut(androidx.compose.animation.core.tween(180)),
        ) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.92f))
                    )
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            if (loadingDetail && (shown?.tags?.isEmpty() ?: true)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        color = Accent, strokeWidth = 2.dp,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("加载详情…", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                }
            }

            shown?.let { w ->
                /* 标签 */
                if (w.tags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        maxLines = 2,
                    ) {
                        w.tags.take(8).forEach { t ->
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .clickable { onTagClick(t.id, t.name) }
                                    .padding(horizontal = 9.dp, vertical = 3.dp),
                            ) {
                                Text(t.name, color = Color.White, fontSize = 11.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }

                /* 属性行 */
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        w.resolution,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(w.sizeLabel, color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp)
                    Text(w.extLabel, color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp)
                    Text(
                        "${formatCount(w.views)} 浏览",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 11.sp,
                    )
                    Text(
                        "${formatCount(w.favorites)} 收藏",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 11.sp,
                    )
                }

                Spacer(Modifier.height(8.dp))

                /* 颜色条 */
                if (w.colors.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        w.colors.forEach { hex ->
                            Box(
                                Modifier
                                    .size(width = 34.dp, height = 20.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(
                                        dev.wallhaven.app.ui.components.parseHex(hex)
                                    )
                                    .border(
                                        1.dp,
                                        Color.White.copy(alpha = 0.18f),
                                        RoundedCornerShape(4.dp),
                                    )
                                    .clickable { onColorClick(hex.removePrefix("#")) },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }

                /* 次要操作 */
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (w.source.isNotBlank()) {
                        Text(
                            "来源",
                            color = Accent,
                            fontSize = 11.5.sp,
                            modifier = Modifier.clickable { onOpenSource(w.source) },
                        )
                    }
                    Text(
                        "查找相似",
                        color = Accent,
                        fontSize = 11.5.sp,
                        modifier = Modifier.clickable { onSimilar() },
                    )
                    // 用 ?.let 代替 !!：uploader 为空时整块跳过，不会 NPE
                    w.uploader?.username?.takeIf { it.isNotBlank() }?.let { name ->
                        Text(
                            "@$name",
                            color = Accent,
                            fontSize = 11.5.sp,
                            modifier = Modifier.clickable { onAuthorClick(name) },
                        )
                    }
                    Box(Modifier.weight(1f))
                    Text(
                        w.purity.uppercase(),
                        color = purityColor(w.purity),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        }

        /* ------------------- 更多菜单 ------------------- */
        if (showMore) {
            MoreMenuSheet(
                hasWallpaper = shown != null,
                isFav = isFav,
                onDismiss = { showMore = false },
                onSetWallpaper = {
                    showMore = false
                    pendingWallpaper = shown
                },
                onToggleFav = {
                    showMore = false
                    onToggleFav()
                },
                onDownload = {
                    showMore = false
                    shown?.let { onDownload(it) }
                },
                onShare = {
                    showMore = false
                    shown?.let { onShare(it) }
                },
                onCopyLink = {
                    showMore = false
                    shown?.let { onCopyLink(it) }
                },
                onOpenSource = {
                    showMore = false
                    shown?.let { onOpenSource(it.source) }
                },
                onSimilar = {
                    showMore = false
                    onSimilar()
                },
            )
        }

        /* ------------------- 设为壁纸二次确认 ------------------- */
        pendingWallpaper?.let { w ->
            ConfirmWallpaperDialog(
                resolution = w.resolution,
                onDismiss = { pendingWallpaper = null },
                onConfirm = {
                    pendingWallpaper = null
                    onSetWallpaper(w)
                },
            )
        }
    }
}

/** 详情页「更多」菜单 */
@Composable
private fun MoreMenuSheet(
    hasWallpaper: Boolean,
    isFav: Boolean,
    onDismiss: () -> Unit,
    onSetWallpaper: () -> Unit,
    onToggleFav: () -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit,
    onCopyLink: () -> Unit,
    onOpenSource: () -> Unit,
    onSimilar: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.5f))
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(
                        androidx.compose.foundation.shape.RoundedCornerShape(
                            topStart = 20.dp, topEnd = 20.dp
                        )
                    )
                    .background(Color(0xFF1C1F26))
                    .clickable(enabled = false) {}
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .navigationBarsPadding(),
            ) {
                Box(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(36.dp)
                        .height(4.dp)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(999.dp))
                        .background(Color.White.copy(alpha = 0.22f))
                )
                Spacer(Modifier.height(14.dp))

                if (hasWallpaper) {
                    MenuItem("设为桌面壁纸", Icons.Filled.Wallpaper, onSetWallpaper)
                    MenuItem(
                        if (isFav) "取消收藏" else "收藏",
                        if (isFav) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        onToggleFav,
                    )
                    MenuItem("下载原图", Icons.Filled.Download, onDownload)
                    MenuItem("口令分享", Icons.Filled.Share, onShare)
                    MenuItem("复制图片链接", Icons.Filled.Link, onCopyLink)
                    MenuItem("查找相似", Icons.Filled.Search, onSimilar)
                    MenuItem("打开原站", Icons.AutoMirrored.Filled.OpenInNew, onOpenSource)
                } else {
                    Text(
                        "加载中…",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 20.dp),
                    )
                }

                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable(onClick = onDismiss)
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("取消", color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp)
                }
            }
        }
    }
}

@Composable
private fun MenuItem(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, color = Color.White, fontSize = 14.sp)
    }
}

/** 设为壁纸的二次确认 */
@Composable
private fun ConfirmWallpaperDialog(
    resolution: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 40.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp))
                    .background(Color(0xFF1C1F26))
                    .padding(20.dp),
            ) {
                Text(
                    "设为桌面壁纸？",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "将用这张 ${resolution.ifBlank { "图片" }} 替换当前桌面壁纸，原壁纸不会自动备份。",
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                )
                Spacer(Modifier.height(18.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .clickable(onClick = onDismiss)
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("取消", color = Color.White.copy(alpha = 0.8f), fontSize = 13.5.sp)
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                            .background(Accent)
                            .clickable(onClick = onConfirm)
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "设为壁纸",
                            color = Color(0xFF121317),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 平移边界：放大后最多把图片的边缘拖到屏幕中心。
 *
 * 逻辑：图片放大 z 倍后，垂直/水平方向最多超出屏幕 (z-1)*size/2，
 * 此时允许的位移上限就是这个超出量，再大就会把图片拖出视口。
 */
private fun clampPan(offset: Offset, zoom: Float, w: Float, h: Float): Offset {
    if (zoom <= 1.01f) return Offset.Zero
    val maxX = (w * (zoom - 1f)) / 2f
    val maxY = (h * (zoom - 1f)) / 2f
    return Offset(
        x = offset.x.coerceIn(-maxX, maxX),
        y = offset.y.coerceIn(-maxY, maxY),
    )
}
/**
 * 把连续缩放值映射到离散的解码档位。
 *
 * 取整档位是为了让 [ImageRequest.size] 只在跨档时变化，
 * 否则捏合过程中每一帧都会生成新请求，反复解码导致卡顿。
 */
private fun zoomTierOf(zoom: Float): Float = when {
    zoom <= 1.2f -> 1f
    zoom <= 2.5f -> 2.5f
    zoom <= 4f -> 4f
    else -> 6f
}
