package com.gitstudio.editor.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.MergeType
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.widget.Toast
import com.gitstudio.editor.MainViewModel
import com.gitstudio.editor.UiState
import com.gitstudio.editor.data.CommitInfo
import com.gitstudio.editor.data.NewRepoRequest
import com.gitstudio.editor.data.ProjectTemplate
import com.gitstudio.editor.data.RepoSummary
import com.gitstudio.editor.ui.components.MetricTile
import com.gitstudio.editor.ui.components.Pill
import com.gitstudio.editor.ui.components.SectionCard
import com.gitstudio.editor.ui.theme.GitTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RepoScreen(
    vm: MainViewModel,
    state: UiState,
    listMode: Boolean = false,
    onBackToList: () -> Unit = {},
    onEnterRepo: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenBranches: () -> Unit,
    onOpenSnapshots: () -> Unit,
    onGoChanges: () -> Unit,
    onOpenAi: () -> Unit = {},
    onOpenRules: () -> Unit = {},
    onOpenTodos: () -> Unit = {},
    onOpenTerminal: () -> Unit = {},
    onOpenCheck: () -> Unit = {},
    onOpenConflicts: () -> Unit = {},
    onSearch: () -> Unit = {}
) {
    if (!state.hasRepo || listMode) {
        WelcomeScreen(vm, state, onEnterRepo)
        return
    }

    val palette = GitTheme.palette
    var pendingUpdate by remember { mutableStateOf(false) }
    var offerUpdate by remember { mutableStateOf(false) }

    // 检查到远端有新提交时主动弹一次，用户点「稍后」就不再打扰
    LaunchedEffect(state.remoteBehind, state.remoteChecking) {
        if (!state.remoteChecking && state.remoteBehind == true) offerUpdate = true
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            HeaderCard(
                state = state,
                vm = vm,
                onBack = onBackToList,
                onOpenSettings = onOpenSettings,
                onRequestUpdate = { pendingUpdate = true }
            )
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(
                    value = state.commitCount.toString(),
                    label = "提交",
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    value = state.branches.size.toString(),
                    label = "分支",
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    value = state.changedCount.toString(),
                    label = "待处理",
                    modifier = Modifier.weight(1f),
                    tint = if (state.changedCount > 0) palette.warning else palette.text
                )
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surface, RoundedCornerShape(16.dp))
                    .border(1.dp, palette.divider.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                    .clickable { onOpenAi() }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(30.dp)
                        .background(palette.primarySoft, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Outlined.AutoAwesome,
                        null,
                        tint = palette.primaryDeep,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("助手", style = MaterialTheme.typography.titleSmall, color = palette.text)
                    Text(
                        "起草提交信息 · 解读文件 · 检查改动",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textTertiary
                    )
                }
                Pill("内置", palette.secondary, palette.secondarySoft)
            }
        }

        item {
            QuickActions(
                state = state,
                onStageAll = { vm.stageAll() },
                onStash = { vm.stash() },
                onStashPop = { vm.stashPop() },
                onTag = { vm.createTag("v" + dateStamp(), "") },
                onBranches = onOpenBranches,
                onStats = onOpenStats,
                onSnapshots = onOpenSnapshots,
                onSearch = onSearch,
                onTodos = onOpenTodos,
                onTerminal = onOpenTerminal,
                onCheck = onOpenCheck,
                onConflicts = onOpenConflicts,
                onRules = onOpenRules,
                onSettings = onOpenSettings,
                onCloseRepo = { vm.closeRepo() }
            )
        }

        item {
            SectionCard(
                title = "最近提交",
                subtitle = if (state.commits.isEmpty()) "还没有提交" else "点击查看详情",
                trailing = {
                    TextButton(onClick = onGoChanges) { Text("去提交") }
                }
            ) {
                if (state.commits.isEmpty()) {
                    Column {
                        Text(
                            "这个仓库还没有任何提交。编辑文件后，到「更改」页暂存并提交。",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                } else {
                    Column {
                        state.commits.take(6).forEachIndexed { index, commit ->
                            CommitRow(commit)
                            if (index != state.commits.take(6).lastIndex) {
                                Spacer(Modifier.height(6.dp))
                            }
                        }
                    }
                }
            }
        }

        item {
            val palette2 = GitTheme.palette
            val uri = androidx.compose.ui.platform.LocalUriHandler.current
            SectionCard(
                title = "远程构建",
                subtitle = if (state.ciRuns.isEmpty()) "GitHub Actions"
                else "最近 ${state.ciRuns.size} 次运行",
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = { vm.ciRefresh() },
                            enabled = !state.ciLoading,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            if (state.ciLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(13.dp),
                                    strokeWidth = 1.6.dp,
                                    color = palette2.primaryDeep
                                )
                            } else {
                                Icon(
                                    Icons.Outlined.Refresh,
                                    null,
                                    tint = palette2.primaryDeep,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                        TextButton(
                            onClick = { vm.ciDownloadArtifact() },
                            enabled = !state.ciLoading,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("下载产物", fontSize = 12.sp, color = palette2.textSecondary)
                        }
                        TextButton(
                            onClick = { vm.ciDispatch() },
                            enabled = !state.ciDispatching,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                        ) {
                            Text(
                                if (state.ciDispatching) "触发中…" else "立即构建",
                                fontSize = 12.sp,
                                color = palette2.primaryDeep
                            )
                        }
                    }
                }
            ) {
                Column {
                    state.ciMessage?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette2.textSecondary
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    if (state.ciRuns.isEmpty()) {
                        Text(
                            "提交里带了 .github/workflows/android.yml 之后，这里就能一键让云端打包，手机不用自己编译。",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette2.textTertiary
                        )
                    } else {
                        state.ciRuns.take(5).forEachIndexed { i, run ->
                            val (dot, label) = when {
                                run.status != "completed" -> palette2.warning to "进行中"
                                run.conclusion == "success" -> palette2.secondary to "成功"
                                run.conclusion == "cancelled" -> palette2.textTertiary to "已取消"
                                else -> palette2.danger to "失败"
                            }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { if (run.url.isNotBlank()) uri.openUri(run.url) }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    Modifier
                                        .size(7.dp)
                                        .background(dot, CircleShape)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "#${run.number} ${run.name}",
                                        fontSize = 12.5.sp,
                                        color = palette2.text,
                                        maxLines = 1
                                    )
                                    Text(
                                        "${run.branch} · ${run.event} · ${run.createdAt.take(16).replace('T', ' ')}",
                                        fontSize = 10.sp,
                                        color = palette2.textTertiary,
                                        maxLines = 1
                                    )
                                }
                                Text(label, fontSize = 11.sp, color = dot)
                                Spacer(Modifier.width(4.dp))
                                TextButton(
                                    onClick = { vm.ciOpenLog(run) },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                ) {
                                    Text("日志", fontSize = 11.sp, color = palette2.primaryDeep)
                                }
                            }
                            if (i != state.ciRuns.take(5).lastIndex) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(1.dp)
                                        .background(palette2.divider)
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            SectionCard(
                title = "最近打开",
                subtitle = "多仓库工作区，点击切换"
            ) {
                if (state.recents.isEmpty()) {
                    Text(
                        "新建或克隆一个仓库后会出现在这里。",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textTertiary
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "已绑定 ${state.recents.count { vm.remoteSlugFor(it.path) != null }} / ${state.recents.size} 个项目",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textTertiary,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { vm.pushAllProjects() },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("全部推送", fontSize = 11.sp, color = palette.primaryDeep)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Column {
                        state.recents.forEach { recent ->
                            RecentRow(
                                recent = recent,
                                active = recent.path == state.repoPath,
                                onOpen = { vm.openRepo(recent.path); onEnterRepo() },
                                onRemove = { vm.removeRecent(recent.path) },
                                onTogglePin = { vm.togglePin(recent.path) },
                                remoteSlug = vm.remoteSlugFor(recent.path),
                                unpushed = vm.hasUnpushedFor(recent.path)
                            )
                        }
                    }
                }
            }
        }

        item {
            val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
            val workspace = vm.workspacePath()
            SectionCard(title = "工作区", subtitle = "文件管理器里就是这个目录") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        workspace.ifBlank { "读取中…" },
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                        color = palette.textSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            clipboard.setText(androidx.compose.ui.text.AnnotatedString(workspace))
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text("复制路径", fontSize = 11.sp, color = palette.primaryDeep)
                    }
                    if (state.repoPath.contains("/files/projects/")) {
                        TextButton(
                            onClick = { vm.moveRepoToPublic() },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("迁到公共目录", fontSize = 11.sp, color = palette.warning)
                        }
                    }
                }
            }
        }

        item {
            val uri2 = androidx.compose.ui.platform.LocalUriHandler.current
            SectionCard(
                title = "GitHub 仓库",
                subtitle = "直接调 API，不看网页",
                trailing = {
                    TextButton(
                        onClick = { vm.ghProbe() },
                        enabled = !state.ghBusy,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(if (state.ghBusy) "查询中…" else "检查", fontSize = 11.sp, color = palette.primaryDeep)
                    }
                }
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "账号",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textTertiary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            state.ghLogin.ifBlank { "还没查" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.text,
                            fontFamily = FontFamily.Monospace
                        )
                        Spacer(Modifier.width(8.dp))
                        if (state.ghScopes.isNotBlank()) {
                            Pill(
                                if (state.ghCanCreate) "可建仓" else "缺 repo",
                                if (state.ghCanCreate) palette.secondary else palette.danger,
                                if (state.ghCanCreate) palette.secondarySoft else palette.surfaceSunken
                            )
                        } else if (state.ghLogin.isNotBlank()) {
                            Pill("fine-grained", palette.textSecondary, palette.surfaceSunken)
                        }
                    }
                    if (state.ghScopes.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "scope：${state.ghScopes}",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = palette.textTertiary
                        )
                    }
                    if (state.ghNote.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            state.ghNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (state.ghRepoExists == false) palette.warning else palette.textSecondary
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { vm.ghCreateAndPush() },
                            enabled = !state.ghBusy,
                            shape = RoundedCornerShape(11.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp)
                        ) {
                            Icon(Icons.Outlined.Add, null, Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("建仓并推送", fontSize = 12.sp)
                        }
                        TextButton(
                            onClick = { vm.push() },
                            enabled = !state.ghBusy,
                            shape = RoundedCornerShape(11.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text("一键推送", fontSize = 12.sp, color = palette.primaryDeep)
                        }
                        if (state.remoteUrl.isNotBlank()) {
                            TextButton(
                                onClick = {
                                    uri2?.openUri(state.remoteUrl.removeSuffix(".git"))
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text("打开", fontSize = 12.sp, color = palette.textSecondary)
                            }
                        }
                    }
                }
            }
        }

        item {
            if (state.termOpen) {
                TerminalPanel(
                    vm = vm,
                    state = state,
                    embedded = true,
                    height = 300.dp,
                    onExpand = onOpenTerminal,
                    onClose = { vm.setTerminalOpen(false) }
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0B110C), RoundedCornerShape(12.dp))
                        .border(1.dp, Color(0xFF17241A), RoundedCornerShape(12.dp))
                        .clickable { vm.setTerminalOpen(true) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "▸ 终端",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = Color(0xFF3BF07C)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        state.termLines.lastOrNull()?.text?.take(60) ?: "已收起，点一下展开",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        color = Color(0xFF4E6354),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item {
            val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
            SectionCard(
                title = "远程地址",
                subtitle = when {
                    state.remoteUrl.isBlank() -> "还没有配置"
                    state.remoteOwn -> "这个项目专用"
                    else -> "来自全局设置"
                },
                trailing = {
                    if (state.remoteUrl.isNotBlank() && state.remoteOwn) {
                        TextButton(onClick = { vm.clearRepoRemote() }) {
                            Text("清掉", fontSize = 11.sp, color = palette.danger)
                        }
                    }
                }
            ) {
                Column {
                    Text(
                        state.remoteUrl.ifBlank { "未设置：推送时会按项目名在 GitHub 建一个" },
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = if (state.remoteUrl.isBlank()) palette.textTertiary else palette.textSecondary
                    )
                    if (state.remoteUrl.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "浏览器里若显示 Access restricted，是网页侧被限制，不影响推送；仓库在不在以上面「GitHub 仓库」卡的 API 结果为准。",
                            fontSize = 9.5.sp,
                            color = palette.textTertiary
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = {
                                    clipboard.setText(androidx.compose.ui.text.AnnotatedString(state.remoteUrl))
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text("复制地址", fontSize = 11.sp, color = palette.primaryDeep)
                            }
                            TextButton(
                                onClick = { vm.checkRemoteUpdate() },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text("比对远端", fontSize = 11.sp, color = palette.primaryDeep)
                            }
                        }
                    }
                }
            }
        }

        item {
            val size = state.repoSize
            LaunchedEffect(state.repoPath) {
                if (state.repoPath.isNotBlank() && size == null) vm.loadRepoSize()
            }
            fun human(b: Long): String = when {
                b >= 1024L * 1024 * 1024 -> String.format("%.2f GB", b / 1024.0 / 1024 / 1024)
                b >= 1024L * 1024 -> String.format("%.1f MB", b / 1024.0 / 1024)
                b >= 1024 -> String.format("%.0f KB", b / 1024.0)
                else -> "$b B"
            }
            SectionCard(
                title = "仓库体积",
                subtitle = "手机上最该盯的两个数：.git 和工作区"
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            size?.let { human(it.gitBytes) } ?: if (state.repoSizeBusy) "统计中…" else "—",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.text
                        )
                        Text(".git 历史", style = MaterialTheme.typography.bodySmall, color = palette.textTertiary)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            size?.let { human(it.workBytes) } ?: "—",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.text
                        )
                        Text("工作区文件", style = MaterialTheme.typography.bodySmall, color = palette.textTertiary)
                    }
                    TextButton(
                        onClick = { vm.loadRepoSize() },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(if (state.repoSizeBusy) "统计中" else "重新统计", fontSize = 11.sp, color = palette.primaryDeep)
                    }
                }
                if (size != null) {
                    val total = (size.gitBytes + size.workBytes).coerceAtLeast(1)
                    Spacer(Modifier.height(10.dp))
                    val gitFrac = size.gitBytes.toFloat() / total
                    Row(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))) {
                        Box(Modifier.weight(gitFrac.coerceAtLeast(0.02f)).fillMaxHeight().background(palette.primary))
                        Box(Modifier.weight((1f - gitFrac).coerceAtLeast(0.02f)).fillMaxHeight().background(palette.primarySoft))
                    }
                    Spacer(Modifier.height(10.dp))
                    size.dirs.forEach { (name, bytes) ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                name,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                            Text(human(bytes), style = MaterialTheme.typography.bodySmall, color = palette.textTertiary)
                            if (name != "(根目录)") {
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "忽略",
                                    fontSize = 10.sp,
                                    color = palette.primaryDeep,
                                    modifier = Modifier
                                        .clickable { vm.ignoreFile("$name/") }
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    if (size.bigFiles.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text("较大的文件", style = MaterialTheme.typography.bodySmall, color = palette.textTertiary)
                        size.bigFiles.forEach { (f, bytes) ->
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    f,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    color = palette.textSecondary,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(human(bytes), fontSize = 10.sp, color = palette.warning)
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "忽略",
                                    fontSize = 10.sp,
                                    color = palette.primaryDeep,
                                    modifier = Modifier
                                        .clickable { vm.ignoreFile(f) }
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = { vm.appendAndroidGitignore() },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text("补全 Android 忽略", fontSize = 11.sp, color = palette.primaryDeep)
                        }
                    }
                    if (size.gitBytes > 50L * 1024 * 1024) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            ".git 已经超过 50MB：大文件进过一次历史就会一直在，后续可以配合 git size 看是哪些文件撑起来的。",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.warning
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }

    state.pullGuard?.let { guard ->
        AlertDialog(
            onDismissRequest = { vm.dismissPullGuard() },
            title = { Text("拉取会覆盖本地改动") },
            text = {
                Column {
                    Text(
                        "本地有 ${guard.dirtyFiles} 个文件改动还没提交。拉取会把工作区对齐到远端，这些改动会被冲掉。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.text
                    )
                    if (guard.aheadCommits > 0) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "另外还有 ${guard.aheadCommits} 个本地提交没推送，拉取后会自动存成 backup/ 分支。",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.warning
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "建议「先提交再拉」：改动会变成一次提交留在历史里，不丢东西。",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.commitThenPull() }) { Text("先提交再拉", color = palette.primaryDeep) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { vm.pullForce() }) { Text("丢弃改动并拉", color = palette.danger) }
                    TextButton(onClick = { vm.dismissPullGuard() }) { Text("取消") }
                }
            }
        )
    }

    if (state.ciLogLoading || state.ciLog.isNotBlank()) {
        AlertDialog(
            onDismissRequest = { vm.ciCloseLog() },
            title = {
                Column {
                    Text("构建日志", style = MaterialTheme.typography.titleMedium)
                    Text(
                        state.ciLogTitle,
                        fontSize = 11.sp,
                        color = palette.textTertiary
                    )
                }
            },
            text = {
                if (state.ciLogLoading) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = palette.primaryDeep
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("正在拉日志…", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                } else {
                    Column(
                        Modifier
                            .height(360.dp)
                            .verticalScroll(rememberScrollState())
                            .background(palette.surfaceSunken, RoundedCornerShape(8.dp))
                            .padding(8.dp)
                    ) {
                        Text(
                            state.ciLog,
                            fontSize = 9.5.sp,
                            fontFamily = FontFamily.Monospace,
                            color = palette.text,
                            lineHeight = 13.sp
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.ciCloseLog() }) { Text("关闭") }
            }
        )
    }

    if (pendingUpdate || offerUpdate) {
        AlertDialog(
            onDismissRequest = {
                pendingUpdate = false
                offerUpdate = false
            },
            title = { Text(if (state.remoteBehind == true) "发现远端更新" else "更新远端") },
            text = {
                Column {
                    if (state.remoteSha.isNotEmpty()) {
                        Text(
                            "远端最新提交 ${state.remoteSha.take(7)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.text
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                    Text(
                        "更新会把本地分支对齐到远端。当前状态会先打包成快照，并留一个 backup 分支，随时能切回来。",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingUpdate = false
                    offerUpdate = false
                    vm.pull()
                }) { Text("立即更新") }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingUpdate = false
                    offerUpdate = false
                }) { Text("稍后") }
            }
        )
    }
}

