package dev.wallhaven.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * 带旋转动效的刷新按钮。
 *
 * 空闲时静止；[spinning] 为 true 时持续旋转，
 * 给出「正在执行」的明确反馈（早期只有变色，用户感觉像没反应）。
 *
 * @param spinning 是否旋转
 * @param tint 图标颜色
 * @param onClick 点击回调，spinning 期间不响应
 */
@Composable
fun RefreshIconButton(
    spinning: Boolean,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String = "刷新",
) {
    // 无限旋转：1 秒一圈，线性匀速
    val transition = rememberInfiniteTransition(label = "refresh")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "angle",
    )

    Icon(
        Icons.Filled.Refresh,
        contentDescription,
        tint = tint,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = !spinning, onClick = onClick)
            .padding(10.dp)
            .size(20.dp)
            // 旋转只作用于图标本身，不影响点击区域
            .rotate(if (spinning) angle else 0f),
    )
}
