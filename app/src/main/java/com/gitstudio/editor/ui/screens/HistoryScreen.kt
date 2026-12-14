package com.gitstudio.editor.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gitstudio.editor.MainViewModel
import com.gitstudio.editor.UiState
import com.gitstudio.editor.data.CommitInfo
import com.gitstudio.editor.ui.components.EmptyHint
import com.gitstudio.editor.ui.components.Pill
import com.gitstudio.editor.ui.theme.GitTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(vm: MainViewModel, state: UiState) {
    val palette = GitTheme.palette
    var selected by remember { mutableStateOf<CommitInfo?>(null) }
    var query by remember { mutableStateOf("") }
    val commits = remember(state.commits, query) {
        if (query.isBlank()) state.commits
        else state.commits.filter {
            it.summary.contains(query, true) ||
                it.author.contains(query, true) ||
                it.sha.startsWith(query, true)
        }
    }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboard = LocalClipboardManager.current

    if (!state.hasRepo) {
        EmptyHint("还没有仓库", "打开仓库后这里会显示提交历史", Modifier.fillMaxSize())
        return
    }

    Column(Modifier.fillMaxSize().background(palette.background)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.History, null, tint = palette.primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("提交历史", style = MaterialTheme.typography.headlineSmall, color = palette.text)
            Spacer(Modifier.weight(1f))
            Pill("${state.commitCount} 次提交", palette.primaryDeep, palette.primarySoft)
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("按描述、作者或 SHA 过滤") },
            leadingIcon = { Icon(Icons.Outlined.Search, null, Modifier.size(18.dp)) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Outlined.Close, "清空", Modifier.size(16.dp))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
        )
        Spacer(Modifier.height(8.dp))

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            items(commits, key = { it.sha }) { commit ->
                CommitTimelineRow(commit) { selected = commit }
            }
            if (commits.isEmpty()) {
                item {
                    EmptyHint(
                        if (query.isBlank()) "还没有提交" else "没有匹配的提交",
                        if (query.isBlank()) "去「更改」页完成第一次提交" else "换个关键词试试"
                    )
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (selected != null) {
        val commit = selected!!
        ModalBottomSheet(
            onDismissRequest = { selected = null },
            sheetState = sheet,
            containerColor = palette.surface
        ) {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Text(commit.summary, style = MaterialTheme.typography.titleMedium, color = palette.text)
                Spacer(Modifier.height(10.dp))
                InfoRow("提交", commit.sha, mono = true)
                InfoRow("作者", "${commit.author} <${commit.email}>")
                InfoRow("时间", formatFull(commit.timeSeconds))
                Spacer(Modifier.height(16.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            vm.switchBranch(commit.sha)
                            selected = null
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.primary)
                    ) {
                        Icon(Icons.Outlined.Restore, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("检出此版本", fontSize = 13.sp)
                    }
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString(commit.sha))
                        vm.showMessage("已复制提交哈希")
                    }) {
                        Icon(Icons.Outlined.ContentCopy, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("复制", fontSize = 13.sp)
                    }
                    TextButton(onClick = {
                        vm.createTag("v" + commit.shortSha, "")
                        selected = null
                    }) {
                        Icon(Icons.Outlined.Label, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("打标签", fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(28.dp))
            }
        }
    }
}

@Composable
private fun CommitTimelineRow(commit: CommitInfo, onClick: () -> Unit) {
    val palette = GitTheme.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 10.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(10.dp)
                    .background(palette.primary, CircleShape)
            )
            Box(
                Modifier
                    .width(1.dp)
                    .height(42.dp)
                    .background(palette.divider)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                commit.summary.ifBlank { "(无提交信息)" },
                style = MaterialTheme.typography.bodyMedium,
                color = palette.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    commit.shortSha,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = palette.primary
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "${commit.author} · ${formatShort(commit.timeSeconds)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textTertiary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String, mono: Boolean = false) {
    val palette = GitTheme.palette
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textTertiary,
            modifier = Modifier.width(52.dp)
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
            color = palette.textSecondary,
            modifier = Modifier.weight(1f)
        )
    }
}

private fun formatShort(seconds: Long): String {
    if (seconds <= 0) return "未知"
    return SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(seconds * 1000))
}

private fun formatFull(seconds: Long): String {
    if (seconds <= 0) return "未知"
    return SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(seconds * 1000))
}
