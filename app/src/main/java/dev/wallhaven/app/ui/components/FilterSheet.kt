package dev.wallhaven.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.wallhaven.app.data.Category
import dev.wallhaven.app.data.Filters
import dev.wallhaven.app.data.Purity
import dev.wallhaven.app.data.SortKey
import dev.wallhaven.app.data.TopRange
import dev.wallhaven.app.ui.theme.Accent
import dev.wallhaven.app.ui.theme.NsfwRed
import dev.wallhaven.app.ui.theme.SfwGreen
import dev.wallhaven.app.ui.theme.SketchyOrange
import dev.wallhaven.app.ui.theme.WhTheme

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FilterSheet(
    initial: Filters,
    adultUnlocked: Boolean,
    onDismiss: () -> Unit,
    onApply: (Filters) -> Unit,
    onReset: () -> Unit,
) {
    val c = WhTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var categories by remember { mutableStateOf(initial.categories) }
    var purity by remember { mutableStateOf(initial.purity) }
    var sorting by remember { mutableStateOf(initial.sorting) }
    var descending by remember { mutableStateOf(initial.descending) }
    var topRange by remember { mutableStateOf(initial.topRange) }
    var atLeast by remember { mutableStateOf(initial.atLeast) }
    var exactly by remember { mutableStateOf(initial.exactly) }
    var resMode by remember { mutableStateOf(if (initial.exactly.isNotBlank()) "exactly" else "atleast") }
    var ratios by remember { mutableStateOf(initial.ratios) }
    var colors by remember { mutableStateOf(initial.colors) }
    var customW by remember { mutableStateOf("") }
    var customH by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.bg2,
        contentColor = c.fg,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("筛选", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onReset) { Text("重置", color = c.fgDim) }
            }

            LazyColumn(Modifier.weight(1f, fill = false)) {
                /* ---------------- 分类 ---------------- */
                item {
                    SectionTitle("分类")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Category.entries.forEach { cat ->
                            Chip(
                                label = cat.label,
                                selected = cat in categories,
                                onClick = {
                                    categories = if (cat in categories) categories - cat else categories + cat
                                },
                            )
                        }
                    }
                }

                /* ---------------- 纯度 ---------------- */
                item {
                    SectionTitle("纯度")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Purity.entries.forEach { p ->
                            val tone = when (p) {
                                Purity.NSFW -> NsfwRed
                                Purity.SKETCHY -> SketchyOrange
                                Purity.SFW -> SfwGreen
                            }
                            // 未解锁时只有 SFW 可选，其余两项禁用
                            val locked = !adultUnlocked && p != Purity.SFW
                            Chip(
                                label = p.label,
                                selected = p in purity,
                                tone = tone,
                                enabled = !locked,
                                onClick = {
                                    if (locked) return@Chip
                                    purity = if (p in purity) purity - p else purity + p
                                },
                            )
                        }
                    }
                    if (!adultUnlocked) {
                        Text(
                            "仅 SFW 可选",
                            fontSize = 11.sp,
                            color = c.fgFaint,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    } else {
                        Text(
                            "NSFW 需要 API Key（设置里填入）",
                            fontSize = 11.sp,
                            color = c.fgFaint,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }

                /* ---------------- 排序 ---------------- */
                item {
                    SectionTitle("排序")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SortKey.entries.forEach { s ->
                            Chip(
                                label = s.label,
                                selected = sorting == s,
                                onClick = { sorting = s },
                            )
                        }
                    }
                    Row(
                        Modifier.padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Chip(
                            label = "降序",
                            selected = descending,
                            onClick = { descending = !descending },
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (descending) "从高到低" else "从低到高",
                            fontSize = 11.sp,
                            color = c.fgFaint,
                        )
                    }
                }

                /* ---------------- 排行榜时间范围 ---------------- */
                if (sorting == SortKey.TOPLIST) {
                    item {
                        SectionTitle("排行榜时间范围")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TopRange.entries.forEach { r ->
                                Chip(
                                    label = r.label,
                                    selected = topRange == r,
                                    onClick = { topRange = r },
                                )
                            }
                        }
                    }
                }

                /* ---------------- 分辨率 ---------------- */
                item {
                    SectionTitle("分辨率")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Chip("至少", resMode == "atleast", onClick = {
                            resMode = "atleast"; exactly = ""
                        })
                        Chip("精确", resMode == "exactly", onClick = {
                            resMode = "exactly"; atLeast = ""
                        })
                    }
                    // 分辨率预设：固定 3 列网格，避免 FlowRow 在窄屏上挤压重叠
                    Column(
                        Modifier.padding(top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Filters.RESOLUTIONS.chunked(3).forEach { rowItems ->
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                rowItems.forEach { r ->
                                    val sel = (resMode == "atleast" && atLeast == r) ||
                                        (resMode == "exactly" && exactly == r)
                                    ResChip(
                                        label = r.replace("x", "×"),
                                        selected = sel,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            if (resMode == "atleast") {
                                                atLeast = if (atLeast == r) "" else r
                                                exactly = ""
                                            } else {
                                                exactly = if (exactly == r) "" else r
                                                atLeast = ""
                                            }
                                        },
                                    )
                                }
                                // 补齐空位，保持列宽一致
                                repeat(3 - rowItems.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    Row(
                        Modifier.padding(top = 10.dp).fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = customW,
                            onValueChange = { customW = it.filter { ch -> ch.isDigit() }.take(5) },
                            placeholder = { Text("宽", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                        Text("×", color = c.fgFaint, fontSize = 13.sp)
                        OutlinedTextField(
                            value = customH,
                            onValueChange = { customH = it.filter { ch -> ch.isDigit() }.take(5) },
                            placeholder = { Text("高", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                        TextButton(
                            onClick = {
                                if (customW.isNotBlank() && customH.isNotBlank()) {
                                    val v = "${customW}x${customH}"
                                    if (resMode == "atleast") {
                                        atLeast = v; exactly = ""
                                    } else {
                                        exactly = v; atLeast = ""
                                    }
                                }
                            },
                        ) { Text("应用") }
                    }
                }

                /* ---------------- 比例 ---------------- */
                item {
                    SectionTitle("比例")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Filters.RATIOS.forEach { (key, label) ->
                            Chip(
                                label = label,
                                selected = key in ratios,
                                small = true,
                                onClick = {
                                    ratios = if (key in ratios) ratios - key else ratios + key
                                },
                            )
                        }
                    }
                }

                /* ---------------- 颜色 ---------------- */
                item {
                    SectionTitle("颜色")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Filters.COLORS.forEach { hex ->
                            val sel = hex in colors
                            Box(
                                Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(parseHex(hex))
                                    .border(
                                        width = if (sel) 2.dp else 1.dp,
                                        color = if (sel) Accent else Color.White.copy(alpha = 0.12f),
                                        shape = RoundedCornerShape(5.dp),
                                    )
                                    .clickable {
                                        colors = if (sel) colors - hex else colors + hex
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (sel) {
                                    Icon(
                                        Icons.Filled.Check, null,
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }
                    TextButton(onClick = { colors = emptySet() }) {
                        Text("清除颜色", color = c.fgDim, fontSize = 12.sp)
                    }
                }

                item { Spacer(Modifier.height(8.dp)) }
            }

            HorizontalDivider(color = c.line)
            Spacer(Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.bg3,
                        contentColor = c.fg,
                    ),
                    modifier = Modifier.weight(1f),
                ) { Text("取消") }

                Button(
                    onClick = {
                        onApply(
                            initial.copy(
                                categories = categories,
                                purity = purity,
                                sorting = sorting,
                                descending = descending,
                                topRange = topRange,
                                atLeast = atLeast,
                                exactly = exactly,
                                ratios = ratios,
                                colors = colors,
                            )
                        )
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Accent,
                        contentColor = Color(0xFF121317),
                    ),
                    modifier = Modifier.weight(2f),
                ) { Text("应用筛选", fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        fontSize = 11.sp,
        color = WhTheme.colors.fgFaint,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
    )
}

@Composable
fun Chip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    small: Boolean = false,
    tone: Color? = null,
    enabled: Boolean = true,
) {
    val c = WhTheme.colors
    val active = tone ?: Accent
    Box(
        modifier
            .clip(RoundedCornerShape(if (small) 5.dp else 999.dp))
            .background(
                when {
                    !enabled -> c.bg3.copy(alpha = 0.45f)
                    selected -> active.copy(alpha = 0.16f)
                    else -> c.bg3
                }
            )
            .border(
                1.dp,
                if (selected && enabled) active.copy(alpha = 0.55f) else Color.Transparent,
                RoundedCornerShape(if (small) 5.dp else 999.dp),
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(
                horizontal = if (small) 8.dp else 12.dp,
                vertical = if (small) 4.dp else 6.dp,
            ),
    ) {
        Text(
            text = label,
            fontSize = if (small) 11.sp else 12.5.sp,
            color = when {
                !enabled -> c.fgFaint.copy(alpha = 0.45f)
                selected -> active
                else -> c.fgDim
            },
            fontWeight = if (selected && enabled) FontWeight.Medium else FontWeight.Normal,
        )
    }
}

/** 分辨率专用：等宽格子，宽度由 Row 的 weight 分配，不会被内容撑开挤到一起 */
@Composable
private fun ResChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = WhTheme.colors
    Box(
        modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) Accent.copy(alpha = 0.16f) else c.bg3)
            .border(
                1.dp,
                if (selected) Accent.copy(alpha = 0.55f) else Color.Transparent,
                RoundedCornerShape(6.dp),
            )
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = if (selected) Accent else c.fgDim,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

fun parseHex(hex: String): Color {
    val h = hex.removePrefix("#")
    return try {
        Color(android.graphics.Color.parseColor("#$h"))
    } catch (e: Exception) {
        Color.Gray
    }
}
