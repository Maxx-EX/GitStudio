package com.gitstudio.editor.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gitstudio.editor.MainViewModel
import com.gitstudio.editor.TermLine
import com.gitstudio.editor.UiState
import kotlinx.coroutines.launch

/** 终端配色：黑底荧光绿，接近 Termux 默认主题 */
private val TermBg = Color(0xFF060A07)
private val TermPanel = Color(0xFF0B110C)
private val TermFrame = Color(0xFF17241A)
private val TermGreen = Color(0xFF3BF07C)
private val TermDim = Color(0xFF2E7C4C)
private val TermMute = Color(0xFF4E6354)
private val TermText = Color(0xFFD2EBD8)

private val AnsiColors = mapOf(
    30 to Color(0xFF3A4A3F), 31 to Color(0xFFFF6B6B), 32 to TermGreen,
    33 to Color(0xFFF5D06B), 34 to Color(0xFF7FB3FF), 35 to Color(0xFFE892FF),
    36 to Color(0xFF6BE8F5), 37 to TermText,
    90 to Color(0xFF6E8C7A), 91 to Color(0xFFFF9090), 92 to Color(0xFF7CFFB0),
    93 to Color(0xFFFFE39B), 94 to Color(0xFFA8C8FF), 95 to Color(0xFFF3B8FF),
    96 to Color(0xFFA8F4FF), 97 to Color.White
)

/** 把 ANSI SGR 序列变成带颜色的 span，其余文字保留 */
internal fun ansiText(raw: String, base: Color): AnnotatedString = buildAnnotatedString {
    var i = 0
    var color = base
    val sb = StringBuilder()

    fun flush() {
        if (sb.isNotEmpty()) {
            pushStyle(SpanStyle(color = color))
            append(sb.toString())
            pop()
            sb.setLength(0)
        }
    }

    while (i < raw.length) {
        val c = raw[i]
        if (c == '\u001b' && i + 1 < raw.length && raw[i + 1] == '[') {
            val end = raw.indexOf('m', i + 2)
            if (end > 0) {
                val codes = raw.substring(i + 2, end).split(';')
                flush()
                for (code in codes) {
                    val n = code.toIntOrNull() ?: 0
                    when {
                        n == 0 -> color = base
                        n in AnsiColors.keys -> color = AnsiColors[n] ?: base
                        n == 39 -> color = base
                        else -> Unit
                    }
                }
                i = end + 1
                continue
            }
        }
        if (c == '\r' || c == '\u0008') { i++; continue }
        sb.append(c)
        i++
    }
    flush()
}

/**
 * 终端面板。光标就停在最后一行提示符后面，点屏幕任意位置直接打字（跟 Termux 一样），
 * 没有独立输入框。[embedded] 是仓库页里嵌的小窗口。
 */
