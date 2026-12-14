package com.gitstudio.editor.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gitstudio.editor.MainViewModel
import com.gitstudio.editor.TodoHit
import com.gitstudio.editor.UiState
import com.gitstudio.editor.ui.components.EmptyHint
import com.gitstudio.editor.ui.components.GlassPanel
import com.gitstudio.editor.ui.components.Pill
import com.gitstudio.editor.ui.theme.GitTheme

/** 待办扫描：把散落在代码里的 TODO / FIXME 收成一张清单。 */
@Composable
fun TodosScreen(
    vm: MainViewModel,
    state: UiState,
    onOpenFile: (String) -> Unit
) {
    val palette = GitTheme.palette

    Column(Modifier.fillMaxSize().background(palette.background)) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (state.todoScanning) "正在扫描…" else "共 ${state.todoHits.size} 处标记",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.text
                )
                Text(
                    "TODO / FIXME / HACK / XXX，跳过 .git、build、node_modules",
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.sp,
                    color = palette.textTertiary
                )
            }
            Button(
                onClick = { vm.scanTodos() },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                if (state.todoScanning) {
                    CircularProgressIndicator(Modifier.size(14.dp), color = palette.surface, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Outlined.Refresh, null, Modifier.size(15.dp))
                }
                Spacer(Modifier.width(5.dp))
                Text("重新扫描", fontSize = 12.sp)
            }
        }

        if (state.todoHits.isEmpty()) {
            EmptyHint(
                "还没有扫描结果",
                if (state.todoScanning) "正在读取文件…" else "点右上角扫一遍，看看项目里欠了多少账",
                Modifier.fillMaxSize(),
                Icons.Outlined.Checklist
            )
            return@Column
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(state.todoHits) { hit ->
                TodoRow(hit, onOpen = { onOpenFile(hit.path) })
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun TodoRow(hit: TodoHit, onOpen: () -> Unit) {
    val palette = GitTheme.palette
    GlassPanel(
        modifier = Modifier.fillMaxWidth(),
        corner = 14.dp
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { onOpen() }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val tagColor = when (hit.kind) {
                "FIXME" -> palette.danger
                "HACK" -> palette.warning
                else -> palette.primary
            }
            Pill(hit.kind, tagColor, palette.surfaceSunken)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (hit.text.isBlank()) "（无说明）" else hit.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "${hit.path}:${hit.line}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.5.sp,
                    color = palette.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}