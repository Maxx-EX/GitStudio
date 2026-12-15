package com.gitstudio.editor.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gitstudio.editor.MainViewModel
import com.gitstudio.editor.UiState
import com.gitstudio.editor.core.FileOp
import com.gitstudio.editor.core.OpAction
import com.gitstudio.editor.data.AiAction
import com.gitstudio.editor.data.AiBubble
import com.gitstudio.editor.data.AppSettings
import com.gitstudio.editor.ui.components.Pill
import com.gitstudio.editor.ui.theme.GitTheme
import kotlinx.coroutines.launch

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
    onOpenPatch: () -> Unit = {},
    onOpenFile: (String) -> Unit = {}
) {
    val palette = GitTheme.palette
    val listState = rememberLazyListState()
    var input by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current
    val filePaths = remember(state.files) { state.files.map { it.path } }
    val scope = rememberCoroutineScope()

    // 只有本来就贴着底部时才自动跟随，用户往上翻历史不会被打断
    LaunchedEffect(state.aiMessages.size, state.aiBusy) {
        val info = listState.layoutInfo
        val total = info.totalItemsCount
        if (total == 0) return@LaunchedEffect
        val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
        if (total - 1 - lastVisible <= 2) {
            listState.animateScrollToItem(total - 1)
        }
    }
    val atBottom by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            if (total == 0) true
            else (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= total - 1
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
            // 全量读开关：分批把整仓代码读完再回答
            Box(
                Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (settings.aiFullRead) palette.secondarySoft else palette.surfaceSunken)
                    .clickable { vm.updateSettings { it.copy(aiFullRead = !it.aiFullRead) } }
                    .padding(horizontal = 9.dp, vertical = 6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.AutoAwesome,
                        null,
                        tint = if (settings.aiFullRead) palette.secondary else palette.textTertiary,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        if (settings.aiFullRead) "全量读" else "快速读",
                        fontSize = 10.5.sp,
                        color = if (settings.aiFullRead) palette.secondary else palette.textTertiary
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

        // 上次对话被中断：给出可恢复的入口
        if (state.aiPending != null && !state.aiBusy) {
            val pending = state.aiPending
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.accentSoft)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text("上次对话中断了", style = MaterialTheme.typography.titleSmall, color = palette.text)
                Spacer(Modifier.height(2.dp))
                Text(
                    "「${pending.prompt.take(40)}」走到第 ${pending.stages.size} 步" +
                        (pending.stages.lastOrNull()?.let { "：$it" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = { vm.resumeAiPending() },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.background(palette.primary, RoundedCornerShape(10.dp)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text("接着做", color = palette.surface, fontSize = 12.sp)
                    }
                    TextButton(
                        onClick = { vm.discardAiPending() },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("忽略", color = palette.textTertiary, fontSize = 12.sp)
                    }
                }
            }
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
                item {
                    AiEmptyState(palette) { suggestion ->
                        input = suggestion
                    }
                }
            }
            items(state.aiMessages) { bubble ->
                AiBubbleRow(
                    bubble = bubble,
                    filePaths = filePaths,
                    onOpenFile = onOpenFile,
                    onCopy = { clipboard.setText(AnnotatedString(bubble.text)) },
                    onRetry = if (bubble.text.startsWith("这次没接通")) ({ vm.aiRetry() }) else null,
                    onContinue = if (!state.aiBusy && bubble == state.aiMessages.lastOrNull() &&
                        bubble.role != "user" && bubble.text.length < 120
                    ) ({ vm.aiSend("继续说，接着上面的内容展开") }) else null
                )
            }
            if (state.aiStages.isNotEmpty()) {
                item { ThinkingCard(state.aiStages, state.aiBusy, palette) }
            }
            if (state.aiOps.isNotEmpty()) {
                item {
                    OpsCard(
                        ops = state.aiOps,
                        previews = state.aiOpPreview,
                        summary = state.aiOpSummary,
                        busy = state.aiOpsBusy,
                        onApply = { vm.applyAiOps() },
                        onDiscard = { vm.clearAiOps() }
                    )
                }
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
            if (state.aiBusy && state.aiStages.isEmpty()) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = palette.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            state.aiStage.ifBlank { "思考中…" },
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textTertiary
                        )
                    }
                }
            }
        }

        // 回到底部
        if (!atBottom && state.aiMessages.isNotEmpty()) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TextButton(
                    onClick = { scope.launch { listState.animateScrollToItem(state.aiMessages.size) } },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier
                        .background(palette.surfaceRaised, RoundedCornerShape(12.dp))
                        .border(1.dp, palette.divider, RoundedCornerShape(12.dp))
                ) {
                    Text("回到底部", fontSize = 11.sp, color = palette.textSecondary)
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
                    .heightIn(min = 52.dp, max = 132.dp),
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
private fun AiEmptyState(palette: com.gitstudio.editor.ui.theme.GitPalette, onPick: (String) -> Unit) {
    val suggestions = listOf("这个项目是做什么的？", "帮我写一条提交信息", "看看有没有潜在问题")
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
        Spacer(Modifier.height(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            suggestions.forEach { text ->
                Row(
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.divider, RoundedCornerShape(12.dp))
                        .clickable { onPick(text) }
                        .padding(horizontal = 12.dp, vertical = 9.dp)
                ) {
                    Text(text, style = MaterialTheme.typography.bodySmall, color = palette.primaryDeep)
                }
            }
        }
    }
}

