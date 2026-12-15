package com.gitstudio.editor.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Redo
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Rule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gitstudio.editor.MainViewModel
import kotlinx.coroutines.launch
import com.gitstudio.editor.UiState
import com.gitstudio.editor.data.AppSettings
import com.gitstudio.editor.editor.AutoIndent
import com.gitstudio.editor.editor.LanguageRegistry
import com.gitstudio.editor.editor.SyntaxHighlighter
import com.gitstudio.editor.ui.components.EmptyHint
import com.gitstudio.editor.ui.theme.GitTheme
import kotlinx.coroutines.delay

@Composable
fun EditorScreen(
    vm: MainViewModel,
    state: UiState,
    settings: AppSettings
) {
    val palette = GitTheme.palette
    if (!state.hasRepo) {
        EmptyHint("还没有仓库", "先创建或克隆仓库，再来写代码", Modifier.fillMaxSize())
        return
    }

    val activeTab = state.tabs.firstOrNull { it.path == state.activePath }

    if (activeTab == null) {
        FileBrowser(vm, state)
        return
    }

    EditorPane(vm, state, activeTab.path, activeTab.text, activeTab.dirty, settings)
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun FileBrowser(vm: MainViewModel, state: UiState) {
    val palette = GitTheme.palette
    var query by remember { mutableStateOf("") }
    var showNew by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(setOf<String>()) }
    var menuTarget by remember { mutableStateOf<String?>(null) }
    var renameTarget by remember { mutableStateOf<String?>(null) }
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current

    val files = remember(state.files, query) {
        if (query.isBlank()) state.files
        else state.files.filter { it.path.contains(query, ignoreCase = true) }
    }
    val rows = remember(files, expanded, query) {
        if (query.isNotBlank()) {
            files.map { TreeRow(it.path, it.name, 0, false, it.size) }
        } else {
            flattenTree(files, expanded)
        }
    }
    val allDirs = remember(state.files) { collectDirs(state.files.map { it.path }) }

    Column(Modifier.fillMaxSize().background(palette.background)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "文件",
                style = MaterialTheme.typography.headlineSmall,
                color = palette.text,
                modifier = Modifier.weight(1f)
            )
            Text(
                "${state.files.size} 个",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textTertiary
            )
            Spacer(Modifier.width(6.dp))
            IconButton(onClick = { showNew = true }, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Outlined.Add, "新建文件", tint = palette.primary, modifier = Modifier.size(20.dp))
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("搜索文件") },
            leadingIcon = { Icon(Icons.Outlined.Search, null, Modifier.size(18.dp)) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        )

        Spacer(Modifier.height(8.dp))

        if (query.isBlank()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "文件树",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textTertiary,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = {
                        expanded = if (expanded.size >= allDirs.size) emptySet() else allDirs
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        if (expanded.size >= allDirs.size) "全部收起" else "全部展开",
                        fontSize = 11.sp,
                        color = palette.primaryDeep
                    )
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
        ) {
            items(rows, key = { it.path }) { row ->
                val isOpen = row.path in expanded
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .combinedClickable(
                            onClick = {
                                if (row.isDir) {
                                    expanded = if (isOpen) expanded - row.path else expanded + row.path
                                } else {
                                    vm.openFile(row.path)
                                }
                            },
                            onLongClick = { menuTarget = row.path }
                        )
                        .padding(
                            start = 10.dp + (row.depth * 14).dp,
                            end = 10.dp,
                            top = if (row.isDir) 9.dp else 11.dp,
                            bottom = if (row.isDir) 9.dp else 11.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (row.isDir) {
                        Icon(
                            if (isOpen) Icons.Outlined.KeyboardArrowDown else Icons.Outlined.KeyboardArrowRight,
                            null,
                            tint = palette.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.Outlined.Folder,
                            null,
                            tint = palette.primary.copy(alpha = 0.75f),
                            modifier = Modifier.size(17.dp)
                        )
                    } else {
                        Icon(
                            Icons.Outlined.Description,
                            null,
                            tint = palette.textTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            row.name,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!row.isDir && row.path.contains('/') && query.isNotBlank()) {
                            Text(
                                row.path.substringBeforeLast('/'),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textTertiary,
                                maxLines = 1
                            )
                        }
                    }
                    if (!row.isDir) {
                        Text(
                            formatSize(row.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textTertiary
                        )
                    }
                }
            }
            if (rows.isEmpty()) {
                item {
                    EmptyHint("没有匹配的文件", "换个关键词试试，或新建一个文件")
                }
            }
        }
    }

    if (menuTarget != null) {
        val target = menuTarget ?: ""
        AlertDialog(
            onDismissRequest = { menuTarget = null },
            title = { Text(target.substringAfterLast('/')) },
            text = {
                Column {
                    Text(
                        target,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                        color = GitTheme.palette.textTertiary
                    )
                    Spacer(Modifier.height(12.dp))
                    listOf("重命名", "删除", "复制路径").forEach { label ->
                        TextButton(
                            onClick = {
                                when (label) {
                                    "重命名" -> {
                                        menuTarget = null
                                        renameTarget = target
                                    }
                                    "删除" -> {
                                        vm.deletePath(target)
                                        menuTarget = null
                                    }
                                    else -> {
                                        clipboard.setText(AnnotatedString(target))
                                        menuTarget = null
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                        ) {
                            Text(
                                label,
                                fontSize = 13.sp,
                                color = if (label == "删除") GitTheme.palette.accent else GitTheme.palette.primaryDeep,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { menuTarget = null }) { Text("关闭") } }
        )
    }

    if (renameTarget != null) {
        var newPath by remember(renameTarget) { mutableStateOf(renameTarget ?: "") }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("重命名") },
            text = {
                OutlinedTextField(
                    value = newPath,
                    onValueChange = { newPath = it },
                    label = { Text("新的相对路径") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val from = renameTarget
                    if (from != null) vm.renamePath(from, newPath)
                    renameTarget = null
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("取消") } }
        )
    }

    if (showNew) {
        var name by remember { mutableStateOf("") }
        var isFolder by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showNew = false },
            title = { Text(if (isFolder) "新建文件夹" else "新建文件") },
            text = {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(false to "文件", true to "文件夹").forEach { (folder, label) ->
                            val active = folder == isFolder
                            Box(
                                Modifier
                                    .weight(1f)
                                    .background(
                                        if (active) GitTheme.palette.primarySoft else GitTheme.palette.surfaceSunken,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { isFolder = folder }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    label,
                                    fontSize = 12.sp,
                                    color = if (active) GitTheme.palette.primaryDeep else GitTheme.palette.textSecondary
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = {
                            Text(if (isFolder) "相对路径，例如 src/ui/pages" else "相对路径，例如 src/main.kt")
                        },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val path = name.trim()
                    if (path.isNotEmpty()) {
                        if (isFolder) vm.createFolder(path) else vm.saveNewFile(path)
                        showNew = false
                    }
                }) { Text("创建") }
            },
            dismissButton = { TextButton(onClick = { showNew = false }) { Text("取消") } }
        )
    }
}

private class CodeHighlight(
    private val path: String,
    private val dark: Boolean
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        return TransformedText(
            SyntaxHighlighter.highlight(text.text, path, dark),
            OffsetMapping.Identity
        )
    }
}

@Composable
private fun EditorPane(
    vm: MainViewModel,
    state: UiState,
    path: String,
    text: String,
    dirty: Boolean,
    settings: AppSettings
) {
    val palette = GitTheme.palette
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val density = androidx.compose.ui.platform.LocalDensity.current
    var showFind by remember(path) { mutableStateOf(false) }
    var syntaxIssues by remember(path) { mutableStateOf<List<com.gitstudio.editor.editor.SyntaxChecker.Issue>?>(null) }
    var liveIssues by remember(path) { mutableStateOf<List<com.gitstudio.editor.editor.SyntaxChecker.Issue>>(emptyList()) }
    var findText by remember(path) { mutableStateOf("") }
    var replaceText by remember(path) { mutableStateOf("") }
    var showGoto by remember(path) { mutableStateOf(false) }
    var gotoLine by remember(path) { mutableStateOf("") }

    val matches = remember(text, findText) {
        if (findText.isEmpty()) emptyList()
        else Regex(Regex.escape(findText)).findAll(text).map { it.range }.toList()
    }
    val matchCount = matches.size
    var matchIndex by remember(path) { mutableStateOf(0) }
    val lineStep = remember(settings.fontSize) {
        with(density) { (settings.fontSize + 6).sp.toPx() }
    }

    fun jumpToMatch(index: Int) {
        if (matches.isEmpty()) return
        val i = ((index % matches.size) + matches.size) % matches.size
        matchIndex = i
        val line = text.take(matches[i].first).count { it == '\n' }
        scope.launch { scroll.animateScrollTo((line * lineStep).toInt()) }
    }

    // 输入停下来 500ms 后自动做一遍轻量语法检查，只在大文件外跑，避免拖慢输入
    LaunchedEffect(path, text) {
        if (text.isNotEmpty() && text.length < 120_000) {
            delay(500)
            liveIssues = com.gitstudio.editor.editor.SyntaxChecker.check(text, path)
        } else {
            liveIssues = emptyList()
        }
    }

    LaunchedEffect(path, text) {
        if (settings.autoSave && dirty) {
            delay(settings.autoSaveDelayMs.toLong())
            vm.saveActive(silent = true)
        }
    }

    Column(Modifier.fillMaxSize().background(palette.surface)) {
        // 标签栏
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surfaceRaised)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            state.tabs.forEach { tab ->
                val active = tab.path == path
                Row(
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .background(
                            if (active) palette.primarySoft else palette.surface,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable { vm.selectTab(tab.path) }
                        .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        tab.name + if (tab.dirty) " •" else "",
                        fontSize = 12.sp,
                        color = if (active) palette.primaryDeep else palette.textSecondary,
                        maxLines = 1
                    )
                    IconButton(
                        onClick = { vm.closeTab(tab.path) },
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Close,
                            null,
                            tint = palette.textTertiary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }

        // 面包屑 + 操作
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { vm.closeTab(path) }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Outlined.ArrowBack, "返回", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
            }
            Text(
                path,
                fontSize = 11.5.sp,
                fontFamily = FontFamily.Monospace,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                LanguageRegistry.displayName(path),
                fontSize = 10.5.sp,
                color = palette.textTertiary
            )
            Spacer(Modifier.width(8.dp))
            Text(
                if (dirty) "未保存" else "已保存",
                fontSize = 11.sp,
                color = if (dirty) palette.warning else palette.textTertiary
            )
            if (liveIssues.isNotEmpty()) {
                Text(
                    "${liveIssues.size} 处",
                    fontSize = 10.5.sp,
                    color = palette.warning
                )
            }
            IconButton(
                onClick = { syntaxIssues = liveIssues },
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    Icons.Outlined.Rule,
                    "语法检查",
                    tint = if (liveIssues.isEmpty()) palette.textSecondary else palette.warning,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(onClick = { vm.undoEdit() }, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Outlined.Undo,
                    "撤销",
                    tint = palette.textSecondary,
                    modifier = Modifier.size(17.dp)
                )
            }
            IconButton(onClick = { vm.redoEdit() }, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Outlined.Redo,
                    "重做",
                    tint = palette.textSecondary,
                    modifier = Modifier.size(17.dp)
                )
            }
            IconButton(onClick = { showGoto = true }, modifier = Modifier.size(34.dp)) {
                Icon(
                    Icons.Outlined.FormatListNumbered,
                    "跳到行",
                    tint = palette.textSecondary,
                    modifier = Modifier.size(17.dp)
                )
            }
            IconButton(onClick = { vm.undoEdit() }, modifier = Modifier.size(34.dp)) {
                Icon(
                    Icons.Outlined.Undo,
                    "撤销",
                    tint = palette.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(onClick = { vm.redoEdit() }, modifier = Modifier.size(34.dp)) {
                Icon(
                    Icons.Outlined.Redo,
                    "重做",
                    tint = palette.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(onClick = { showFind = !showFind }, modifier = Modifier.size(34.dp)) {
                Icon(
                    Icons.Outlined.Search,
                    "查找",
                    tint = if (showFind) palette.primary else palette.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(onClick = { vm.saveActive() }, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Outlined.Save, "保存", tint = palette.primary, modifier = Modifier.size(19.dp))
            }
        }

        if (showFind) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(palette.surfaceSunken.copy(alpha = 0.55f))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = findText,
                        onValueChange = { findText = it },
                        placeholder = { Text("查找") },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    IconButton(
                        onClick = { jumpToMatch(matchIndex - 1) },
                        enabled = matchCount > 0,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            Icons.Outlined.KeyboardArrowUp,
                            "上一处",
                            tint = if (matchCount > 0) palette.primaryDeep else palette.textTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = { jumpToMatch(matchIndex + 1) },
                        enabled = matchCount > 0,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            Icons.Outlined.KeyboardArrowDown,
                            "下一处",
                            tint = if (matchCount > 0) palette.primaryDeep else palette.textTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        if (findText.isEmpty()) "" else "${if (matchCount > 0) matchIndex + 1 else 0}/$matchCount",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (matchCount > 0) palette.primaryDeep else palette.textTertiary
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = replaceText,
                        onValueChange = { replaceText = it },
                        placeholder = { Text("替换为") },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    TextButton(
                        onClick = {
                            val range = matches.getOrNull(matchIndex)
                            if (range != null) {
                                vm.updateActiveText(text.replaceRange(range, replaceText))
                                jumpToMatch(matchIndex)
                            }
                        },
                        enabled = matchCount > 0,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("替换此条", fontSize = 12.sp, color = palette.primaryDeep)
                    }
                    Spacer(Modifier.width(6.dp))
                    Button(
                        onClick = {
                            if (findText.isNotEmpty()) {
                                vm.updateActiveText(text.replace(findText, replaceText))
                            }
                        },
                        enabled = findText.isNotEmpty() && matchCount > 0,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.primary)
                    ) {
                        Text("全部替换", fontSize = 12.sp)
                    }
                }
            }
        }

        // 代码区
        Row(
            Modifier
                .fillMaxSize()
                .background(palette.surface)
                .verticalScroll(scroll)
                .padding(vertical = 8.dp)
        ) {
            if (settings.showLineNumbers) {
                val lineCount = text.count { it == '\n' } + 1
                Text(
                    text = (1..lineCount).joinToString("\n"),
                    fontFamily = FontFamily.Monospace,
                    fontSize = settings.fontSize.sp,
                    lineHeight = (settings.fontSize + 6).sp,
                    color = palette.textTertiary.copy(alpha = 0.65f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                    modifier = Modifier
                        .width(44.dp)
                        .padding(end = 8.dp)
                )
            }

            BasicTextField(
                value = text,
                onValueChange = { fresh ->
                    vm.updateActiveText(AutoIndent.apply(text, fresh, settings.autoIndent))
                },
                textStyle = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = settings.fontSize.sp,
                    lineHeight = (settings.fontSize + 6).sp,
                    color = palette.text
                ),
                cursorBrush = SolidColor(palette.primary),
                visualTransformation = CodeHighlight(path, palette.dark),
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            )
        }
    }

    // 语法体检结果
    if (showGoto) {
        var lineError by remember { mutableStateOf(false) }
        val maxLine = text.count { it == '\n' } + 1
        AlertDialog(
            onDismissRequest = { showGoto = false },
            title = { Text("跳到指定行") },
            text = {
                Column {
                    OutlinedTextField(
                        value = gotoLine,
                        onValueChange = {
                            gotoLine = it.filter { ch -> ch.isDigit() }.take(7)
                            lineError = false
                        },
                        label = { Text("行号（1 - $maxLine）") },
                        singleLine = true,
                        isError = lineError,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (lineError) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "超出范围了，这个文件只有 $maxLine 行",
                            style = MaterialTheme.typography.bodySmall,
                            color = GitTheme.palette.danger
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val target = gotoLine.toIntOrNull() ?: 0
                    if (target !in 1..maxLine) {
                        lineError = true
                    } else {
                        val lineStep = with(density) { (settings.fontSize + 6).sp.toPx() }
                        showGoto = false
                        scope.launch {
                            scroll.animateScrollTo(((target - 1) * lineStep).toInt())
                        }
                    }
                }) { Text("跳转") }
            },
            dismissButton = {
                TextButton(onClick = { showGoto = false }) { Text("取消") }
            }
        )
    }

    syntaxIssues?.let { issues ->
        AlertDialog(
            onDismissRequest = { syntaxIssues = null },
            title = {
                Text(if (issues.isEmpty()) "没发现问题" else "发现 ${issues.size} 处问题")
            },
            text = {
                if (issues.isEmpty()) {
                    Text(
                        "括号、引号、注释都能对上。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                } else {
                    LazyColumn(Modifier.heightIn(max = 320.dp)) {
                        items(issues) { issue ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    "第 ${issue.line} 行",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    color = palette.primaryDeep,
                                    modifier = Modifier.width(64.dp)
                                )
                                Text(
                                    issue.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.text
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { syntaxIssues = null }) { Text("知道了") }
            }
        )
    }
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> "%.1f MB".format(bytes / 1024.0 / 1024.0)
    bytes >= 1024 -> "${bytes / 1024} KB"
    else -> "$bytes B"
}

private data class TreeRow(
    val path: String,
    val name: String,
    val depth: Int,
    val isDir: Boolean,
    val size: Long
)

/** 收集所有目录路径（含多级父目录） */
private fun collectDirs(paths: List<String>): Set<String> {
    val dirs = mutableSetOf<String>()
    paths.forEach { path ->
        var parent = path.substringBeforeLast('/', "")
        while (parent.isNotEmpty()) {
            dirs += parent
            parent = parent.substringBeforeLast('/', "")
        }
    }
    return dirs
}

/** 把扁平的路径清单摊成带层级的可见行，只有展开的目录才往下走 */
private fun flattenTree(
    files: List<com.gitstudio.editor.data.FileNode>,
    expanded: Set<String>
): List<TreeRow> {
    val filesByDir = files.groupBy { it.path.substringBeforeLast('/', "") }
    val dirsByParent = collectDirs(files.map { it.path }).groupBy { it.substringBeforeLast('/', "") }
    val rows = mutableListOf<TreeRow>()

    fun walk(prefix: String, depth: Int) {
        dirsByParent[prefix].orEmpty().sorted().forEach { dir ->
            rows += TreeRow(dir, dir.substringAfterLast('/'), depth, true, 0)
            if (dir in expanded) walk(dir, depth + 1)
        }
        filesByDir[prefix].orEmpty().sortedBy { it.name }.forEach { f ->
            rows += TreeRow(f.path, f.name, depth, false, f.size)
        }
    }
    walk("", 0)
    return rows
}