@Composable
private fun HeaderCard(
    state: UiState,
    vm: MainViewModel,
    onBack: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onRequestUpdate: () -> Unit = {}
) {
    val palette = GitTheme.palette
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                androidx.compose.ui.graphics.Brush.linearGradient(
                    listOf(
                        palette.primarySoft,
                        palette.surface,
                        palette.accentSoft.copy(alpha = 0.55f)
                    )
                ),
                RoundedCornerShape(22.dp)
            )
            .border(
                width = 1.dp,
                brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(
                        androidx.compose.ui.graphics.Color.White.copy(alpha = 0.85f),
                        palette.divider.copy(alpha = 0.35f)
                    )
                ),
                shape = RoundedCornerShape(22.dp)
            )
            .shadow(12.dp, RoundedCornerShape(22.dp), ambientColor = palette.primary.copy(alpha = 0.16f), spotColor = palette.primary.copy(alpha = 0.20f))
            .padding(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(40.dp)
                    .background(palette.primary, RoundedCornerShape(12.dp))
                    .clickable { onBack() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Outlined.ArrowBack,
                    contentDescription = "返回项目列表",
                    tint = androidx.compose.ui.graphics.Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    state.repoName,
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.text
                )
                Text(
                    state.repoPath,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Pill(
                    text = state.branch,
                    color = palette.primaryDeep,
                    background = palette.surface.copy(alpha = 0.9f)
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    "${state.commitCount} 次提交",
                    fontSize = 10.5.sp,
                    color = palette.textTertiary
                )
            }
            // 设置按钮由全局浮动齿轮负责（永远在屏幕右上），这里不再重复放一个
        }

        Spacer(Modifier.height(16.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { vm.push() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.primary,
                    contentColor = androidx.compose.ui.graphics.Color.White
                ),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Outlined.ArrowUpward, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("推送", fontSize = 13.sp)
            }
            OutlinedButton(
                onClick = { vm.pull() },
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Outlined.ArrowDownward, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("拉取", fontSize = 13.sp)
            }
            OutlinedButton(
                onClick = { vm.sync() },
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Outlined.Refresh, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("同步", fontSize = 13.sp)
            }
            OutlinedButton(
                onClick = { vm.refresh() },
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Outlined.Refresh, null, Modifier.size(16.dp))
            }
        }

        Spacer(Modifier.height(12.dp))
        RemoteStatusRow(state, vm, onOpenSettings, onRequestUpdate)
    }
}

