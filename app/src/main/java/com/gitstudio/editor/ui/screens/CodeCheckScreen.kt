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
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gitstudio.editor.CodeIssue
import com.gitstudio.editor.MainViewModel
import com.gitstudio.editor.UiState
import com.gitstudio.editor.data.AiAction
import com.gitstudio.editor.ui.components.EmptyHint
import com.gitstudio.editor.ui.components.GlassPanel
import com.gitstudio.editor.ui.components.Pill
import com.gitstudio.editor.ui.theme.GitTheme

/**
 * 项目体检：本地先跑一遍括号/引号/缩进检查，再可以把整仓库画像交给助手做架构分析。
 * 两件事放在同一页，省得在好几个入口之间来回跳。
 */
@Composable
fun CodeCheckScreen(
    vm: MainViewModel,
    state: UiState,
    onOpenFile: (String) -> Unit,
    onOpenAi: () -> Unit
) {
    val palette = GitTheme.palette
    val grouped = state.codeIssues.groupBy { it.path }

    Column(Modifier.fillMaxSize().background(palette.background)) {
        GlassPanel(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            corner = 18.dp
        ) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.FactCheck, null, tint = palette.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("代码体检", style = MaterialTheme.typography.titleSmall, color = palette.text)
                    Spacer(Modifier.weight(1f))
                    Pill(
                        if (state.codeIssues.isEmpty()) "未发现" else "${state.codeIssues.size} 处",
                        if (state.codeIssues.isEmpty()) palette.secondary else palette.danger,
                        palette.surfaceSunken
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "括号配对、字符串闭合、块注释、Python 缩进混用；单文件 20 万字符以内。",
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.sp,
                    color = palette.textTertiary
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { vm.scanCode() },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        if (state.codeChecking) {
                            CircularProgressIndicator(
                                Modifier.size(14.dp),
                                color = palette.surface,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Outlined.PlayArrow, null, Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(5.dp))
                        Text(if (state.codeChecking) "扫描中" else "开始扫描", fontSize = 12.5.sp)
                    }
                    OutlinedButton(
                        onClick = { onOpenAi() },
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, palette.divider),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        Icon(Icons.Outlined.AutoAwesome, null, tint = palette.primaryDeep, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("让助手分析", fontSize = 12.5.sp, color = palette.text)
                    }
                }
            }
        }

        if (state.codeIssues.isEmpty()) {
            EmptyHint(
                "还没有扫描结果",
                if (state.codeChecking) "正在逐个文件检查…" else "点「开始扫描」跑一遍，Android 项目通常几秒完成",
                Modifier.fillMaxSize(),
                Icons.Outlined.FactCheck
            )
            return@Column
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            grouped.forEach { (path, issues) ->
                item(key = "h-$path") {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onOpenFile(path) }
                            .padding(top = 8.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            path,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.5.sp,
                            color = palette.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(6.dp))
                        Pill("${issues.size}", palette.danger, palette.surfaceSunken)
                    }
                }
                items(issues, key = { "$path-${it.line}-${it.message}" }) { issue ->
                    IssueRow(issue) { onOpenFile(issue.path) }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun IssueRow(issue: CodeIssue, onClick: () -> Unit) {
    val palette = GitTheme.palette
    Row(
        Modifier
            .fillMaxWidth()
            .background(palette.surface, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "L${issue.line}",
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            color = palette.textTertiary,
            modifier = Modifier.width(46.dp)
        )
        Text(
            issue.message,
            style = MaterialTheme.typography.bodySmall,
            color = palette.text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

/** 项目体检页的入口动作：把仓库画像发给助手 */
fun analyzeProject(vm: MainViewModel) {
    vm.aiQuick(AiAction.PROJECT)
}