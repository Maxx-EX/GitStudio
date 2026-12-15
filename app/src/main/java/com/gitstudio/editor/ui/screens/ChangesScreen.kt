package com.gitstudio.editor.ui.screens

import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.MergeType
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gitstudio.editor.MainViewModel
import com.gitstudio.editor.UiState
import com.gitstudio.editor.data.FileChange
import com.gitstudio.editor.ui.components.DiffView
import com.gitstudio.editor.ui.components.EmptyHint
import com.gitstudio.editor.ui.components.FileChangeRow
import com.gitstudio.editor.ui.components.SectionCard
import com.gitstudio.editor.ui.theme.GitTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChangesScreen(vm: MainViewModel, state: UiState, fontSize: Int) {
    val palette = GitTheme.palette
    val message = state.commitDraft
    var amend by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<FileChange?>(null) }
    var confirmDiscardAll by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    LaunchedEffect(selected) {
        selected?.let { vm.loadDiff(it.path, it.isStaged) }
    }

    if (!state.hasRepo) {
        EmptyHint(
            "还没有打开仓库",
            "请先在「仓库」页新建或克隆一个仓库",
            Modifier.fillMaxSize()
        )
        return
    }

    Column(Modifier.fillMaxSize().background(palette.background)) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionCard(
                    title = "提交",
                    subtitle = when {
                        state.stagedCount > 0 -> "已暂存 ${state.stagedCount} 个文件"
                        state.changedCount > 0 -> "有 ${state.changedCount} 个改动，提交时自动全部暂存"
                        else -> "暂存区为空"
                    }
                ) {
                    Column {
                        OutlinedTextField(
                            value = message,
                            onValueChange = { vm.setCommitDraft(it) },
                            placeholder = { Text("描述这次改动，例如：修复编辑器行号错位") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 84.dp),
                            shape = RoundedCornerShape(12.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = { vm.aiGenerateCommitMessage() },
                                enabled = state.changedCount > 0 && !state.aiBusy,
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.AutoAwesome,
                                    null,
                                    tint = palette.primaryDeep,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("生成", fontSize = 12.sp, color = palette.primaryDeep)
                            }
                            Spacer(Modifier.width(4.dp))
                            Switch(checked = amend, onCheckedChange = { amend = it })
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "修正上一次提交",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                            Spacer(Modifier.weight(1f))
                            Button(
                                onClick = { vm.commit(message, amend) },
                                enabled = state.changedCount > 0 && message.isNotBlank() && !state.loading,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Icon(Icons.Outlined.Check, null, Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("提交")
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        // 一条流水线：提交完直接推，远程没有就顺手建
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.primary.copy(alpha = 0.06f))
                                .clickable(
                                    enabled = state.changedCount > 0 &&
                                        message.isNotBlank() && !state.loading
                                ) { vm.commitAndPush(message, amend) }
                                .padding(vertical = 9.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Outlined.ArrowUpward,
                                null,
                                tint = if (state.changedCount > 0 && message.isNotBlank())
                                    palette.primaryDeep else palette.textTertiary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "提交并推送到远程",
                                fontSize = 12.5.sp,
                                color = if (state.changedCount > 0 && message.isNotBlank())
                                    palette.primaryDeep else palette.textTertiary
                            )
                        }
                    }
                }
            }

            item {
                SectionCard(
                    title = "已暂存",
                    subtitle = "${state.changes.count { it.isStaged }} 个文件将进入下一次提交"
                ) {
                    val staged = state.changes.filter { it.isStaged }
                    if (staged.isEmpty()) {
                        Text(
                            "还没有暂存文件。点右侧 + 号把改动加入暂存区。",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textTertiary
                        )
                    } else {
                        Column {
                            staged.forEach { change ->
                                FileChangeRow(
                                    change = change,
                                    onClick = { selected = change },
                                    onStage = { vm.stage(change.path) },
                                    onUnstage = { vm.unstage(change.path) },
                                    onDiscard = { vm.discard(change.path) }
                                )
                            }
                        }
                    }
                }
            }

            item {
                SectionCard(
                    title = "工作区改动",
                    subtitle = "${state.changes.count { !it.isStaged }} 个文件未暂存",
                    trailing = {
                        if (state.changes.any { !it.isStaged }) {
                            TextButton(onClick = { confirmDiscardAll = true }) {
                                Text("全部还原", fontSize = 12.sp, color = palette.danger)
                            }
                        }
                    }
                ) {
                    val unstaged = state.changes.filter { !it.isStaged }
                    if (unstaged.isEmpty()) {
                        Text(
                            "工作区是干净的。",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textTertiary
                        )
                    } else {
                        Column {
                            unstaged.forEach { change ->
                                FileChangeRow(
                                    change = change,
                                    onClick = { selected = change },
                                    onStage = { vm.stage(change.path) },
                                    onUnstage = { vm.unstage(change.path) },
                                    onDiscard = { vm.discard(change.path) }
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.MergeType, null, tint = palette.textTertiary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                state.branch,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                color = palette.textSecondary
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { vm.push() }) {
                Icon(Icons.Outlined.ArrowUpward, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("推送")
            }
        }
    }

    if (confirmDiscardAll) {
        AlertDialog(
            onDismissRequest = { confirmDiscardAll = false },
            title = { Text("还原全部未暂存改动？") },
            text = { Text("这些文件会回到上一次提交的状态，改动无法找回。已暂存的内容不受影响。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscardAll = false
                    vm.discardAll()
                }) { Text("还原") }
            },
            dismissButton = { TextButton(onClick = { confirmDiscardAll = false }) { Text("取消") } }
        )
    }

    if (selected != null) {
        ModalBottomSheet(
            onDismissRequest = { selected = null },
            sheetState = sheetState,
            containerColor = palette.surface
        ) {
            val change = selected!!
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text(
                    change.path,
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.text
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (change.isStaged) "已暂存差异 · HEAD ↔ 索引" else "未暂存差异 · 索引 ↔ 工作区",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textTertiary
                )
                Spacer(Modifier.height(12.dp))
                DiffView(
                    diff = state.diffs["${change.path}|${change.isStaged}"].orEmpty(),
                    fontSize = fontSize.coerceAtLeast(11) - 1,
                    modifier = Modifier.heightIn(max = 420.dp)
                )
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}