@Composable
private fun AiBubbleRow(
    bubble: AiBubble,
    filePaths: List<String> = emptyList(),
    onOpenFile: (String) -> Unit = {},
    onCopy: () -> Unit,
    onRetry: (() -> Unit)? = null,
    onContinue: (() -> Unit)? = null
) {
    val palette = GitTheme.palette
    val isUser = bubble.role == "user"
    val isError = !isUser && (bubble.text.startsWith("这次没接通") || bubble.text.contains("限流"))
    val fill = when {
        isUser -> palette.primarySoft
        isError -> palette.accentSoft
        else -> palette.surface
    }
    val shape = RoundedCornerShape(
        topStart = 16.dp,
        topEnd = 16.dp,
        bottomStart = if (isUser) 16.dp else 5.dp,
        bottomEnd = if (isUser) 5.dp else 16.dp
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .background(fill, shape)
                .border(
                    1.dp,
                    when {
                        isUser -> palette.primarySoft
                        isError -> palette.divider
                        else -> palette.divider.copy(alpha = 0.7f)
                    },
                    shape
                )
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            if (!isUser && bubble.tag.isNotBlank()) {
                Pill(bubble.tag, palette.secondary, palette.secondarySoft)
                Spacer(Modifier.height(6.dp))
            }
            if (isUser) {
                Text(
                    bubble.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.primaryDeep,
                    fontSize = 14.sp,
                    lineHeight = 21.sp
                )
            } else {
                MarkdownLite(bubble.text, palette, filePaths, onOpenFile)
            }
            if (!isUser) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onContinue != null) {
                        TextButton(onClick = onContinue, contentPadding = PaddingValues(0.dp)) {
                            Icon(
                                Icons.Outlined.AutoAwesome,
                                null,
                                tint = palette.primaryDeep,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("接着说", fontSize = 11.sp, color = palette.primaryDeep)
                        }
                        Spacer(Modifier.width(10.dp))
                    }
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

/**
 * 正文里的文件路径做成可点链接：点一下直接跳到编辑器打开，
 * 只把确实存在的文件高亮，避免把普通单词误认成路径。
 */
@Composable
private fun PathAwareText(
    text: String,
    palette: com.gitstudio.editor.ui.theme.GitPalette,
    filePaths: List<String>,
    onOpenFile: (String) -> Unit
) {
    val known = remember(filePaths) { filePaths.toSet() }
    val annotated = remember(text, known) {
        buildAnnotatedString {
            var cursor = 0
            PATH_REGEX.findAll(text).forEach { m ->
                val resolved = resolveKnownPath(m.value, known)
                if (resolved == null) return@forEach
                append(text.substring(cursor, m.range.first))
                pushStringAnnotation(tag = "file", annotation = resolved)
                withStyle(androidx.compose.ui.text.SpanStyle(color = palette.primaryDeep)) { append(m.value) }
                pop()
                cursor = m.range.last + 1
            }
            append(text.substring(cursor))
        }
    }
    androidx.compose.foundation.text.ClickableText(
        text = annotated,
        style = androidx.compose.ui.text.TextStyle(
            fontSize = 14.sp,
            lineHeight = 21.sp,
            color = palette.text
        )
    ) { offset ->
        annotated.getStringAnnotations("file", offset, offset).firstOrNull()?.let {
            onOpenFile(it.item)
        }
    }
}

private val PATH_REGEX = Regex(
    """[\w.\-]+(?:/[\w.\-]+)*\.(?:kt|kts|java|c|h|cpp|hpp|py|js|ts|tsx|jsx|xui|md|xml|gradle|json|yml|yaml|txt|sh|rs|go|swift|php|rb|html|css|toml|ini|conf|pro|properties)"""
)

private fun resolveKnownPath(candidate: String, known: Set<String>): String? {
    val clean = candidate.trimStart('/')
    if (clean in known) return clean
    return known.firstOrNull { it.endsWith("/$clean") }
}

/** 轻量 Markdown：只认 ``` 代码块，其余按正文排，代码块单独成卡片带复制。 */
@Composable
private fun MarkdownLite(
    text: String,
    palette: com.gitstudio.editor.ui.theme.GitPalette,
    filePaths: List<String> = emptyList(),
    onOpenFile: (String) -> Unit = {}
) {
    val segments = remember(text) { text.split("```") }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        segments.forEachIndexed { index, raw ->
            if (index % 2 == 1) {
                val body = raw.trim('\n')
                val firstLine = body.lineSequence().firstOrNull().orEmpty()
                val looksLang = firstLine.isNotBlank() && !firstLine.contains(' ') &&
                    firstLine.length <= 16 && body.contains('\n')
                val lang = if (looksLang) firstLine else ""
                val code = if (looksLang) body.substringAfter('\n', "") else body
                CodeBlock(lang, code, palette)
            } else {
                val plain = raw.trim()
                if (plain.isNotEmpty()) {
                    PathAwareText(plain, palette, filePaths, onOpenFile)
                }
            }
        }
    }
}

@Composable
private fun CodeBlock(lang: String, code: String, palette: com.gitstudio.editor.ui.theme.GitPalette) {
    val clipboard = LocalClipboardManager.current
    var copied by remember(code) { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surfaceSunken)
            .border(1.dp, palette.divider.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                lang.ifBlank { "code" },
                fontSize = 10.sp,
                color = palette.textTertiary,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = {
                    clipboard.setText(AnnotatedString(code))
                    copied = true
                },
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
            ) {
                Text(
                    if (copied) "已复制" else "复制",
                    fontSize = 10.sp,
                    color = if (copied) palette.secondary else palette.textTertiary
                )
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 320.dp)
                .horizontalScroll(rememberScrollState())
                .padding(start = 10.dp, end = 10.dp, bottom = 10.dp)
        ) {
            Text(
                code.trim('\n'),
                fontSize = 12.sp,
                lineHeight = 18.sp,
                fontFamily = FontFamily.Monospace,
                color = palette.text
            )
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

/** 思考/执行步骤：一步一步列出来，最后一步转圈，前面的打勾 */
@Composable
private fun ThinkingCard(
    stages: List<String>,
    busy: Boolean,
    palette: com.gitstudio.editor.ui.theme.GitPalette
) {
    var expanded by remember { mutableStateOf(true) }
    Column(
        Modifier
            .fillMaxWidth(0.92f)
            .clip(RoundedCornerShape(14.dp))
            .background(palette.surfaceSunken.copy(alpha = 0.65f))
            .border(1.dp, palette.divider.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (busy) "正在执行" else "执行过程",
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary,
                modifier = Modifier.weight(1f)
            )
            Text(
                "${stages.size} 步 · ${if (expanded) "收起" else "展开"}",
                fontSize = 10.sp,
                color = palette.textTertiary
            )
        }
        if (expanded) {
            Spacer(Modifier.height(6.dp))
            stages.forEachIndexed { index, stage ->
                val isLast = index == stages.lastIndex
                Row(verticalAlignment = Alignment.Top) {
                    if (busy && isLast) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(top = 3.dp)
                                .size(11.dp),
                            strokeWidth = 1.6.dp,
                            color = palette.primary
                        )
                    } else {
                        Text("✓", fontSize = 11.sp, color = palette.secondary)
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stage,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (busy && isLast) palette.text else palette.textSecondary,
                        lineHeight = 17.sp
                    )
                }
                if (!isLast) Spacer(Modifier.height(2.dp))
            }
        }
    }
}

