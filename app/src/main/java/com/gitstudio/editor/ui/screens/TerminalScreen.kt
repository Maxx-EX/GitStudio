package com.gitstudio.editor.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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

/** 终端配色：黑底荧光绿，接近 Termux 默认主题 */
private val TermBg = Color(0xFF0A0F0B)
private val TermBgSoft = Color(0xFF0E1710)
private val TermFrame = Color(0xFF1D2A20)
private val TermGreen = Color(0xFF3BF07C)
private val TermDim = Color(0xFF2C7A4A)
private val TermText = Color(0xFFCFE9D6)

private val AnsiColors = mapOf(
    30 to Color(0xFF3A4A3F), 31 to Color(0xFFFF6B6B), 32 to TermGreen,
    33 to Color(0xFFF5D06B), 34 to Color(0xFF7FB3FF), 35 to Color(0xFFE892FF),
    36 to Color(0xFF6BE8F5), 37 to TermText,
    90 to Color(0xFF6E8C7A), 91 to Color(0xFFFF9090), 92 to Color(0xFF7CFFB0),
    93 to Color(0xFFFFE39B), 94 to Color(0xFFA8C8FF), 95 to Color(0xFFF3B8FF),
    96 to Color(0xFFA8F4FF), 97 to Color.White
)

/** 把 ANSI SGR 序列变成带颜色的 span，其余文字保留 */
private fun ansiText(raw: String, base: Color): AnnotatedString = buildAnnotatedString {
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
 * 终端面板。[embedded] 为 true 时是仓库页里嵌的小窗口，否则铺满。
 */
@Composable
fun TerminalPanel(
    vm: MainViewModel,
    state: UiState,
    embedded: Boolean = false,
    height: Dp = 250.dp,
    onExpand: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null
) {
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val lines = state.termLines

    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) listState.animateScrollToItem(lines.size - 1)
    }

    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (embedded) Modifier.height(height) else Modifier.fillMaxSize())
            .background(TermBg, shape)
            .border(1.dp, TermFrame, shape)
            .padding(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).background(Color(0xFFFF5F57), RoundedCornerShape(50)))
            Spacer(Modifier.width(5.dp))
            Box(Modifier.size(7.dp).background(Color(0xFFFFBD2E), RoundedCornerShape(50)))
            Spacer(Modifier.width(5.dp))
            Box(Modifier.size(7.dp).background(Color(0xFF28C840), RoundedCornerShape(50)))
            Spacer(Modifier.width(8.dp))
            Text(
                if (state.repoPath.isBlank()) "sh" else "sh · " + state.repoPath.substringAfterLast('/'),
                fontFamily = FontFamily.Monospace,
                fontSize = 9.5.sp,
                color = TermDim
            )
            Spacer(Modifier.weight(1f))
            if (state.termRunning) {
                CircularProgressIndicator(Modifier.size(10.dp), strokeWidth = 1.4.dp, color = TermGreen)
                Spacer(Modifier.width(6.dp))
            }
            Text(
                "清屏",
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                color = TermDim,
                modifier = Modifier.clickable { vm.clearTerminal() }.padding(horizontal = 4.dp, vertical = 2.dp)
            )
            if (onExpand != null && embedded) {
                Icon(
                    Icons.Outlined.OpenInFull, null, tint = TermDim,
                    modifier = Modifier.size(14.dp).clickable { onExpand() }
                )
            }
            if (onClose != null) {
                Icon(
                    Icons.Outlined.Close, null, tint = TermDim,
                    modifier = Modifier.size(14.dp).clickable { onClose() }
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (lines.isEmpty()) {
                Text(
                    "GitStudio shell · git help / gh help 看支持的命令\n$ ls\n$ git status\n$ gh auth status",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    lineHeight = 16.sp,
                    color = TermDim
                )
            }
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                items(lines) { line -> TermLineView(line) }
            }
        }

        Spacer(Modifier.height(4.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$ ", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = TermGreen)
            Spacer(Modifier.width(4.dp))
            BasicTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                cursorBrush = SolidColor(TermGreen),
                textStyle = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = TermText
                ),
                keyboardOptions = KeyboardOptions(
                    imeAction = ImeAction.Send,
                    capitalization = KeyboardCapitalization.None,
                    autoCorrect = false,
                    keyboardType = KeyboardType.Ascii
                ),
                keyboardActions = KeyboardActions(onSend = {
                    if (input.isNotBlank()) {
                        vm.runTerminal(input)
                        input = ""
                    }
                })
            )
            IconButton(
                onClick = {
                    if (input.isNotBlank()) {
                        vm.runTerminal(input)
                        input = ""
                    }
                },
                enabled = !state.termRunning,
                modifier = Modifier.size(26.dp)
            ) {
                Icon(Icons.Outlined.Send, null, tint = TermGreen, modifier = Modifier.size(15.dp))
            }
        }
    }
}

@Composable
private fun TermLineView(line: TermLine) {
    val base = when (line.kind) {
        1 -> TermGreen
        2 -> Color(0xFFFF7B72)
        else -> TermText
    }
    Text(
        text = ansiText(line.text, base),
        fontFamily = FontFamily.Monospace,
        fontSize = 10.sp,
        lineHeight = 15.sp,
        color = base,
        modifier = Modifier.padding(vertical = 0.5.dp)
    )
}

/** 整屏终端 */
@Composable
fun TerminalScreen(vm: MainViewModel, state: UiState) {
    Box(Modifier.fillMaxSize().background(TermBg).padding(10.dp)) {
        Column {
            Text(
                "GitStudio shell · git / gh 走内置内核，其余是系统 sh",
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                color = TermDim,
                modifier = Modifier.padding(bottom = 6.dp)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(bottom = 6.dp)
            ) {
                listOf("git status", "git log 5", "git push", "gh auth status", "gh repo view", "ls").forEach { cmd ->
                    Box(
                        Modifier
                            .background(TermBgSoft, RoundedCornerShape(6.dp))
                            .border(1.dp, TermFrame, RoundedCornerShape(6.dp))
                            .clickable { vm.runTerminal(cmd) }
                            .padding(horizontal = 7.dp, vertical = 4.dp)
                    ) {
                        Text(cmd, fontFamily = FontFamily.Monospace, fontSize = 8.5.sp, color = TermDim)
                    }
                }
            }
            TerminalPanel(vm, state, embedded = false)
        }
    }
}
