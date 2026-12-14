package com.gitstudio.editor.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.gitstudio.editor.data.SnapshotMeta
import com.gitstudio.editor.ui.components.EmptyHint
import com.gitstudio.editor.ui.components.Pill
import com.gitstudio.editor.ui.components.SectionCard
import com.gitstudio.editor.ui.theme.GitTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SnapshotsScreen(vm: MainViewModel, state: UiState, retention: Int) {
    val palette = GitTheme.palette
    var showCreate by remember { mutableStateOf(false) }
    var pendingRestore by remember { mutableStateOf<SnapshotMeta?>(null) }
    var pendingDelete by remember { mutableStateOf<SnapshotMeta?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? -> if (uri != null) vm.exportSnapshot(uri) }

    val exportAllLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? -> if (uri != null) vm.exportAllSnapshots(uri) }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? -> if (uri != null) vm.importSnapshot(uri) }

    if (!state.hasRepo) {
        Column(
            Modifier
                .fillMaxSize()
                .background(palette.background)
        ) {
            EmptyHint(
                "还没有打开仓库",
                "先去仓库页新建或打开一个项目，备份会跟着仓库走",
                Modifier.padding(top = 60.dp)
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(palette.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Inventory2, null, tint = palette.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("版本备份", style = MaterialTheme.typography.headlineSmall, color = palette.text)
                Spacer(Modifier.weight(1f))
                Pill("保留最近 $retention 份", palette.secondary, palette.secondarySoft)
            }
        }

        item {
            val totalBytes = state.snapshots.sumOf { it.sizeBytes }
            SectionCard(
                title = "备份总览",
                subtitle = "${state.snapshots.size} 个快照 · 占用 ${formatSize(totalBytes)}"
            ) {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(
                            Modifier
                                .weight(1f)
                                .background(palette.surfaceSunken, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                "${state.snapshots.size}",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.text
                            )
                            Text("快照份数", style = MaterialTheme.typography.bodySmall, color = palette.textTertiary)
                        }
                        Column(
                            Modifier
                                .weight(1f)
                                .background(palette.surfaceSunken, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                formatSize(totalBytes),
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.text
                            )
                            Text("占用空间", style = MaterialTheme.typography.bodySmall, color = palette.textTertiary)
                        }
                        Column(
                            Modifier
                                .weight(1f)
                                .background(palette.surfaceSunken, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                state.snapshots.firstOrNull()?.let { formatDate(it.createdAt).take(10) } ?: "—",
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.text
                            )
                            Text("最近备份", style = MaterialTheme.typography.bodySmall, color = palette.textTertiary)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "整套仓库（含 .git）打包，带 SHA-256 校验；切换分支、拉取、恢复前都会自动留一份。",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { showCreate = true },
                            enabled = state.hasRepo,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.primary)
                        ) {
                            Icon(Icons.Outlined.CloudUpload, null, Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("立即备份")
                        }
                        OutlinedButton(
                            onClick = { importLauncher.launch(arrayOf("application/zip", "*/*")) },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Outlined.Download, null, Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("导入")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { exportAllLauncher.launch("gitstudio-snapshots.zip") },
                            enabled = state.snapshots.isNotEmpty(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Outlined.Download, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("导出全部", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { vm.verifyAllSnapshots() },
                            enabled = state.snapshots.isNotEmpty(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Outlined.CheckCircle, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("校验全部", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        items(state.snapshots, key = { it.id }) { meta ->
            SnapshotRow(
                meta = meta,
                onRestore = { pendingRestore = meta },
                onVerify = { vm.verifySnapshot(meta) },
                onDelete = { pendingDelete = meta },
                onExport = {
                    exportLauncher.launch("${meta.label.replace(' ', '_')}.zip")
                }
            )
        }

        if (state.snapshots.isEmpty()) {
            item { EmptyHint("还没有快照", "点「立即备份」保存当前完整状态") }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }

    if (showCreate) {
        var label by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("新建快照") },
            text = {
                Column {
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it },
                        label = { Text("备注（可空）") },
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "自动附带你当前的提交数与文件清单。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.createSnapshot(label)
                    showCreate = false
                }) { Text("备份") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("取消") } }
        )
    }

    pendingRestore?.let { meta ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text("恢复到这个快照？") },
            text = {
                Text(
                    "当前工作区会先自动备份一份，再整体替换为「${meta.label}」。\n" +
                        "未保存的编辑内容会丢失。"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.restoreSnapshot(meta)
                    pendingRestore = null
                }) { Text("恢复") }
            },
            dismissButton = { TextButton(onClick = { pendingRestore = null }) { Text("取消") } }
        )
    }

    pendingDelete?.let { meta ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除快照？") },
            text = { Text("「${meta.label}」将被永久删除。") },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteSnapshot(meta)
                    pendingDelete = null
                }) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("取消") } }
        )
    }
}

@Composable
private fun SnapshotRow(
    meta: SnapshotMeta,
    onRestore: () -> Unit,
    onVerify: () -> Unit,
    onDelete: () -> Unit,
    onExport: () -> Unit
) {
    val palette = GitTheme.palette
    Column(
        Modifier
            .fillMaxWidth()
            .background(palette.surface, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(meta.label, style = MaterialTheme.typography.titleSmall, color = palette.text)
                Text(
                    "${formatDate(meta.createdAt)} · ${meta.fileCount} 文件 · ${formatSize(meta.sizeBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textTertiary
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.CheckCircle,
                    null,
                    tint = palette.secondary,
                    modifier = Modifier.size(11.dp)
                )
                Spacer(Modifier.width(3.dp))
                Text("SHA-256", fontSize = 10.sp, color = palette.secondary)
            }
        }
        if (meta.note.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(meta.note, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Pill("${meta.commitCount} 提交", palette.primaryDeep, palette.primarySoft)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onVerify, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Outlined.CheckCircle, "校验", tint = palette.secondary, modifier = Modifier.size(17.dp))
            }
            IconButton(onClick = onExport, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Outlined.Download, "导出", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onRestore, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Outlined.Restore, "恢复", tint = palette.primary, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Outlined.DeleteOutline, "删除", tint = palette.textTertiary, modifier = Modifier.size(18.dp))
            }
        }
    }
}

private fun formatDate(ts: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(ts))

private fun formatSize(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> "%.1f MB".format(bytes / 1024.0 / 1024.0)
    bytes >= 1024 -> "${bytes / 1024} KB"
    else -> "$bytes B"
}