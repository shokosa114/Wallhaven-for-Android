package dev.wallhaven.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.wallhaven.app.ui.theme.WhTheme

/* ===================================================================
   液态玻璃（静态毛玻璃版）
   -------------------------------------------------------------------
   为什么不用 Haze / RenderEffect 做真实背景模糊：
     它们都要往容器里插一个 RenderNode 图层，绘制顺序不可控，
     实测连续多版都把底栏里的图标和文字盖掉了（只剩一片雾）。

   改为纯 Compose 绘制 —— 只有 background + border，
   不插入任何独立图层，内容 100% 可见。

   玻璃观感靠三层叠加：
     1. 半透明底（透出背后壁纸的色块，但不是真实模糊）
     2. 竖向渐变：顶部高光 → 中部透明 → 底部暗边（玻璃厚度）
     3. 1dp 渐变描边（边缘反光）
   =================================================================== */

@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 999.dp,
    tintAlpha: Float = 0.55f,
    borderAlpha: Float = 0.30f,
    content: @Composable BoxScope.() -> Unit,
) {
    val c = WhTheme.colors
    val shape = RoundedCornerShape(cornerRadius)

    // 玻璃色：深色模式下用略亮的深灰，浅色模式下用白
    val glassBase = if (c.isDark) {
        Color(0xFF2A2E36)
    } else {
        Color(0xFFF7F8FA)
    }

    Box(
        modifier = modifier
            .clip(shape)
            // 1) 半透明玻璃底（浅色模式给更高不透明度，压住背后杂色）
            .background(glassBase.copy(alpha = if (c.isDark) tintAlpha else (tintAlpha + 0.14f).coerceAtMost(0.94f)))
            // 2) 竖向高光渐变，做出厚度与受光感
            .background(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = if (c.isDark) 0.16f else 0.62f),
                    0.42f to Color.Transparent,
                    1f to Color.Black.copy(alpha = if (c.isDark) 0.16f else 0.10f),
                )
            )
            // 3) 边缘反光
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = borderAlpha + 0.24f),
                        Color.White.copy(alpha = borderAlpha * 0.30f),
                        Color.Black.copy(alpha = if (c.isDark) 0.20f else 0.06f),
                    )
                ),
                shape = shape,
            ),
    ) {
        content()
    }
}

/**
 * 玻璃内部的高亮胶囊（选中态）。
 * 再叠一层更亮的白，形成「玻璃里还有一层玻璃」的层次。
 */
@Composable
fun LiquidGlassPill(
    selected: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(999.dp)
    val c = WhTheme.colors
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                if (selected) {
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = if (c.isDark) 0.22f else 0.75f),
                            Color.White.copy(alpha = if (c.isDark) 0.08f else 0.35f),
                        )
                    )
                } else {
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                }
            )
            .then(
                if (selected) {
                    Modifier.border(
                        1.dp,
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = if (c.isDark) 0.38f else 0.90f),
                                Color.White.copy(alpha = if (c.isDark) 0.06f else 0.30f),
                            )
                        ),
                        shape,
                    )
                } else Modifier
            ),
        content = content,
    )
}
