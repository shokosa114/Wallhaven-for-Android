package dev.wallhaven.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.wallhaven.app.ui.components.Chip
import dev.wallhaven.app.ui.theme.Accent
import dev.wallhaven.app.ui.theme.WhTheme
import kotlinx.coroutines.delay

@Composable
fun SettingsScreen(
    apiKey: String,
    theme: String,
    useMirror: Boolean,
    activeHost: String,
    adultUnlocked: Boolean,
    blocklist: List<String>,
    cacheLimitMb: Int,
    cacheSizeBytes: Long,
    lastBackupPath: String,
    onBlocklistChange: (List<String>) -> Unit,
    onCacheLimitChange: (Int) -> Unit,
    onClearCache: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onDeleteExport: () -> Unit,
    layoutMode: String,
    pageMode: String,
    onSaveApiKey: (String) -> Unit,
    onThemeChange: (String) -> Unit,
    onMirrorChange: (Boolean) -> Unit,
    onHostChange: (String) -> Unit,
    onAdultUnlockChange: (Boolean) -> Unit,
    onLayoutModeChange: (String) -> Unit,
    onPageModeChange: (String) -> Unit,
    onClearAll: () -> Unit,
    onOpenUrl: (String) -> Unit,
    checking: Boolean,
    onCheckUpdate: ((dev.wallhaven.app.data.UpdateChecker.Result) -> Unit) -> Unit,
) {
    val c = WhTheme.colors
    var key by remember(apiKey) { mutableStateOf(apiKey) }
    var visible by remember { mutableStateOf(false) }
    var showClearKeyDialog by remember { mutableStateOf(false) }
    // 检查更新结果（null = 无弹窗）
    var updateResult by remember { mutableStateOf<dev.wallhaven.app.data.UpdateChecker.Result?>(null) }
    var showClearBlockDialog by remember { mutableStateOf(false) }
    var showClearCacheDialog by remember { mutableStateOf(false) }
    var showDeleteExportDialog by remember { mutableStateOf(false) }
    // 屏蔽词编辑缓冲
    var blockText by remember(blocklist) { mutableStateOf(blocklist.joinToString("\n")) }

    Column(
        Modifier
            .fillMaxSize()
            .background(c.bg)
            .verticalScroll(rememberScrollState())
            // 底部留出悬浮导航高度，确保最后一项能完整滚出
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 120.dp),
    ) {
        Text("设置", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = c.fg)
        Spacer(Modifier.height(18.dp))

        /* -------------------- API Key（仅解锁后显示） -------------------- */
        if (adultUnlocked) {
            SectionLabel("WALLHAVEN API KEY")
            Text(
                "填入后可解锁 NSFW 内容与完整详情字段。Key 只保存在本机。",
                fontSize = 11.5.sp, color = c.fgFaint,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            TextField(
                value = key,
                onValueChange = { key = it },
                placeholder = { Text("例如 AB12CD34EF56GH78", fontSize = 12.sp) },
                singleLine = true,
                visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                trailingIcon = {
                    IconButton(onClick = { visible = !visible }) {
                        Icon(
                            if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            null, tint = c.fgFaint,
                        )
                    }
                },
                colors = apiKeyColors(),
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onSaveApiKey(key) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Accent,
                        contentColor = Color(0xFF121317),
                    ),
                ) { Text("保存", fontWeight = FontWeight.SemiBold) }
                TextButton(onClick = { showClearKeyDialog = true }) {
                    Text("清除", color = c.fgDim)
                }
            }

            // 清除 Key 的二次确认
            if (showClearKeyDialog) {
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { showClearKeyDialog = false },
                    title = { Text("清除 API Key？", color = c.fg, fontSize = 15.sp) },
                    text = {
                        Text(
                            "清除后将无法访问 NSFW 内容，需要重新填写。",
                            color = c.fgDim,
                            fontSize = 12.5.sp,
                        )
                    },
                    confirmButton = {
                        Text(
                            "清除",
                            color = Color(0xFFE87373),
                            fontSize = 13.sp,
                            modifier = Modifier
                                .clickable {
                                    showClearKeyDialog = false
                                    key = ""
                                    onSaveApiKey("")
                                }
                                .padding(8.dp),
                        )
                    },
                    dismissButton = {
                        Text(
                            "取消",
                            color = c.fgDim,
                            fontSize = 13.sp,
                            modifier = Modifier
                                .clickable { showClearKeyDialog = false }
                                .padding(8.dp),
                        )
                    },
                    containerColor = c.bg2,
                )
            }

            Spacer(Modifier.height(24.dp))
        }

        /* -------------------- 浏览布局 -------------------- */
        SectionLabel("主页布局")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("瀑布流", layoutMode == "waterfall", onClick = { onLayoutModeChange("waterfall") })
            Chip("等高网格", layoutMode == "grid", onClick = { onLayoutModeChange("grid") })
        }
        Text(
            if (layoutMode == "waterfall")
                "按图片真实比例错落排布，一屏看到更多"
            else "固定 3:2 缩略图，排列整齐",
            fontSize = 11.sp, color = c.fgFaint,
            modifier = Modifier.padding(top = 6.dp),
        )

        Spacer(Modifier.height(24.dp))

        /* -------------------- 加载模式 -------------------- */
        SectionLabel("加载模式")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("无限滚动", pageMode == "infinite", onClick = { onPageModeChange("infinite") })
            Chip("上一页 / 下一页", pageMode == "paged", onClick = { onPageModeChange("paged") })
        }
        Text(
            if (pageMode == "infinite")
                "滑到底部自动加载下一页"
            else "分页按钮浮在右上角筛选图标下方，手动翻页",
            fontSize = 11.sp, color = c.fgFaint,
            modifier = Modifier.padding(top = 6.dp),
        )

        Spacer(Modifier.height(24.dp))

        /* -------------------- 主题 -------------------- */
        SectionLabel("主题")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                "system" to "跟随系统",
                "dark" to "深色",
                "light" to "浅色",
            ).forEach { (k, label) ->
                Chip(label, theme == k, onClick = { onThemeChange(k) })
            }
        }

        Spacer(Modifier.height(24.dp))

        /* -------------------- 数据源 -------------------- */
        SectionLabel("数据源")
        // 只暴露两种选择，不显示具体域名。
        // 底层仍用 useMirror + activeHost，逻辑不变。
        listOf(
            "镜像源（可直连）" to true,
            "官方源（需魔法）" to false,
        ).forEach { (label, isMirror) ->
            val selected = useMirror == isMirror
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) c.accent.copy(alpha = 0.10f) else c.bg2)
                    .clickable {
                        onMirrorChange(isMirror)
                        // 切到镜像源时，若当前 host 是官方，则回到主镜像
                        if (isMirror && activeHost == dev.wallhaven.app.data.Mirror.ORIGIN) {
                            onHostChange(dev.wallhaven.app.data.Mirror.PRIMARY)
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    label,
                    color = if (selected) c.accent else c.fg,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                    modifier = Modifier.weight(1f),
                )
                if (selected) {
                    Icon(
                        Icons.Filled.CheckCircle,
                        null,
                        tint = c.accent,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        Text(
            "镜像源直连速度较慢，使用魔法搭配官方源使用最佳。",
            color = c.fgFaint.copy(alpha = 0.8f),
            fontSize = 10.sp,
            lineHeight = 14.sp,
            modifier = Modifier.padding(top = 2.dp, start = 2.dp),
        )

        Spacer(Modifier.height(24.dp))

        /* -------------------- 本地数据（弱化为小字链接） -------------------- */
        var showClearDialog by remember { mutableStateOf(false) }

        Text(
            "清空本地数据",
            fontSize = 10.sp,
            color = c.fgFaint.copy(alpha = 0.75f),
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable { showClearDialog = true }
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )

        if (showClearDialog) {
            ClearDataDialog(
                onDismiss = { showClearDialog = false },
                onConfirm = {
                    showClearDialog = false
                    onClearAll()
                },
            )
        }

        Spacer(Modifier.height(28.dp))

        /* -------------------- 屏蔽词 -------------------- */
        SectionLabel("屏蔽词与标签")
        Text(
            "命中的壁纸不会出现在浏览结果里，用逗号或换行分隔。",
            fontSize = 11.sp, color = c.fgFaint,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        androidx.compose.foundation.text.BasicTextField(
            value = blockText,
            onValueChange = { blockText = it },
            textStyle = androidx.compose.ui.text.TextStyle(
                color = c.fg, fontSize = 13.sp,
            ),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(Accent),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(c.bg3)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onBlocklistChange(parseBlockText(blockText)) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = c.bg3, contentColor = c.fg,
                ),
            ) { Text("保存", fontWeight = FontWeight.Medium) }
            TextButton(onClick = { showClearBlockDialog = true }) {
                Text("清空", color = c.fgDim)
            }
        }

        Spacer(Modifier.height(28.dp))

        /* -------------------- 缓存 -------------------- */
        SectionLabel("图片缓存")
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("当前占用", color = c.fg, fontSize = 13.sp)
                Text(
                    dev.wallhaven.app.data.formatBytes(cacheSizeBytes),
                    color = c.fgFaint, fontSize = 11.sp,
                )
            }
            TextButton(onClick = { showClearCacheDialog = true }) {
                Text("清空缓存", color = c.fgDim, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "缓存上限：${cacheLimitMb / 1024} GB",
            color = c.fgDim,
            fontSize = 12.sp,
        )
        // 快捷档位
        Row(
            Modifier.padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(1024, 2048, 5120, 10240).forEach { mb ->
                Chip(
                    label = if (mb >= 1024) "${mb / 1024}G" else "${mb}M",
                    selected = cacheLimitMb == mb,
                    onClick = { onCacheLimitChange(mb) },
                )
            }
        }

        Spacer(Modifier.height(28.dp))

        /* -------------------- 导入导出 -------------------- */
        SectionLabel("配置备份")
        Text(
            "导出内容包含设置、收藏、浏览记录与屏蔽词，不含缓存和已下载文件。",
            fontSize = 11.sp, color = c.fgFaint,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onExport,
                colors = ButtonDefaults.buttonColors(
                    containerColor = c.bg3, contentColor = c.fg,
                ),
            ) { Text("导出配置") }
            Button(
                onClick = onImport,
                colors = ButtonDefaults.buttonColors(
                    containerColor = c.bg3, contentColor = c.fg,
                ),
            ) { Text("导入配置") }
        }
        if (lastBackupPath.isNotBlank()) {
            Row(
                Modifier.padding(top = 6.dp).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "已导出：" + lastBackupPath.substringAfterLast('/'),
                    fontSize = 10.sp,
                    color = c.fgFaint,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "删除",
                    fontSize = 10.sp,
                    color = Color(0xFFE87373),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { showDeleteExportDialog = true }
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }

        Spacer(Modifier.height(28.dp))

        // 清空屏蔽词确认
        if (showClearBlockDialog) {
            ConfirmDialog(
                title = "清空屏蔽词？",
                body = "清空后之前被屏蔽的壁纸会重新出现在浏览页。",
                confirmText = "清空",
                onDismiss = { showClearBlockDialog = false },
                onConfirm = {
                    showClearBlockDialog = false
                    blockText = ""
                    onBlocklistChange(emptyList())
                },
            )
        }

        // 清空缓存确认
        if (showClearCacheDialog) {
            ConfirmDialog(
                title = "清空图片缓存？",
                body = "将删除本地缓存的图片，收藏与下载文件不受影响。",
                confirmText = "清空",
                onDismiss = { showClearCacheDialog = false },
                onConfirm = {
                    showClearCacheDialog = false
                    onClearCache()
                },
            )
        }

        // 删除导出文件确认
        if (showDeleteExportDialog) {
            ConfirmDialog(
                title = "删除导出文件？",
                body = "将从磁盘删除该备份，操作不可恢复。",
                confirmText = "删除",
                onDismiss = { showDeleteExportDialog = false },
                onConfirm = {
                    showDeleteExportDialog = false
                    onDeleteExport()
                },
            )
        }

        /* -------------------- 隐私开关（弱化显示） -------------------- */
        var showUnlockDialog by remember { mutableStateOf(false) }

        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable { if (!adultUnlocked) showUnlockDialog = true }
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "内容过滤",
                color = c.fgFaint.copy(alpha = 0.62f),
                fontSize = 10.5.sp,
            )
            Spacer(Modifier.weight(1f))
            Switch(
                checked = adultUnlocked,
                onCheckedChange = { want ->
                    if (want && !adultUnlocked) showUnlockDialog = true
                    else if (!want) onAdultUnlockChange(false)
                },
                modifier = Modifier.scale(0.72f),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color(0xFF121317),
                    checkedTrackColor = c.accent.copy(alpha = 0.6f),
                    uncheckedThumbColor = c.fgFaint.copy(alpha = 0.5f),
                    uncheckedTrackColor = c.bg3,
                    uncheckedBorderColor = Color.Transparent,
                ),
            )
        }

        if (showUnlockDialog) {
            UnlockDialog(
                onDismiss = { showUnlockDialog = false },
                onConfirm = {
                    showUnlockDialog = false
                    onAdultUnlockChange(true)
                },
            )
        }

        Spacer(Modifier.height(24.dp))

        /* -------------------- 关于 -------------------- */
        SectionLabel("关于")
        Column(
            Modifier
                .fillMaxWidth()
                .background(c.bg2, RoundedCornerShape(10.dp))
                .padding(14.dp),
        ) {
            InfoRow("应用", "Wallhaven for Android")
            InfoRow("版本", "1.0")
            InfoRow("开发者", "shokosa")
            InfoRow("实现", "Kotlin + Jetpack Compose")
            Spacer(Modifier.height(6.dp))
            Text(
                "所有图片版权归原作者所有。本应用仅做浏览、检索与下载转发。",
                fontSize = 11.sp, color = c.fgFaint,
            )
            Spacer(Modifier.height(12.dp))
            // GitHub 仓库入口 + 检查更新
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.bg3)
                        .clickable { onOpenUrl(dev.wallhaven.app.data.UpdateChecker.REPO_URL) }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "GitHub 仓库",
                        color = c.fg, fontSize = 12.5.sp,
                    )
                }
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.bg3)
                        .clickable(enabled = !checking) {
                            onCheckUpdate { result -> updateResult = result }
                        }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (checking) "检查中…" else "检查更新",
                        color = if (checking) c.fgFaint else c.accent,
                        fontSize = 12.5.sp,
                    )
                }
            }
        }

        // 检查更新结果
        updateResult?.let { r ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { updateResult = null },
                title = {
                    Text(
                        when (r) {
                            is dev.wallhaven.app.data.UpdateChecker.Result.Newer -> "发现新版本 ${r.latest}"
                            is dev.wallhaven.app.data.UpdateChecker.Result.UpToDate -> "已是最新版本"
                            else -> "检查更新"
                        },
                        color = c.fg, fontSize = 15.sp,
                    )
                },
                text = {
                    when (r) {
                        is dev.wallhaven.app.data.UpdateChecker.Result.Newer -> {
                            Text(
                                "当前版本 ${r.current}\\n\\n" +
                                    r.notes.take(600).ifBlank { "（无更新说明）" },
                                color = c.fgDim, fontSize = 12.sp,
                            )
                        }
                        is dev.wallhaven.app.data.UpdateChecker.Result.UpToDate -> {
                            Text(
                                "当前已是最新版本（${r.current}）。",
                                color = c.fgDim, fontSize = 12.5.sp,
                            )
                        }
                        is dev.wallhaven.app.data.UpdateChecker.Result.Failed -> {
                            Text(r.message, color = c.fgDim, fontSize = 12.5.sp)
                        }
                    }
                },
                confirmButton = {
                    if (r is dev.wallhaven.app.data.UpdateChecker.Result.Newer) {
                        Text(
                            "去下载",
                            color = c.accent, fontSize = 13.sp,
                            modifier = Modifier
                                .clickable {
                                    updateResult = null
                                    onOpenUrl(r.url)
                                }
                                .padding(8.dp),
                        )
                    } else {
                        Text(
                            "知道了",
                            color = c.fgDim, fontSize = 13.sp,
                            modifier = Modifier
                                .clickable { updateResult = null }
                                .padding(8.dp),
                        )
                    }
                },
                containerColor = c.bg2,
            )
        }
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun SectionLabel(t: String) {
    Text(
        t,
        fontSize = 10.5.sp,
        color = WhTheme.colors.fgFaint,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.9.sp,
        modifier = Modifier.padding(bottom = 8.dp),
    )
}

