package com.gitstudio.editor.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gitstudio.editor.MainViewModel
import com.gitstudio.editor.UiState
import com.gitstudio.editor.data.IgnorePresets
import com.gitstudio.editor.ui.components.EmptyHint
import com.gitstudio.editor.ui.components.GlassPanel
import com.gitstudio.editor.ui.components.Pill
import com.gitstudio.editor.ui.theme.GitTheme

/**
 * 拦截规则：直接编辑仓库根目录的 .gitignore。
 * 命中的文件不会出现在「更改」页，也就不会被误提交。
 */
@Composable
fun RulesScreen(vm: MainViewModel, state: UiState) {
    val palette = GitTheme.palette
    var lines by remember(state.repoPath) { mutableStateOf(vm.readIgnoreLines()) }
    var input by remember { mutableStateOf("") }
    var dirty by remember { mutableStateOf(false) }

    if (!state.hasRepo) {
        EmptyHint(
            "还没有打开仓库",
            "规则是跟着仓库走的，先打开一个项目",
            Modifier.fillMaxSize(),
            Icons.Outlined.Block
        )
        return
    }

    fun persist(next: List<String>) {
        lines = next
        dirty = true
    }

    Column(Modifier.fillMaxSize().background(palette.background)) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                GlassPanel(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Block, null, tint = palette.primary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("拦截规则", style = MaterialTheme.typography.titleMedium, color = palette.text)
                            Spacer(Modifier.weight(1f))
                            Pill("${lines.count { it.isNotBlank() && !it.startsWith("#") }} 条", palette.primaryDeep, palette.primarySoft)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "命中规则的文件不会进入「更改」页，也不会被暂存。保存后立即重新扫描。",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = input,
                                onValueChange = { input = it },
                                placeholder = { Text("例如 build/ 或 *.log") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    val rule = input.trim()
                                    if (rule.isNotEmpty()) {
                                        persist(lines + rule)
                                        input = ""
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                enabled = input.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Icon(Icons.Outlined.Add, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("添加", fontSize = 12.sp)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("常用模板", style = MaterialTheme.typography.labelSmall, color = palette.textTertiary)
                        Spacer(Modifier.height(6.dp))
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IgnorePresets.names.take(3).forEach { name ->
                                PresetChip(name, Modifier.weight(1f)) {
                                    persist((lines + IgnorePresets.body(name).lines()).distinct())
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IgnorePresets.names.drop(3).forEach { name ->
                                PresetChip(name, Modifier.weight(1f)) {
                                    persist((lines + IgnorePresets.body(name).lines()).distinct())
                                }
                            }
                        }
                    }
                }
            }

            if (lines.isEmpty()) {
                item { EmptyHint("还没有规则", "上面输入一条，或者直接用模板", icon = Icons.Outlined.Block) }
            }

            itemsIndexed(lines) { index, line ->
                val comment = line.trimStart().startsWith("#")
                val blank = line.isBlank()
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(
                            if (blank) palette.surfaceSunken.copy(alpha = 0.4f) else palette.surface,
                            RoundedCornerShape(12.dp)
                        )
                        .border(1.dp, palette.divider.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (blank) " " else line,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = if (comment) palette.textTertiary else palette.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { persist(lines.filterIndexed { i, _ -> i != index }) },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(Icons.Outlined.Close, "移除", tint = palette.textTertiary, modifier = Modifier.size(15.dp))
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (dirty) "有未保存的修改" else "已同步到 .gitignore",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (dirty) palette.warning else palette.textTertiary,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        vm.saveIgnoreLines(lines)
                        dirty = false
                    },
                    enabled = dirty,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary)
                ) {
                    Icon(Icons.Outlined.Save, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("保存规则")
                }
            }
        }
    }
}

@Composable
private fun PresetChip(name: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val palette = GitTheme.palette
    Box(
        modifier
            .fillMaxWidth()
            .background(palette.surfaceSunken, RoundedCornerShape(10.dp))
            .border(1.dp, palette.divider.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(name, fontSize = 11.5.sp, color = palette.textSecondary, maxLines = 1)
    }
}