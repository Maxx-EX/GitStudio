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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gitstudio.editor.ConflictHunk
import com.gitstudio.editor.MainViewModel
import com.gitstudio.editor.UiState
import com.gitstudio.editor.ui.theme.GitTheme

/**
 * 冲突处理：把每个 hunk 摊开，让人自己决定保留哪一边。
 * 手机上比在编辑器里手动删三行标记安全得多。
 */
@Composable
fun ConflictsScreen(
    vm: MainViewModel,
    state: UiState,
    onOpenFile: (String) -> Unit
) {
    val palette = GitTheme.palette

    LaunchedEffect(state.repoPath) {
        if (state.repoPath.isNotBlank() && state.conflictHunks.isEmpty()) vm.loadConflicts()
    }

    Scaffold(containerColor = palette.background) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("冲突", style = MaterialTheme.typography.headlineSmall, color = palette.text)
                Spacer(Modifier.width(8.dp))
                if (state.conflictsBusy) {
                    CircularProgressIndicator(Modifier.height(14.dp).width(14.dp), strokeWidth = 1.5.dp, color = palette.primaryDeep)
                }
                Spacer(Modifier.weight(1f))
                Text(
                    "${state.conflictHunks.size} 处",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textTertiary
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "重扫",
                    fontSize = 12.sp,
                    color = palette.primaryDeep,
                    modifier = Modifier
                        .clickable { vm.loadConflicts() }
                        .padding(4.dp)
                )
            }

            if (state.conflictHunks.isEmpty()) {
                Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
                    Text(
                        if (state.conflictsBusy) "正在扫描冲突…" else "没有冲突标记",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.text
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "拉取、合并之后如果文件里出现 <<<<<<< 这样的标记，这里会逐处列出来。",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    Spacer(Modifier.height(14.dp))
                    OutlinedButton(onClick = { vm.loadConflicts() }) { Text("重新扫描", color = palette.primaryDeep) }
                }
            } else {
                val grouped = state.conflictHunks.groupBy { it.file }
                LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                    grouped.forEach { (file, hunks) ->
                        item(key = "file-$file") {
                            Column(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp)) {
                                Text(
                                    file,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.5.sp,
                                    color = palette.text,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(6.dp))
                                Row {
                                    Text(
                                        "打开文件",
                                        fontSize = 11.sp,
                                        color = palette.primaryDeep,
                                        modifier = Modifier
                                            .clickable { onOpenFile(file) }
                                            .padding(end = 16.dp)
                                    )
                                    Text(
                                        "整份保留本地",
                                        fontSize = 11.sp,
                                        color = palette.primaryDeep,
                                        modifier = Modifier
                                            .clickable { vm.resolveAllInFile(file, true) }
                                            .padding(end = 16.dp)
                                    )
                                    Text(
                                        "整份保留远端",
                                        fontSize = 11.sp,
                                        color = palette.textSecondary,
                                        modifier = Modifier.clickable { vm.resolveAllInFile(file, false) }
                                    )
                                }
                            }
                        }
                        items(hunks, key = { "$file-${it.index}" }) { hunk ->
                            HunkCard(
                                hunk = hunk,
                                onKeepOurs = { vm.resolveHunk(file, hunk.index, true) },
                                onKeepTheirs = { vm.resolveHunk(file, hunk.index, false) }
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                    item { Spacer(Modifier.height(20.dp)) }
                }
            }
        }
    }
}

@Composable
private fun HunkCard(
    hunk: ConflictHunk,
    onKeepOurs: () -> Unit,
    onKeepTheirs: () -> Unit
) {
    val palette = GitTheme.palette
    Column(
        Modifier
            .fillMaxWidth()
            .background(palette.surface, RoundedCornerShape(12.dp))
            .padding(10.dp)
    ) {
        Text(
            "第 ${hunk.index + 1} 处 · 起始第 ${hunk.startLine} 行",
            fontSize = 10.sp,
            color = palette.textTertiary
        )
        Spacer(Modifier.height(6.dp))
        SideBlock("本地", hunk.ours, palette.primarySoft, palette.text)
        Spacer(Modifier.height(6.dp))
        SideBlock("远端", hunk.theirs, palette.warningBg, palette.text)
        Spacer(Modifier.height(8.dp))
        Row {
            Button(
                onClick = onKeepOurs,
                colors = ButtonDefaults.buttonColors(containerColor = palette.primary, contentColor = androidx.compose.ui.graphics.Color.White),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) { Text("保留本地", fontSize = 11.sp) }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = onKeepTheirs,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) { Text("保留远端", fontSize = 11.sp, color = palette.primaryDeep) }
        }
    }
}

@Composable
private fun SideBlock(label: String, lines: List<String>, bg: androidx.compose.ui.graphics.Color, fg: androidx.compose.ui.graphics.Color) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(bg, RoundedCornerShape(8.dp))
            .padding(8.dp)
    ) {
        Text(label, fontSize = 9.5.sp, color = fg.copy(alpha = 0.7f))
        Spacer(Modifier.height(3.dp))
        Text(
            if (lines.isEmpty()) "(空)" else lines.take(8).joinToString("\n") + if (lines.size > 8) "\n… 还有 ${lines.size - 8} 行" else "",
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            lineHeight = 14.sp,
            color = fg
        )
    }
}