@Composable
private fun RemoteStatusRow(
    state: UiState,
    vm: MainViewModel,
    onOpenSettings: () -> Unit = {},
    onRequestUpdate: () -> Unit = {}
) {
    val palette = GitTheme.palette
    val behind = state.remoteBehind
    val dotColor = when {
        state.remoteChecking -> palette.textTertiary
        behind == true -> palette.warning
        behind == false -> palette.secondary
        else -> palette.textTertiary
    }
    val hasRemote = state.remoteSlug.isNotBlank()
    val text = when {
        !hasRemote && state.remoteHasToken -> "还没配远程仓库：推送时会自动在 GitHub 建一个"
        !hasRemote -> "还没配远程仓库：设置里填个 Token，推送时自动建"
        state.remoteChecking -> "正在检查 ${state.remoteSlug}…"
        state.remoteVerified == false -> "${state.remoteSlug} 读不到（检查 Token 权限）"
        behind == true -> "远端有新提交 ${state.remoteSha.take(7)}"
        behind == false -> "${state.remoteSlug} 已是最新"
        else -> "${state.remoteSlug} · 还没检查"
    }

    Row(
        Modifier
            .fillMaxWidth()
            .background(palette.surface.copy(alpha = 0.72f), RoundedCornerShape(12.dp))
            .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(7.dp).background(dotColor, CircleShape))
        Spacer(Modifier.width(8.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = if (behind == true) palette.warning else palette.textSecondary,
            modifier = Modifier.weight(1f),
            maxLines = 1
        )
        if (state.remoteChecking) {
            CircularProgressIndicator(
                color = palette.primary,
                strokeWidth = 1.8.dp,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
        } else if (behind == true) {
            TextButton(
                onClick = onRequestUpdate,
                contentPadding = PaddingValues(horizontal = 10.dp)
            ) {
                Icon(Icons.Outlined.CloudDownload, null, Modifier.size(15.dp), tint = palette.warning)
                Spacer(Modifier.width(4.dp))
                Text("更新", fontSize = 12.sp, color = palette.warning)
            }
        } else if (!hasRemote) {
            TextButton(
                onClick = onOpenSettings,
                contentPadding = PaddingValues(horizontal = 10.dp)
            ) {
                Icon(Icons.Outlined.Settings, null, Modifier.size(15.dp), tint = palette.primaryDeep)
                Spacer(Modifier.width(4.dp))
                Text("去配置", fontSize = 12.sp, color = palette.primaryDeep)
            }
        } else {
            TextButton(
                onClick = { vm.checkRemoteUpdate() },
                contentPadding = PaddingValues(horizontal = 10.dp)
            ) {
                Icon(Icons.Outlined.Refresh, null, Modifier.size(15.dp), tint = palette.primaryDeep)
                Spacer(Modifier.width(4.dp))
                Text("检查", fontSize = 12.sp, color = palette.primaryDeep)
            }
        }
    }
}

@Composable
private fun QuickActions(
    state: UiState,
    onStageAll: () -> Unit,
    onStash: () -> Unit,
    onStashPop: () -> Unit,
    onTag: () -> Unit,
    onBranches: () -> Unit,
    onStats: () -> Unit,
    onSnapshots: () -> Unit,
    onSearch: () -> Unit,
    onTodos: () -> Unit,
    onTerminal: () -> Unit,
    onCheck: () -> Unit,
    onConflicts: () -> Unit,
    onRules: () -> Unit,
    onSettings: () -> Unit,
    onCloseRepo: () -> Unit
) {
    val palette = GitTheme.palette
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    data class Quick(
        val label: String,
        val icon: androidx.compose.ui.graphics.vector.ImageVector,
        val tint: androidx.compose.ui.graphics.Color,
        val bg: androidx.compose.ui.graphics.Color,
        val action: () -> Unit
    )

    val actions = listOf(
        Quick("全部暂存", Icons.Outlined.Add, palette.primaryDeep, palette.primarySoft) { onStageAll() },
        Quick("Stash", Icons.Outlined.Layers, palette.secondary, palette.secondarySoft) { onStash() },
        Quick("恢复 Stash", Icons.Outlined.BookmarkBorder, palette.secondary, palette.secondarySoft) { onStashPop() },
        Quick("打个标签", Icons.Outlined.Sell, palette.accent, palette.accentSoft) { onTag() },
        Quick("分支管理", Icons.Outlined.AccountTree, palette.primaryDeep, palette.primarySoft) { onBranches() },
        Quick("统计", Icons.Outlined.Insights, palette.secondary, palette.secondarySoft) { onStats() },
        Quick("快照备份", Icons.Outlined.Inventory2, palette.accent, palette.accentSoft) { onSnapshots() },
        Quick("项目搜索", Icons.Outlined.Search, palette.primaryDeep, palette.primarySoft) { onSearch() },
        Quick("项目列表", Icons.Outlined.FolderOpen, palette.secondary, palette.secondarySoft) { onCloseRepo() },
        Quick("待办扫描", Icons.Outlined.Checklist, palette.accent, palette.accentSoft) { onTodos() },
        Quick("终端", Icons.Outlined.Terminal, palette.primaryDeep, palette.primarySoft) { onTerminal() },
        Quick("拦截规则", Icons.Outlined.Block, palette.primaryDeep, palette.primarySoft) { onRules() },
        Quick(
            if (state.conflictHunks.isEmpty()) "冲突处理" else "冲突 ${state.conflictHunks.size} 处",
            Icons.Outlined.MergeType,
            if (state.conflictHunks.isEmpty()) palette.secondary else palette.danger,
            if (state.conflictHunks.isEmpty()) palette.secondarySoft else palette.warningBg
        ) { onConflicts() },
        Quick("项目体检", Icons.Outlined.FactCheck, palette.primaryDeep, palette.primarySoft) { onCheck() },
        Quick("复制路径", Icons.Outlined.ContentCopy, palette.textSecondary, palette.surfaceSunken) {
            clipboard.setText(AnnotatedString(state.repoPath))
            Toast.makeText(context, "路径已复制", Toast.LENGTH_SHORT).show()
        }
    )

    BoxWithConstraints {
    val perRow = if (maxWidth >= 560.dp) 5 else 3
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        actions.chunked(perRow).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { item ->
                    QuickTile(
                        label = item.label,
                        icon = item.icon,
                        tint = item.tint,
                        bg = item.bg,
                        modifier = Modifier.weight(1f),
                        onClick = item.action
                    )
                }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    }
}

@Composable
private fun QuickTile(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: androidx.compose.ui.graphics.Color,
    bg: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = GitTheme.palette
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = androidx.compose.animation.core.tween(110),
        label = "tileScale"
    )
    Column(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .shadow(4.dp, RoundedCornerShape(16.dp), ambientColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.04f), spotColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.04f))
            .clip(RoundedCornerShape(16.dp))
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(palette.surfaceRaised, palette.surface)
                )
            )
            .border(1.dp, palette.divider.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(32.dp)
                .background(bg, RoundedCornerShape(11.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(
            label,
            fontSize = 10.5.sp,
            color = palette.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CommitRow(commit: CommitInfo) {
    val palette = GitTheme.palette
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(8.dp)
                .background(palette.secondary, CircleShape)
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                commit.summary.ifBlank { "(无提交信息)" },
                style = MaterialTheme.typography.bodyMedium,
                color = palette.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "${commit.author} · ${formatTime(commit.timeSeconds)}",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textTertiary
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            commit.shortSha,
            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
            fontSize = 11.sp,
            color = palette.textTertiary
        )
    }
}

@Composable
private fun RecentRow(
    recent: RepoSummary,
    active: Boolean,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
    onTogglePin: (() -> Unit)? = null,
    remoteSlug: String? = null,
    unpushed: Boolean = false
) {
    val palette = GitTheme.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(32.dp)
                .background(
                    if (active) palette.primarySoft else palette.surfaceSunken,
                    RoundedCornerShape(10.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Outlined.FolderOpen,
                null,
                tint = if (active) palette.primaryDeep else palette.textSecondary,
                modifier = Modifier.size(17.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                recent.name,
                style = MaterialTheme.typography.bodyMedium,
                color = if (active) palette.primary else palette.text
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${recent.branch} · ${recent.commitCount} 次提交",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textTertiary
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    remoteSlug ?: "未绑定远程",
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 9.5.sp,
                    color = if (remoteSlug != null) palette.primaryDeep else palette.textTertiary.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .background(
                            if (remoteSlug != null) palette.primarySoft else palette.surfaceSunken,
                            RoundedCornerShape(5.dp)
                        )
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                )
                if (unpushed) {
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "待推送",
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 9.5.sp,
                        color = palette.warning,
                        modifier = Modifier
                            .background(palette.warningBg, RoundedCornerShape(5.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
        }
        if (onTogglePin != null) {
            IconButton(onClick = onTogglePin, modifier = Modifier.size(32.dp)) {
                Icon(
                    if (recent.pinned) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                    if (recent.pinned) "取消置顶" else "置顶",
                    tint = if (recent.pinned) palette.accent else palette.textTertiary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        IconButton(onClick = onRemove, modifier = Modifier.size(34.dp)) {
            Icon(
                Icons.Outlined.Close,
                null,
                tint = palette.textTertiary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun WelcomeScreen(vm: MainViewModel, state: UiState, onEnterRepo: () -> Unit = {}) {
    val palette = GitTheme.palette
    var showNew by remember { mutableStateOf(false) }
    var showClone by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
        contentPadding = PaddingValues(20.dp)
    ) {
        item {
            Spacer(Modifier.height(28.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(
                        androidx.compose.ui.graphics.Brush.linearGradient(
                            listOf(palette.primarySoft, palette.surface, palette.accentSoft.copy(alpha = 0.6f))
                        ),
                        RoundedCornerShape(24.dp)
                    )
                    .border(1.dp, palette.divider.copy(alpha = 0.45f), RoundedCornerShape(24.dp))
                    .padding(20.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "GitStudio",
                            style = MaterialTheme.typography.displaySmall,
                            color = palette.text
                        )
                    }
                    Icon(
                        Icons.Outlined.AccountTree,
                        null,
                        tint = palette.primary.copy(alpha = 0.22f),
                        modifier = Modifier.size(44.dp)
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
        }

        item {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(palette.surface, RoundedCornerShape(20.dp))
                    .border(1.dp, palette.divider.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
                    .padding(20.dp)
            ) {
                Text("开始", style = MaterialTheme.typography.titleMedium, color = palette.text)
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = { showNew = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary)
                ) {
                    Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("新建本地仓库")
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { showClone = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Outlined.CloudDownload, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("克隆 GitHub 仓库")
                }
            }
        }

        item {
            Spacer(Modifier.height(20.dp))
            SectionCard(title = "最近打开") {
                if (state.recents.isEmpty()) {
                    Text(
                        "还没有记录。",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textTertiary
                    )
                } else {
                    Column {
                        state.recents.forEach { recent ->
                            RecentRow(
                                recent = recent,
                                active = false,
                                onOpen = { vm.openRepo(recent.path); onEnterRepo() },
                                onRemove = { vm.removeRecent(recent.path) },
                                onTogglePin = { vm.togglePin(recent.path) },
                                remoteSlug = vm.remoteSlugFor(recent.path),
                                unpushed = vm.hasUnpushedFor(recent.path)
                            )
                        }
                    }
                }
            }
        }

    }

    if (showNew) {
        NewRepoDialog(
            defaultToken = vm.settings.collectAsState().value.remote.token,
            onDismiss = { showNew = false },
            onConfirm = { request ->
                showNew = false
                vm.createRepo(request)
                onEnterRepo()
            }
        )
    }
    if (showClone) {
        CloneDialog(
            defaultBranch = "main",
            onDismiss = { showClone = false },
            onConfirm = { url, token, branch, name ->
                showClone = false
                vm.cloneRepo(url, token, branch, name)
                onEnterRepo()
            }
        )
    }
}

@Composable
fun NewRepoDialog(
    defaultToken: String = "",
    onDismiss: () -> Unit,
    onConfirm: (NewRepoRequest) -> Unit
) {
    val palette = GitTheme.palette
    var name by remember { mutableStateOf("my-project") }
    var template by remember { mutableStateOf(ProjectTemplate.EMPTY) }
    var createRemote by remember { mutableStateOf(true) }
    var remoteName by remember { mutableStateOf("") }
    var private by remember { mutableStateOf(true) }
    var token by remember { mutableStateOf(defaultToken) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新建仓库") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("项目名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(14.dp))
                Text("从模板开始", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ProjectTemplate.entries.chunked(3).forEach { rowItems ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            rowItems.forEach { item ->
                                val active = item == template
                                Column(
                                    Modifier
                                        .weight(1f)
                                        .background(
                                            if (active) palette.primarySoft else palette.surfaceSunken,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .border(
                                            1.dp,
                                            if (active) palette.primary.copy(alpha = 0.5f) else palette.divider,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable { template = item }
                                        .padding(horizontal = 8.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        item.title,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (active) palette.primaryDeep else palette.text,
                                        maxLines = 1
                                    )
                                    Text(
                                        item.desc,
                                        fontSize = 9.sp,
                                        color = palette.textTertiary,
                                        maxLines = 2
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.surfaceSunken)
                        .clickable { createRemote = !createRemote }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("同时创建 GitHub 远程仓库", style = MaterialTheme.typography.bodyMedium, color = palette.text)
                        Text(
                            "建好后自动推送首个提交，并记住地址与 Token",
                            fontSize = 10.sp,
                            color = palette.textTertiary
                        )
                    }
                    Switch(checked = createRemote, onCheckedChange = { createRemote = it })
                }
                AnimatedVisibility(visible = createRemote) {
                    Column {
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = remoteName,
                            onValueChange = { remoteName = it },
                            label = { Text("远程仓库名（留空同名）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("私有仓库", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                            Switch(checked = private, onCheckedChange = { private = it })
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = token,
                            onValueChange = { token = it },
                            label = { Text("GitHub Token（留空用设置里的）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    if (createRemote) "本地建在 projects/$name，GitHub 上会新建同名仓库并推送 main 分支。"
                    else "建好后会自动写入模板文件并做一次初始提交，位置在 projects/$name。",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textTertiary
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(
                    NewRepoRequest(
                        name = name,
                        template = template,
                        createRemote = createRemote,
                        remoteName = remoteName,
                        private = private,
                        token = token
                    )
                )
            }) { Text("创建") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@Composable
fun CloneDialog(
    defaultBranch: String,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, String) -> Unit
) {
    var url by remember { mutableStateOf("https://github.com/owner/repo.git") }
    var token by remember { mutableStateOf("") }
    var branch by remember { mutableStateOf(defaultBranch) }
    var name by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("克隆 GitHub 仓库") },
        text = {
            Column {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("仓库地址") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text("Personal Access Token") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = branch,
                        onValueChange = { branch = it },
                        label = { Text("分支") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("本地目录") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "公开仓库可以不填 Token；私有仓库才需要，权限建议只勾 repo。Token 只存本机加密存储。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(url, token, branch, name) },
                enabled = url.isNotBlank()
            ) { Text("克隆") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

private fun formatTime(seconds: Long): String {
    if (seconds <= 0) return "未知时间"
    val sdf = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
    return sdf.format(Date(seconds * 1000))
}

private fun dateStamp(): String =
    SimpleDateFormat("yy.MM", Locale.getDefault()).format(Date())