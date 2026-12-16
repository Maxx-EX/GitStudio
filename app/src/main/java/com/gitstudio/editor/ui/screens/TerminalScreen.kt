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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Send
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gitstudio.editor.MainViewModel
import com.gitstudio.editor.TermLine
import com.gitstudio.editor.UiState
import com.gitstudio.editor.ui.components.GlassPanel
import com.gitstudio.editor.ui.theme.GitTheme

@Composable
fun TerminalScreen(vm: MainViewModel, state: UiState) {
    val palette = GitTheme.palette
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val lines = remember(state.termLines) { state.termLines }
    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) listState.animateScrollToItem(lines.size - 1)
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        GlassPanel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Text("内置终端", fontSize = 13.sp, color = palette.text)
                Spacer(Modifier.height(2.dp))
                Text(
                    "git / gh 命令走 App 自带的 C 引擎和 GitHub API，其余交给系统 shell。" +
                        "推送想看每一步就敲 git push，会打印每条底层交互。",
                    fontSize = 9.5.sp,
                    color = palette.textTertiary,
                    lineHeight = 13.sp
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        GlassPanel(Modifier.weight(1f).fillMaxWidth()) {
            Box(Modifier.fillMaxSize()) {
                if (lines.isEmpty()) {
                    Column(Modifier.fillMaxSize().padding(16.dp)) {
                        Text(
                            "试试：\ngit status\ngit remote -v\ngit push\ngh auth status\ngh repo view AKHXG/Kestrel\ngh api /user",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 18.sp,
                            color = palette.textTertiary
                        )
                    }
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp)
                ) {
                    items(lines) { line -> TermLineView(line, palette) }
                    if (state.termRunning) {
                        item {
                            Row(Modifier.padding(start = 2.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(11.dp), strokeWidth = 1.5.dp, color = palette.primary)
                                Spacer(Modifier.width(8.dp))
                                Text("执行中…", fontSize = 10.sp, color = palette.textTertiary)
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("git status", "git remote -v", "git push", "gh auth status", "gh repo view").forEach { cmd ->
                Box(
                    Modifier
                        .background(palette.primarySoft, RoundedCornerShape(8.dp))
                        .clickable { vm.runTerminal(cmd) }
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Text(cmd, fontSize = 9.sp, color = palette.primary, fontFamily = FontFamily.Monospace)
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("git status", fontSize = 12.sp, color = palette.textTertiary) },
                textStyle = androidx.compose.ui.text.TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    color = palette.text
                ),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.primary,
                    unfocusedBorderColor = palette.divider,
                    focusedContainerColor = palette.surfaceRaised,
                    unfocusedContainerColor = palette.surfaceRaised
                ),
                keyboardOptions = KeyboardOptions(
                    imeAction = ImeAction.Send,
                    capitalization = KeyboardCapitalization.None,
                    autoCorrect = false
                ),
                keyboardActions = KeyboardActions(onSend = {
                    if (input.isNotBlank()) {
                        vm.runTerminal(input)
                        input = ""
                    }
                })
            )
            Spacer(Modifier.width(8.dp))
            IconButton(
                onClick = {
                    if (input.isNotBlank()) {
                        vm.runTerminal(input)
                        input = ""
                    }
                },
                enabled = !state.termRunning
            ) {
                Icon(Icons.Outlined.Send, null, tint = palette.primary, modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = { vm.clearTerminal() }) {
                Icon(Icons.Outlined.Delete, null, tint = palette.textTertiary, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun TermLineView(line: TermLine, palette: com.gitstudio.editor.ui.theme.GitPalette) {
    val color = when (line.kind) {
        1 -> palette.primary
        2 -> palette.danger
        else -> palette.textSecondary
    }
    Text(
        text = line.text,
        fontFamily = FontFamily.Monospace,
        fontSize = 10.5.sp,
        lineHeight = 16.sp,
        color = color,
        modifier = Modifier.padding(vertical = 1.dp)
    )
}