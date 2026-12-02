package dev.wallhaven.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

/**
 * UI 自适应缩放。
 *
 * 问题来源：不同设备的「密度」和「字体缩放」差异很大。
 *  - 系统字体放大到 1.3x 时，底部快捷栏 5 个按钮会超出屏幕宽度，
 *    「少标签」被挤成竖排，整排溢出到导航栏上。
 *  - 小屏设备（宽度 < 360dp）同理会拥挤。
 *
 * 策略：
 *  1. **字体缩放钳制**：把 fontScale 限制在 [0.85, 1.15]。
 *     用户放大字体的诉求被部分满足，但不会撑破布局。
 *  2. **窄屏微缩**：屏幕宽度 < 360dp 时整体密度放大（视觉元素变小），
 *     相当于给窄屏多留出一点空间。
 *
 * 只影响 Compose 内部的 dp/sp 换算，不改系统设置。
 */
@Composable
fun ProvideAdaptiveDensity(content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val cfg = LocalConfiguration.current

    // 屏幕可用宽度（dp）
    val screenWidthDp = cfg.screenWidthDp

    // 字体缩放钳制：0.85 ~ 1.15
    // 低于 0.85 会看不清，高于 1.15 会撑破底部栏
    val clampedFont = density.fontScale.coerceIn(0.85f, 1.15f)

    // 窄屏补偿：< 360dp 时把密度提高最多 8%，让元素显得更紧凑
    // 360dp 及以上不做处理
    val narrowBoost = when {
        screenWidthDp <= 320 -> 1.08f
        screenWidthDp <= 340 -> 1.05f
        screenWidthDp <= 359 -> 1.02f
        else -> 1f
    }

    val newDensity = Density(
        density = density.density * narrowBoost,
        fontScale = clampedFont,
    )

    CompositionLocalProvider(LocalDensity provides newDensity, content = content)
}

/** 当前是否处于窄屏（供组件按需调整布局） */
val LocalNarrowScreen = staticCompositionLocalOf { false }

/** 判断是否窄屏：宽度 < 360dp */
@Composable
fun isNarrowScreen(): Boolean {
    val cfg = LocalConfiguration.current
    return cfg.screenWidthDp < 360
}

/**
 * 按屏幕宽度返回推荐的最小触控尺寸。
 * 窄屏用 40dp，常规用 44dp，保证可点又不占地方。
 */
@Composable
fun adaptiveMinTouch(): androidx.compose.ui.unit.Dp {
    val cfg = LocalConfiguration.current
    return if (cfg.screenWidthDp < 360) 40.dp else 44.dp
}
