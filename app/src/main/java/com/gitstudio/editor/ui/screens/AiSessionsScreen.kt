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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gitstudio.editor.MainViewModel
import com.gitstudio.editor.UiState
import com.gitstudio.editor.data.AiSession
import com.gitstudio.editor.ui.components.EmptyHint
import com.gitstudio.editor.ui.components.GlassPanel
import com.gitstudio.editor.ui.components.Pill
import com.gitstudio.editor.ui.theme.GitTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 对话列表：每段对话是独立页面，数据存在本机，跨版本保留。 */
@Composable
fun AiSessionsScreen(
    vm: MainViewModel,
    state: UiState,
    onOpenSession: () -> Unit,
    onBack: () -> Unit
) {
    val palette = GitTheme.palette

    Column(Modifier.fillMaxSize().background(palette.background)) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "共 ${state.aiSessions.size} 段对话",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textTertiary,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            vm.newAiSession()
                            onOpenSession()
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Outlined.Add, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("新建对话", fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "消息保存在本机，升级安装不会丢；单段最多保留 200 条。",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textTertiary
                )
            }

            if (state.aiSessions.isEmpty()) {
                item { EmptyHint("还没有对话", "点右上角新建一段，问什么都可以") }
            }

            items(state.aiSessions, key = { it.id }) { session ->
                SessionRow(
                    session = session,
                    active = session.id == state.aiActiveSession,
                    onOpen = {
                        vm.openAiSession(session.id)
                        onOpenSession()
                    },
                    onDelete = { vm.deleteAiSession(session.id) }
                )
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun SessionRow(
    session: AiSession,
    active: Boolean,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = GitTheme.palette
    GlassPanel(
        modifier = Modifier.fillMaxWidth(),
        corner = 16.dp,
        tint = if (active) palette.primarySoft.copy(alpha = 0.9f) else null
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { onOpen() }
                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .background(if (active) palette.primary else palette.surfaceSunken, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Outlined.ChatBubbleOutline,
                    null,
                    tint = if (active) Color.White else palette.primary,
                    modifier = Modifier.size(17.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    session.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "${session.count} 问 · ${stamp(session.updatedAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.sp,
                    color = palette.textTertiary
                )
            }
            if (active) Pill("当前", palette.primaryDeep, palette.surface)
            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Outlined.DeleteOutline, "删除", tint = palette.textTertiary, modifier = Modifier.size(16.dp))
            }
        }
    }
}

private fun stamp(time: Long): String {
    val sdf = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
    return sdf.format(Date(time))
}