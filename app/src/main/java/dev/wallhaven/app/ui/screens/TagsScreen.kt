package dev.wallhaven.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.wallhaven.app.data.Tag
import dev.wallhaven.app.ui.TagState
import dev.wallhaven.app.ui.components.Chip
import dev.wallhaven.app.ui.theme.Accent
import dev.wallhaven.app.ui.theme.WhTheme
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.draw.clip

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagsScreen(
    state: TagState,
    tagHistory: List<String>,
    onLoad: (String) -> Unit,
    onSearch: (String) -> Unit,
    onTagClick: (Tag) -> Unit,
    onCategoryClick: (String) -> Unit,
    onRemoveTagHistory: (String) -> Unit,
    onClearTagHistory: () -> Unit,
) {
    val c = WhTheme.colors
    var q by remember { mutableStateOf("") }

    val types = listOf(
        "latest" to "最新",
        "popular" to "当前热门",
        "viewed" to "最多浏览",
        "tagged" to "最多标记",
        "subs" to "最多订阅",
    )

    Column(Modifier.fillMaxSize().background(c.bg)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("标签库", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = c.fg)
                Text(
                    "按热度、浏览量或订阅数浏览",
                    fontSize = 11.sp, color = c.fgFaint,
                )
            }
        }

        TextField(
            value = q,
            onValueChange = { q = it },
            placeholder = { Text("搜索标签…", fontSize = 12.sp) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            shape = RoundedCornerShape(8.dp),
            leadingIcon = { Icon(Icons.Filled.Search, null, tint = c.fgFaint, modifier = Modifier.size(18.dp)) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch(q) }),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = c.bg3,
                unfocusedContainerColor = c.bg3,
                focusedTextColor = c.fg,
                unfocusedTextColor = c.fg,
                cursorColor = Accent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
        )

        // 标签搜索历史（与主页搜索历史区分，单独一份）
        if (tagHistory.isNotEmpty() && q.isBlank()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .padding(bottom = 6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "标签搜索历史",
                        color = c.fgFaint,
                        fontSize = 10.5.sp,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        "清空",
                        color = c.fgFaint,
                        fontSize = 10.5.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onClearTagHistory)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                FlowRow(
                    Modifier.padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    tagHistory.take(12).forEach { h ->
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(c.bg3)
                                .clickable { q = h; onSearch(h) }
                                .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(h, color = c.fgDim, fontSize = 11.5.sp)
                            Spacer(Modifier.width(2.dp))
                            Icon(
                                Icons.Filled.Close,
                                "删除",
                                tint = c.fgFaint,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable { onRemoveTagHistory(h) }
                                    .padding(4.dp),
                            )
                        }
                    }
                }
            }
        }

        FlowRow(
            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            types.forEach { (key, label) ->
                Chip(
                    label = label,
                    selected = state.type == key && state.query.isBlank(),
                    small = true,
                    onClick = { onLoad(key) },
                )
            }
        }

        if (state.categories.isNotEmpty() && state.query.isBlank()) {
            FlowRow(
                Modifier.padding(horizontal = 14.dp).padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                state.categories.forEach { cat ->
                    Box(
                        Modifier
                            .background(c.bg3, RoundedCornerShape(999.dp))
                            .clickable { onCategoryClick(cat.name) }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            "${cat.name} ${cat.count}",
                            fontSize = 11.sp,
                            color = c.fgDim,
                        )
                    }
                }
            }
        }

        when {
            state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Accent, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
            }
            state.error != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("加载失败：${state.error}", color = Color(0xFFE87373), fontSize = 12.sp)
            }
            else -> LazyColumn(
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.tags, key = { it.id }) { t ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(c.bg2, RoundedCornerShape(8.dp))
                            .clickable { onTagClick(t) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(t.name, color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text(
                                t.category.ifBlank { "未分类" },
                                color = c.fgFaint, fontSize = 11.sp,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                "${t.wallpapers} 张",
                                color = c.fgDim, fontSize = 11.5.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}
