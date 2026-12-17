package com.gitstudio.editor.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.gitstudio.editor.ui.components.EmptyHint
import com.gitstudio.editor.ui.components.Pill
import com.gitstudio.editor.ui.theme.GitTheme

@Composable
fun BranchesScreen(vm: MainViewModel, state: UiState) {
    val palette = GitTheme.palette
    var showCreate by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<String?>(null) }

    Scaffold(
        containerColor = palette.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreate = true },
                containerColor = palette.primary,
                contentColor = androidx.compose.ui.graphics.Color.White
            ) {
                Icon(Icons.Outlined.Add, "新建分支")
            }
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.AccountTree, null, tint = palette.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("分支", style = MaterialTheme.typography.headlineSmall, color = palette.text)
                Spacer(Modifier.weight(1f))
                val unpushed = vm.hasUnpushedFor(state.repoPath)
                if (unpushed) {
                    Text(
                        "当前分支有未推送提交",
                        fontSize = 10.sp,
                        color = palette.warning,
                        modifier = Modifier
                            .background(palette.warningBg, RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    "${state.branches.size} 个",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textTertiary
                )
            }

            val normalBranches = state.branches.filterNot { it.name.startsWith("backup/") }
            val backupBranches = state.branches.filter { it.name.startsWith("backup/") }

            LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp)) {
                items(normalBranches, key = { it.name }) { branch ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .background(
                                if (branch.isHead) palette.primarySoft.copy(alpha = 0.6f)
                                else palette.surface,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { vm.switchBranch(branch.name) }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (branch.isHead) {
                            Icon(
                                Icons.Outlined.Check,
                                null,
                                tint = palette.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                branch.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (branch.isHead) palette.primaryDeep else palette.text
                            )
                            Text(
                                branch.sha.take(10),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.5.sp,
                                color = palette.textTertiary
                            )
                            if (branch.isHead && !state.remoteSlug.isNullOrBlank()) {
                                val remoteSha = state.remoteSha
                                val note = when {
                                    remoteSha.isBlank() -> "远端 ${state.remoteSlug}：还没取到"
                                    remoteSha == branch.sha -> "与 ${state.remoteSlug} 同步"
                                    else -> "远端 ${state.remoteSlug} 在 ${remoteSha.take(7)}"
                                }
                                Text(
                                    note,
                                    fontSize = 9.5.sp,
                                    color = if (remoteSha == branch.sha) palette.secondary else palette.warning
                                )
                            }
                        }
                        if (branch.isHead) {
                            Pill("当前", palette.primaryDeep, palette.primarySoft)
                        } else {
                            IconButton(
                                onClick = { pendingDelete = branch.name },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    "删除",
                                    tint = palette.textTertiary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }
                if (state.branches.isEmpty()) {
                    item { EmptyHint("还没有分支", "创建一次提交后会自动生成 main 分支") }
                }
                if (backupBranches.isNotEmpty()) {
                    item {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Outlined.History,
                                null,
                                tint = palette.textTertiary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "更新前的自动备份",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textTertiary
                            )
                        }
                    }
                    items(backupBranches, key = { it.name }) { branch ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .background(palette.surfaceSunken.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                                .clickable { vm.switchBranch(branch.name) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    branch.name.removePrefix("backup/"),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.text
                                )
                                Text(
                                    branch.sha.take(10),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.5.sp,
                                    color = palette.textTertiary
                                )
                            }
                            Pill("恢复", palette.accent, palette.accentSoft)
                            Spacer(Modifier.width(4.dp))
                            IconButton(
                                onClick = { pendingDelete = branch.name },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    "删除",
                                    tint = palette.textTertiary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(90.dp)) }
            }
        }
    }

    if (showCreate) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("新建分支") },
            text = {
                Column {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("分支名，例如 feature/editor") },
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "将基于当前分支 ${state.branch} 的最新提交创建。",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textTertiary
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = name.trim()
                    if (clean.isNotEmpty()) vm.createBranch(clean)
                    showCreate = false
                }) { Text("创建") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("取消") } }
        )
    }

    pendingDelete?.let { name ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除分支 $name？") },
            text = { Text("该分支的引用会被删除，提交对象仍保留在本地对象库中。") },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteBranch(name)
                    pendingDelete = null
                }) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("取消") } }
        )
    }
}