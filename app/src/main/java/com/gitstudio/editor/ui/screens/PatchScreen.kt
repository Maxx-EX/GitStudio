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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.gitstudio.editor.MainViewModel
import com.gitstudio.editor.UiState
import com.gitstudio.editor.core.FileOp
import com.gitstudio.editor.core.OpAction
import com.gitstudio.editor.ui.components.EmptyHint
import com.gitstudio.editor.ui.components.GlassPanel
import com.gitstudio.editor.ui.components.Pill
import com.gitstudio.editor.ui.theme.GitTheme

/**
 * 改造面板：左边一步步行进的过程，下面是可以逐条确认的文件改动。
 * 应用前不会写盘，误点也有「清空」兜底。
 */
@Composable
fun PatchScreen(
    vm: MainViewModel,
    state: UiState,
    onClose: () -> Unit
) {
    val palette = GitTheme.palette
    var preview by remember { mutableStateOf<FileOp?>(null) }

    Column(Modifier.fillMaxSize().background(palette.background)) {
        GlassPanel(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            corner = 18.dp
        ) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.AutoFixHigh,
                        null,
                        tint = palette.primaryDeep,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("改造过程", style = MaterialTheme.typography.titleSmall, color = palette.text)
                    Spacer(Modifier.weight(1f))
                    if (state.aiOpsBusy) {
                        CircularProgressIndicator(
                            Modifier.size(14.dp),
                            color = palette.primary,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    if (state.aiOps.isNotEmpty()) {
                        Pill("${state.aiOps.size} 个文件", palette.primaryDeep, palette.primarySoft)
                    }
                }
                Spacer(Modifier.height(8.dp))

                if (state.aiOpLog.isEmpty()) {
                    Text(
                        "还没有开始。回到助手页，在输入框写清楚要改什么，比如「拆掉 MainViewModel 里重复的刷新逻辑」，再点「改项目」。",
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 11.5.sp,
                        color = palette.textTertiary
                    )
                } else {
                    state.aiOpLog.forEach { line ->
                        Text(
                            line,
                            fontSize = 11.5.sp,
                            fontFamily = FontFamily.Monospace,
                            color = when {
                                line.startsWith("✗") || line.startsWith("⚠") -> palette.danger
                                line.startsWith("✓") || line.startsWith("⑤") -> palette.secondary
                                else -> palette.textSecondary
                            },
                            modifier = Modifier.padding(vertical = 1.dp)
                        )
                    }
                }

                if (state.aiOpSummary.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        state.aiOpSummary,
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 11.5.sp,
                        color = palette.text,
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (state.aiOps.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { vm.applyAiOps() },
                            enabled = !state.aiOpsBusy,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp)
                        ) {
                            Icon(Icons.Outlined.CheckCircle, null, Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("应用全部", fontSize = 12.5.sp)
                        }
                        OutlinedButton(
                            onClick = { vm.clearAiOps() },
                            enabled = !state.aiOpsBusy,
                            shape = RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, palette.divider),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp)
                        ) {
                            Text("清空", fontSize = 12.5.sp, color = palette.textSecondary)
                        }
                        TextButton(onClick = onClose) { Text("返回", color = palette.primaryDeep) }
                    }
                }
            }
        }

        if (state.aiOps.isEmpty()) {
            EmptyHint(
                "还没有可应用的改动",
                if (state.aiOpsBusy) "正在读代码、生成方案…" else "先生成方案，确认后再写盘",
                Modifier.fillMaxSize(),
                Icons.Outlined.EditNote
            )
            return@Column
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(state.aiOps) { op ->
                OpRow(op) { preview = op }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    preview?.let { op ->
        Dialog(onDismissRequest = { preview = null }) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .background(palette.surface, RoundedCornerShape(18.dp))
                    .padding(16.dp)
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Pill(op.action.label, actionColor(op.action, palette), palette.surfaceSunken)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            op.path,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.5.sp,
                            color = palette.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        op.content.ifBlank { "（删除文件）" },
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = palette.text,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                    )
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { preview = null }) { Text("关闭", color = palette.primaryDeep) }
                }
            }
        }
    }
}

@Composable
private fun OpRow(op: FileOp, onClick: () -> Unit) {
    val palette = GitTheme.palette
    Row(
        Modifier
            .fillMaxWidth()
            .background(palette.surface, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Pill(op.action.label, actionColor(op.action, palette), palette.surfaceSunken)
        Spacer(Modifier.width(8.dp))
        Text(
            op.path,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.5.sp,
            color = palette.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            if (op.isDelete) "—" else "${op.lineCount} 行",
            fontSize = 10.5.sp,
            color = palette.textTertiary
        )
    }
}

private fun actionColor(action: OpAction, palette: com.gitstudio.editor.ui.theme.GitPalette) = when (action) {
    OpAction.CREATE -> palette.secondary
    OpAction.DELETE -> palette.danger
    OpAction.MODIFY -> palette.primaryDeep
}