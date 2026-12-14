package com.gitstudio.editor.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gitstudio.editor.MainViewModel
import com.gitstudio.editor.UiState
import com.gitstudio.editor.data.AiAction
import com.gitstudio.editor.data.AiBubble
import com.gitstudio.editor.data.AppSettings
import com.gitstudio.editor.ui.components.Pill
import com.gitstudio.editor.ui.theme.GitTheme

/**
 * AI 助手页：四个固定动作 + 自由对话。
 * 未配置密钥时顶部给出明确提示，但快捷动作仍可用（本地分析），不会变成死界面。
 */
@Composable
fun AiScreen(
    vm: MainViewModel,
    state: UiState,
    settings: AppSettings,
    onOpenSettings: () -> Unit,
    onOpenSessions: () -> Unit = {},
    onOpenPatch: () -> Unit = {}
) {
    val palette = GitTheme.palette
    val listState = rememberLazyListState()
    var input by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current

    LaunchedEffect(state.aiMessages.size) {
        if (state.aiMessages.isNotEmpty()) {
            listState.animateScrollToItem((state.aiMessages.size - 1).coerceAtLeast(0))
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(palette.background)
            .imePadding()
    ) {
        // 状态条
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(26.dp)
                    .background(palette.primarySoft, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Outlined.AutoAwesome,
                    null,
                    tint = palette.primaryDeep,
                    modifier = Modifier.size(15.dp)
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (settings.ai.ready) settings.ai.model else "本地分析模式",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.text
                )
                Text(
                    if (settings.ai.ready) settings.ai.host else "配置后可对话",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textTertiary
                )
            }
            // 读项目开关：开着时每句话都会带上仓库文件正文
            Box(
                Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (settings.aiReadProject) palette.primarySoft else palette.surfaceSunken)
                    .clickable { vm.updateSettings { it.copy(aiReadProject = !it.aiReadProject) } }
                    .padding(horizontal = 9.dp, vertical = 6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.FolderOpen,
                        null,
                        tint = if (settings.aiReadProject) palette.primaryDeep else palette.textTertiary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        if (settings.aiReadProject) "读项目" else "只看单文件",
                        fontSize = 10.5.sp,
                        color = if (settings.aiReadProject) palette.primaryDeep else palette.textTertiary
                    )
                }
            }
            Spacer(Modifier.width(4.dp))
            IconButton(onClick = onOpenSessions) {
                Icon(
                    Icons.Outlined.Forum,
                    "对话列表",
                    tint = palette.textSecondary,
                    modifier = Modifier.size(19.dp)
                )
            }
            if (state.aiMessages.isNotEmpty()) {
                IconButton(onClick = { vm.aiClear() }) {
                    Icon(
                        Icons.Outlined.DeleteSweep,
                        "清空",
                        tint = palette.textTertiary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        if (!settings.ai.ready) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .background(palette.accentSoft, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "还没填密钥，现在走本地规则分析",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.accent,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onOpenSettings) { Text("去配置") }
            }
            Spacer(Modifier.height(8.dp))
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (state.aiMessages.isEmpty()) {
                item { AiEmptyState(palette) }
            }
            items(state.aiMessages) { bubble ->
                AiBubbleRow(
                    bubble = bubble,
                    onCopy = { clipboard.setText(AnnotatedString(bubble.text)) },
                    onRetry = if (bubble.text.startsWith("这次没接通")) ({ vm.aiRetry() }) else null
                )
            }
            if (state.aiPatch.isNotBlank()) {
                item {
                    PatchCard(
                        path = state.aiPatchPath,
                        lines = state.aiPatch.lines().size,
                        onApply = { vm.applyAiPatch() },
                        onDiscard = { vm.discardAiPatch() }
                    )
                }
            }
            if (state.aiBusy) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = palette.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "思考中…",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textTertiary
                        )
                    }
                }
            }
        }

        // 快捷动作
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!state.aiLastPrompt.isNullOrBlank() && !state.aiBusy) {
                ActionChip("重试上一次") { vm.aiRetry() }
            }
            AiAction.entries.forEach { action ->
                ActionChip(action.title) {
                    when (action) {
                        AiAction.MODIFY -> {
                            vm.aiQuick(action, input.trim())
                            input = ""
                        }
                        AiAction.REFACTOR -> {
                            vm.aiRefactor(input.trim())
                            input = ""
                            onOpenPatch()
                        }
                        else -> vm.aiQuick(action)
                    }
                }
            }
        }

        // 输入
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("问点什么，比如：这段代码为什么这么写") },
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp),
                maxLines = 3,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.primary,
                    unfocusedBorderColor = palette.divider,
                    focusedContainerColor = palette.surface,
                    unfocusedContainerColor = palette.surface
                )
            )
            IconButton(
                onClick = {
                    val text = input
                    input = ""
                    vm.aiSend(text)
                },
                enabled = input.isNotBlank() && !state.aiBusy
            ) {
                Icon(
                    Icons.Outlined.Send,
                    "发送",
                    tint = if (input.isNotBlank()) palette.primaryDeep else palette.textTertiary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun AiEmptyState(palette: com.gitstudio.editor.ui.theme.GitPalette) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 28.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(46.dp)
                .background(palette.primarySoft, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Outlined.AutoAwesome,
                null,
                tint = palette.primaryDeep,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(Modifier.height(12.dp))
        Text("把重复的活交出去", style = MaterialTheme.typography.titleSmall, color = palette.textSecondary)
        Spacer(Modifier.height(4.dp))
        Text(
            "起草提交信息、解读文件、检查改动，都在下面四个动作里",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textTertiary
        )
    }
}

@Composable
private fun AiBubbleRow(bubble: AiBubble, onCopy: () -> Unit, onRetry: (() -> Unit)? = null) {
    val palette = GitTheme.palette
    val isUser = bubble.role == "user"
    val isError = !isUser && (bubble.text.startsWith("这次没接通") || bubble.text.contains("限流"))
    val fill = when {
        isUser -> palette.primarySoft
        isError -> palette.accentSoft
        else -> palette.surface
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .background(
                    fill,
                    RoundedCornerShape(
                        topStart = 14.dp,
                        topEnd = 14.dp,
                        bottomStart = if (isUser) 14.dp else 4.dp,
                        bottomEnd = if (isUser) 4.dp else 14.dp
                    )
                )
                .border(
                    1.dp,
                    when {
                        isUser -> palette.primarySoft
                        isError -> palette.divider
                        else -> palette.divider.copy(alpha = 0.7f)
                    },
                    RoundedCornerShape(
                        topStart = 14.dp,
                        topEnd = 14.dp,
                        bottomStart = if (isUser) 14.dp else 4.dp,
                        bottomEnd = if (isUser) 4.dp else 14.dp
                    )
                )
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            if (!isUser && bubble.tag.isNotBlank()) {
                Pill(bubble.tag, palette.secondary, palette.secondarySoft)
                Spacer(Modifier.height(6.dp))
            }
            Text(
                bubble.text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isUser) palette.primaryDeep else palette.text,
                fontFamily = if (bubble.text.contains("```")) FontFamily.Monospace else FontFamily.Default,
                fontSize = if (bubble.text.contains("```")) 12.sp else 14.sp
            )
            if (!isUser) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    if (onRetry != null) {
                        TextButton(onClick = onRetry, contentPadding = PaddingValues(0.dp)) {
                            Icon(
                                Icons.Outlined.Refresh,
                                null,
                                tint = palette.primaryDeep,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("重试", fontSize = 11.sp, color = palette.primaryDeep)
                        }
                        Spacer(Modifier.width(10.dp))
                    }
                    TextButton(onClick = onCopy, contentPadding = PaddingValues(0.dp)) {
                        Icon(
                            Icons.Outlined.ContentCopy,
                            null,
                            tint = palette.textTertiary,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("复制", fontSize = 11.sp, color = palette.textTertiary)
                    }
                }
            }
        }
    }
}