/** 多文件操作卡：一眼看清要新增/修改/删除哪些文件，再一次性写入 */
@Composable
private fun OpsCard(
    ops: List<FileOp>,
    previews: List<com.gitstudio.editor.OpPreview>,
    summary: String,
    busy: Boolean,
    onApply: () -> Unit,
    onDiscard: () -> Unit
) {
    val palette = GitTheme.palette
    var expanded by remember { mutableStateOf(true) }
    var showPreview by remember { mutableStateOf(false) }
    var showConfirm by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth(0.95f)
            .clip(RoundedCornerShape(16.dp))
            .background(palette.secondarySoft.copy(alpha = 0.7f))
            .border(1.dp, palette.divider.copy(alpha = 0.8f), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "文件操作 · ${ops.size} 个",
                style = MaterialTheme.typography.titleSmall,
                color = palette.text,
                modifier = Modifier.weight(1f)
            )
            Text(
                if (expanded) "收起" else "展开",
                fontSize = 10.sp,
                color = palette.textTertiary,
                modifier = Modifier.clickable { expanded = !expanded }
            )
        }
        if (summary.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                summary.take(120),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textTertiary,
                lineHeight = 17.sp
            )
        }
        if (expanded) {
            Spacer(Modifier.height(8.dp))
            ops.forEach { op ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val tint = when (op.action) {
                        OpAction.CREATE -> palette.secondary
                        OpAction.MODIFY -> palette.primary
                        OpAction.DELETE -> palette.accent
                    }
                    Box(
                        Modifier
                            .background(tint.copy(alpha = 0.16f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(op.action.label, fontSize = 9.5.sp, color = tint)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        op.path,
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        color = palette.text,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    val pv = previews.firstOrNull { it.path == op.path }
                    if (pv != null) {
                        Text(
                            "+${pv.added} −${pv.removed}",
                            fontSize = 10.sp,
                            color = if (pv.removed > 0) palette.warning else palette.secondary
                        )
                    } else if (op.action != OpAction.DELETE) {
                        Text("${op.lineCount} 行", fontSize = 10.sp, color = palette.textTertiary)
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "共 +${previews.sumOf { it.added }} −${previews.sumOf { it.removed }} 行" +
                if (previews.any { it.isNew }) "，其中 ${previews.count { it.isNew }} 个是新文件" else "",
            fontSize = 10.5.sp,
            color = palette.textTertiary
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(
                onClick = { showPreview = true },
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                    .background(palette.surface, RoundedCornerShape(12.dp))
                    .border(1.dp, palette.divider, RoundedCornerShape(12.dp))
            ) {
                Text("先看改动", fontSize = 12.sp, color = palette.primaryDeep)
            }
            TextButton(
                onClick = { showConfirm = true },
                enabled = !busy,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.background(palette.secondary, RoundedCornerShape(12.dp))
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(13.dp),
                        strokeWidth = 1.8.dp,
                        color = palette.surface
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(if (busy) "写入中…" else "确认写入", color = palette.surface, fontSize = 13.sp)
            }
            TextButton(onClick = onDiscard, shape = RoundedCornerShape(12.dp), enabled = !busy) {
                Text("丢弃", color = palette.textTertiary, fontSize = 13.sp)
            }
        }

        if (showConfirm) {
            AlertDialog(
                onDismissRequest = { showConfirm = false },
                title = { Text("确认写入 ${ops.size} 个文件？") },
                text = {
                    Column {
                        Text(
                            "新增 ${ops.count { it.action == OpAction.CREATE }} 个 · " +
                                "修改 ${ops.count { it.action == OpAction.MODIFY }} 个 · " +
                                "删除 ${ops.count { it.action == OpAction.DELETE }} 个",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.text
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "合计 +${previews.sumOf { it.added }} −${previews.sumOf { it.removed }} 行，写入后可在「更改」页逐条查看差异。",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textTertiary
                        )
                        Spacer(Modifier.height(8.dp))
                        ops.take(8).forEach { op ->
                            Text(
                                "· ${op.action.label} ${op.path}",
                                fontSize = 11.sp,
                                color = palette.textSecondary,
                                maxLines = 1
                            )
                        }
                        if (ops.size > 8) {
                            Text("… 另有 ${ops.size - 8} 个", fontSize = 11.sp, color = palette.textTertiary)
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        showConfirm = false
                        onApply()
                    }) { Text("写入", color = palette.primaryDeep) }
                },
                dismissButton = {
                    TextButton(onClick = { showConfirm = false }) { Text("再看看") }
                }
            )
        }

        if (showPreview) {
            AlertDialog(
                onDismissRequest = { showPreview = false },
                title = { Text("写入前预览") },
                text = {
                    Column(
                        Modifier
                            .heightIn(max = 420.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        previews.forEach { pv ->
                            Text(
                                "${pv.action.label} ${pv.path}  +${pv.added} −${pv.removed}" +
                                    if (pv.isNew) "（新文件）" else "",
                                fontSize = 11.5.sp,
                                fontFamily = FontFamily.Monospace,
                                color = palette.text
                            )
                            Spacer(Modifier.height(4.dp))
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .background(palette.surfaceSunken, RoundedCornerShape(8.dp))
                                    .padding(8.dp)
                            ) {
                                Column {
                                    pv.sample.take(40).forEach { (mark, line) ->
                                        Text(
                                            "$mark ${line.take(120)}",
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = when (mark) {
                                                '+' -> palette.secondary
                                                '-' -> palette.warning
                                                else -> palette.textTertiary
                                            }
                                        )
                                    }
                                    if (pv.sample.isEmpty()) {
                                        Text("（内容为空）", fontSize = 10.sp, color = palette.textTertiary)
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showPreview = false }) { Text("知道了") }
                }
            )
        }
    }
}