@Composable
private fun InfoRow(k: String, v: String) {
    val c = WhTheme.colors
    Row(Modifier.padding(vertical = 3.dp)) {
        Text(k, color = c.fgFaint, fontSize = 12.sp, modifier = Modifier.width(72.dp))
        Text(v, color = c.fgDim, fontSize = 12.sp)
    }
}

@Composable
private fun apiKeyColors() = TextFieldDefaults.colors(
    focusedContainerColor = WhTheme.colors.bg3,
    unfocusedContainerColor = WhTheme.colors.bg3,
    focusedTextColor = WhTheme.colors.fg,
    unfocusedTextColor = WhTheme.colors.fg,
    cursorColor = Accent,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
)

/**
 * 清空本地数据的二次确认。
 * 必须手动输入「确认删除」四个字才能执行，防止误触。
 */
@Composable
private fun ClearDataDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val c = WhTheme.colors
    var text by remember { mutableStateOf("") }
    val keyword = "确认删除"
    val matched = text.trim() == keyword
    val focusRequester = remember { FocusRequester() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(c.bg2)
                    .padding(20.dp),
            ) {
                Text(
                    "清空本地数据",
                    color = c.fg,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "将删除本机的收藏、浏览记录与全部设置，此操作不可恢复。",
                    color = c.fgDim,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    "请输入「$keyword」以确认",
                    color = c.fgFaint,
                    fontSize = 11.5.sp,
                )
                Spacer(Modifier.height(8.dp))

                val borderColor = when {
                    text.isEmpty() -> c.line2
                    matched -> Color(0xFF66BB6A)
                    else -> Color(0xFFE87373).copy(alpha = 0.6f)
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(10) },
                    singleLine = true,
                    placeholder = { Text(keyword, fontSize = 13.sp, color = c.fgFaint.copy(alpha = 0.5f)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                    shape = RoundedCornerShape(10.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = { if (matched) onConfirm() },
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = borderColor,
                        unfocusedBorderColor = borderColor,
                        focusedContainerColor = c.bg3,
                        unfocusedContainerColor = c.bg3,
                        focusedTextColor = c.fg,
                        unfocusedTextColor = c.fg,
                        cursorColor = Accent,
                    ),
                )

                Spacer(Modifier.height(16.dp))

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.bg3)
                            .clickable(onClick = onDismiss)
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("取消", color = c.fgDim, fontSize = 13.5.sp)
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (matched) Color(0xFFD9534F)
                                else Color(0xFFD9534F).copy(alpha = 0.22f)
                            )
                            .clickable(enabled = matched, onClick = onConfirm)
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "删除",
                            color = if (matched) Color.White else c.fgFaint,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        delay(100)
        focusRequester.requestFocus()
    }
}

