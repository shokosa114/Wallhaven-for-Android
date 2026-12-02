package dev.wallhaven.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/* 与 Web 版一致的配色 */
val Accent = Color(0xFFAADD33)
val AccentDim = Color(0xFF8FBB2A)

/** 浅色玻璃上的强调色：亮黄绿在白底上对比度太低，加深到橄榄绿 */
val AccentOnLight = Color(0xFF5C8A00)

val DarkBg = Color(0xFF121317)
val DarkBg2 = Color(0xFF181A1F)
val DarkBg3 = Color(0xFF1F2229)
val DarkBg4 = Color(0xFF262A33)
val DarkLine = Color(0xFF2D3138)
val DarkLine2 = Color(0xFF3A3F49)
val DarkFg = Color(0xFFD8DBE2)
val DarkFgDim = Color(0xFF9AA0AB)
val DarkFgFaint = Color(0xFF6C7280)

val LightBg = Color(0xFFF4F5F7)
val LightBg2 = Color(0xFFFFFFFF)
val LightBg3 = Color(0xFFECEEF2)
val LightBg4 = Color(0xFFE1E4EA)
val LightLine = Color(0xFFDFE2E8)
val LightLine2 = Color(0xFFC9CED8)
val LightFg = Color(0xFF23262C)
val LightFgDim = Color(0xFF555B66)
val LightFgFaint = Color(0xFF868D99)

val SfwGreen = Color(0xFF55AA55)
val SketchyOrange = Color(0xFFE69138)
val NsfwRed = Color(0xFFCC4444)

data class WhColors(
    val bg: Color,
    val bg2: Color,
    val bg3: Color,
    val bg4: Color,
    val line: Color,
    val line2: Color,
    val fg: Color,
    val fgDim: Color,
    val fgFaint: Color,
    val isDark: Boolean,
) {
    /** 主题相关的强调色：深色用亮黄绿，浅色用深橄榄绿 */
    val accent: Color get() = if (isDark) Accent else AccentOnLight
}

val LocalWh = staticCompositionLocalOf {
    WhColors(DarkBg, DarkBg2, DarkBg3, DarkBg4, DarkLine, DarkLine2, DarkFg, DarkFgDim, DarkFgFaint, true)
}

object WhTheme {
    val colors: WhColors
        @Composable get() = LocalWh.current
}

@Composable
fun WallhavenTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamic: Boolean = false,
    content: @Composable () -> Unit,
) {
    val wh = if (darkTheme) {
        WhColors(DarkBg, DarkBg2, DarkBg3, DarkBg4, DarkLine, DarkLine2, DarkFg, DarkFgDim, DarkFgFaint, true)
    } else {
        WhColors(LightBg, LightBg2, LightBg3, LightBg4, LightLine, LightLine2, LightFg, LightFgDim, LightFgFaint, false)
    }

    val scheme = when {
        dynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val ctx = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        }
        darkTheme -> darkColorScheme(
            primary = Accent,
            onPrimary = Color(0xFF121317),
            background = DarkBg,
            onBackground = DarkFg,
            surface = DarkBg2,
            onSurface = DarkFg,
            surfaceVariant = DarkBg3,
            onSurfaceVariant = DarkFgDim,
            outline = DarkLine2,
            error = NsfwRed,
        )
        else -> lightColorScheme(
            primary = AccentDim,
            onPrimary = Color.White,
            background = LightBg,
            onBackground = LightFg,
            surface = LightBg2,
            onSurface = LightFg,
            surfaceVariant = LightBg3,
            onSurfaceVariant = LightFgDim,
            outline = LightLine2,
            error = NsfwRed,
        )
    }

    // 自适应密度：钳制字体缩放、窄屏微缩，避免不同设备上布局撑破
    ProvideAdaptiveDensity {
        CompositionLocalProvider(LocalWh provides wh) {
            MaterialTheme(colorScheme = scheme, content = content)
        }
    }
}

fun purityColor(p: String): Color = when (p) {
    "nsfw" -> NsfwRed
    "sketchy" -> SketchyOrange
    else -> SfwGreen
}