@Composable
fun TerminalPanel(
    vm: MainViewModel,
    state: UiState,
    embedded: Boolean = false,
    height: Dp = 280.dp,
    fontSize: Float = 10.5f,
    onExpand: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null
) {
    var input by remember { mutableStateOf("") }
    var histIdx by remember { mutableStateOf(-1) }
    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val lines = state.termLines
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) listState.animateScrollToItem(lines.size)
    }

    fun focusInput() {
        focus.requestFocus()
        keyboard?.show()
        scope.launch {
            runCatching { listState.animateScrollToItem(lines.size) }
        }
    }

    fun submit(cmd: String) {
        val text = cmd.trim()
        if (text.isNotEmpty() && !state.termRunning) {
            vm.runTerminal(text)
            input = ""
            histIdx = -1
        }
        focus.requestFocus()
        keyboard?.show()
    }

    val shape = RoundedCornerShape(if (embedded) 14.dp else 0.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (embedded) Modifier.height(height) else Modifier.fillMaxSize())
            .background(if (embedded) TermPanel else TermBg, shape)
            .then(if (embedded) Modifier.border(1.dp, TermFrame, shape) else Modifier)
            .imePadding()
    ) {
        // 终端自己的标题条：三个圆点 + 目录 + 分支
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .background(TermPanel)
                .padding(horizontal = 12.dp, vertical = 7.dp)
        ) {
            Box(Modifier.size(7.dp).background(Color(0xFFFF5F57), RoundedCornerShape(50)))
            Spacer(Modifier.width(4.dp))
            Box(Modifier.size(7.dp).background(Color(0xFFFFBD2E), RoundedCornerShape(50)))
            Spacer(Modifier.width(4.dp))
            Box(Modifier.size(7.dp).background(Color(0xFF28C840), RoundedCornerShape(50)))
            Spacer(Modifier.width(8.dp))
            Text(
                text = "sh · " + (state.termCwd.ifBlank { state.repoPath }).substringAfterLast('/').ifBlank { "~" },
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = TermMute
            )
            if (state.branch.isNotBlank()) {
                Spacer(Modifier.width(8.dp))
                Text(
                    state.branch,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    color = TermGreen.copy(alpha = 0.75f),
                    modifier = Modifier
                        .background(TermGreen.copy(alpha = 0.08f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            if (state.termRunning) {
                CircularProgressIndicator(Modifier.size(9.dp), strokeWidth = 1.2.dp, color = TermGreen)
                Spacer(Modifier.width(6.dp))
            }
            Text(
                "搜索",
                fontFamily = FontFamily.Monospace,
                fontSize = 9.5.sp,
                color = if (searchOpen) TermGreen else TermMute,
                modifier = Modifier
                    .clickable { searchOpen = !searchOpen; if (!searchOpen) query = "" }
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            )
            listOf("诊断" to { vm.runTerminal("diagnose") }, "复制" to {
                val text = lines.joinToString("\n") { it.text }
                if (text.isNotBlank()) clipboard.setText(AnnotatedString(text))
            }, "清屏" to { vm.clearTerminal() }).forEach { (label, action) ->
                Text(
                    label,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.5.sp,
                    color = if (label == "诊断") TermGreen else TermMute,
                    modifier = Modifier
                        .clickable { action() }
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }
            if (onExpand != null && embedded) {
                Icon(
                    Icons.Outlined.OpenInFull, null, tint = TermMute,
                    modifier = Modifier.size(13.dp).clickable { onExpand() }
                )
            }
            if (onClose != null) {
                Icon(
                    Icons.Outlined.Close, null, tint = TermMute,
                    modifier = Modifier.size(13.dp).clickable { onClose() }
                )
            }
        }
        if (searchOpen) {
            Row(
                Modifier.fillMaxWidth().background(TermPanel).padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("⌕", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = TermGreen)
                Spacer(Modifier.width(6.dp))
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.5.sp,
                        color = TermText
                    ),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(TermGreen),
                    modifier = Modifier.weight(1f)
                )
                if (query.isNotEmpty()) {
                    Text(
                        "×",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = TermMute,
                        modifier = Modifier.clickable { query = "" }.padding(horizontal = 6.dp)
                    )
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(TermFrame))

        // 输出 + 行内提示符：点这里任何位置都能开始打字
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { focusInput() })
                }
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 12.dp, end = 12.dp, top = 8.dp, bottom = 10.dp
                )
            ) {
                if (lines.isEmpty()) {
                    item {
                        Text(
                            "GitStudio shell\n" +
                                "git / gh 走内置内核，其余交给系统 sh\n" +
                                "点屏幕任意位置即可输入 · 长按某行可复制\n\n" +
                                "试：git status  ·  gh auth status  ·  diagnose\n" +
                                "常用：alias st git status  ·  push all  ·  git conflicts  ·  gh workflow doctor",
                            fontFamily = FontFamily.Monospace,
                            fontSize = (fontSize - 0.5f).sp,
                            lineHeight = (fontSize + 5f).sp,
                            color = TermMute,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }
                }
                val shown = if (query.isBlank()) lines else lines.filter { it.text.contains(query, true) }
                if (query.isNotBlank()) {
                    item {
                        Text(
                            "匹配 ${shown.size} / ${lines.size} 行 · 点「搜索」关闭过滤",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp,
                            color = TermMute,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                }
                items(shown) { line ->
                    TermLineView(line, fontSize) {
                        if (line.text.isNotBlank()) clipboard.setText(AnnotatedString(line.text))
                    }
                }
                item {
                    PromptLine(input, { input = it }, focus, ::submit, state.termRunning, fontSize)
                }
            }
        }
    }
}

/** 提示符那一行：$ + 光标 + 输入，跟 Termux 一样长在终端里 */
@Composable
private fun PromptLine(
    value: String,
    onChange: (String) -> Unit,
    focus: FocusRequester,
    onSubmit: (String) -> Unit,
    running: Boolean,
    fontSize: Float
) {
    val clipboard = LocalClipboardManager.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "$ ",
            fontFamily = FontFamily.Monospace,
            fontSize = fontSize.sp,
            lineHeight = (fontSize + 5f).sp,
            color = TermGreen
        )
        BasicTextField(
            value = value,
            onValueChange = { text ->
                // 任何输入法的回车都会先插入换行：看到换行就当成「执行」
                if (text.contains('\n')) {
                    val cmd = text.replace("\n", "")
                    onChange(cmd)
                    if (!running) onSubmit(cmd)
                } else {
                    onChange(text)
                }
            },
            modifier = Modifier
                .weight(1f)
                .focusRequester(focus)
                .onKeyEvent { ev ->
                    if (ev.type == KeyEventType.KeyDown &&
                        (ev.key == Key.Enter || ev.key == Key.NumPadEnter)
                    ) {
                        if (!running) onSubmit(value)
                        true
                    } else false
                },
            textStyle = TextStyle(
                fontFamily = FontFamily.Monospace,
                fontSize = fontSize.sp,
                lineHeight = (fontSize + 5f).sp,
                color = TermText
            ),
            cursorBrush = SolidColor(TermGreen),
            keyboardOptions = KeyboardOptions(
                imeAction = ImeAction.Send,
                capitalization = KeyboardCapitalization.None,
                autoCorrect = false,
                keyboardType = KeyboardType.Ascii
            ),
            keyboardActions = KeyboardActions(onSend = { if (!running) onSubmit(value) })
        )
        // 粘贴：长按/点击从剪贴板取一行命令
        Text(
            "粘贴",
            fontFamily = FontFamily.Monospace,
            fontSize = 9.5.sp,
            color = TermMute,
            modifier = Modifier
                .clickable {
                    val clip = clipboard.getText()?.text.orEmpty()
                    if (clip.isNotBlank()) onChange(clip.substringBefore('\n'))
                }
                .padding(horizontal = 4.dp, vertical = 4.dp)
        )
        // 回车按钮：有些输入法不发 IME action，这里兜底
        Text(
            "↵",
            fontFamily = FontFamily.Monospace,
            fontSize = 15.sp,
            color = if (running) TermMute else TermGreen,
            modifier = Modifier
                .clickable { if (!running) onSubmit(value) }
                .padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TermLineView(line: TermLine, fontSize: Float, onLongPress: (() -> Unit)? = null) {
    val base = when (line.kind) {
        1 -> TermGreen
        2 -> Color(0xFFFF7B72)
        else -> TermText
    }
    Text(
        text = ansiText(line.text, base),
        fontFamily = FontFamily.Monospace,
        fontSize = fontSize.sp,
        lineHeight = (fontSize + 4.5f).sp,
        color = base,
        modifier = Modifier
            .then(
                if (onLongPress == null) Modifier
                else Modifier.combinedClickable(onClick = {}, onLongClick = onLongPress)
            )
            .padding(vertical = 0.5.dp)
    )
}

/** 整屏终端 */
@Composable
fun TerminalScreen(
    vm: MainViewModel,
    state: UiState,
    onBack: (() -> Unit)? = null,
    onAskAi: (() -> Unit)? = null
) {
    var big by remember { mutableStateOf(false) }
    val fontSize = if (big) 12f else 10.5f
    val chips = remember {
        listOf(
            "git status", "git log 5", "git push", "git conflicts", "git reflog",
            "gh workflow list", "gh workflow doctor", "gh run list",
            "gh auth status", "gh repo view", "diagnose", "ls"
        )
    }

    Column(Modifier.fillMaxSize().background(TermBg)) {
        // 顶部：返回 + 标题 + GitStudio 版本感的信息条
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 12.dp, top = 6.dp)
        ) {
            if (onBack != null) {
                Text(
                    "‹ 终端",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    color = TermGreen,
                    modifier = Modifier
                        .clickable { onBack() }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
            } else {
                Text("终端", fontSize = 13.sp, color = TermGreen, modifier = Modifier.padding(6.dp))
            }
            Spacer(Modifier.weight(1f))
            Text(
                (state.termCwd.ifBlank { state.repoPath }).removePrefix("/storage/emulated/0/"),
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                color = TermMute
            )
        }

        // 快捷命令：横向滚动，不换行挤成一坨
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (onAskAi != null) {
                Text(
                    "问 AI",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = TermGreen,
                    modifier = Modifier
                        .background(TermPanel, RoundedCornerShape(6.dp))
                        .border(1.dp, TermFrame, RoundedCornerShape(6.dp))
                        .clickable {
                            vm.aiDiagnose()
                            onAskAi()
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            Text(
                "Aa",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = TermMute,
                modifier = Modifier
                    .background(TermPanel, RoundedCornerShape(6.dp))
                    .border(1.dp, TermFrame, RoundedCornerShape(6.dp))
                    .clickable { big = !big }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
            chips.forEach { cmd ->
                Box(
                    Modifier
                        .background(TermPanel, RoundedCornerShape(6.dp))
                        .border(1.dp, TermFrame, RoundedCornerShape(6.dp))
                        .clickable { vm.runTerminal(cmd) }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(cmd, fontFamily = FontFamily.Monospace, fontSize = 9.5.sp, color = TermMute)
                }
            }
        }
        TerminalPanel(vm, state, embedded = false, fontSize = fontSize)
    }
}