/**
 * 内容过滤解锁口令。
 * 口令正确才放行，不给出任何提示信息。
 */
@Composable
private fun UnlockDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val c = WhTheme.colors
    var text by remember { mutableStateOf("") }
    val matched = text.trim().equals("sketchy", ignoreCase = true)
    val focusRequester = remember { FocusRequester() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 40.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(c.bg2)
                    .padding(20.dp),
            ) {
                Text(
                    "输入口令",
                    color = c.fg,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(24) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                    shape = RoundedCornerShape(10.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = { if (matched) onConfirm() },
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = if (matched) c.accent else c.line2,
                        unfocusedBorderColor = if (matched) c.accent else c.line2,
                        focusedContainerColor = c.bg3,
                        unfocusedContainerColor = c.bg3,
                        focusedTextColor = c.fg,
                        unfocusedTextColor = c.fg,
                        cursorColor = c.accent,
                    ),
                )

                Spacer(Modifier.height(16.dp))

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.bg3)
                            .clickable(onClick = onDismiss)
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("取消", color = c.fgDim, fontSize = 13.5.sp)
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (matched) c.accent else c.accent.copy(alpha = 0.22f)
                            )
                            .clickable(enabled = matched, onClick = onConfirm)
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "确定",
                            color = if (matched) Color(0xFF121317) else c.fgFaint,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        delay(100)
        focusRequester.requestFocus()
    }
}

/** 把多行/逗号分隔的文本解析成屏蔽词列表 */
private fun parseBlockText(text: String): List<String> =
    text.split('\n', ',', '，')
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .distinctBy { it.lowercase() }

/** 通用二次确认对话框 */
@Composable
private fun ConfirmDialog(
    title: String,
    body: String,
    confirmText: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val c = WhTheme.colors
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, color = c.fg, fontSize = 15.sp) },
        text = { Text(body, color = c.fgDim, fontSize = 12.5.sp) },
        confirmButton = {
            Text(
                confirmText,
                color = Color(0xFFE87373),
                fontSize = 13.sp,
                modifier = Modifier.clickable(onClick = onConfirm).padding(8.dp),
            )
        },
        dismissButton = {
            Text(
                "取消",
                color = c.fgDim,
                fontSize = 13.sp,
                modifier = Modifier.clickable(onClick = onDismiss).padding(8.dp),
            )
        },
        containerColor = c.bg2,
    )
}