/** 改写结果待确认卡片：一眼看清文件与行数，再决定写回还是丢弃。 */
@Composable
private fun PatchCard(path: String, lines: Int, onApply: () -> Unit, onDiscard: () -> Unit) {
    val palette = GitTheme.palette
    Column(
        Modifier
            .fillMaxWidth(0.92f)
            .background(palette.secondarySoft, RoundedCornerShape(16.dp))
            .border(1.dp, palette.divider.copy(alpha = 0.8f), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(
            "待写回 ${path.substringAfterLast('/')}",
            style = MaterialTheme.typography.titleSmall,
            color = palette.text
        )
        Spacer(Modifier.height(2.dp))
        Text(
            "$path · 共 $lines 行",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textTertiary
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(
                onClick = onApply,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.background(palette.secondary, RoundedCornerShape(12.dp))
            ) {
                Text("写回文件", color = palette.surface, fontSize = 13.sp)
            }
            TextButton(onClick = onDiscard, shape = RoundedCornerShape(12.dp)) {
                Text("丢弃", color = palette.textTertiary, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun ActionChip(label: String, onClick: () -> Unit) {
    val palette = GitTheme.palette
    TextButton(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        modifier = Modifier
            .background(palette.surface, RoundedCornerShape(12.dp))
            .border(1.dp, palette.divider, RoundedCornerShape(12.dp))
    ) {
        Text(label, fontSize = 12.sp, color = palette.primaryDeep)
    }
}