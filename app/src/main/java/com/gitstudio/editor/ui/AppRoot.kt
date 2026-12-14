package com.gitstudio.editor.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitstudio.editor.MainViewModel
import com.gitstudio.editor.ui.components.GlassPanel
import com.gitstudio.editor.ui.components.Pill
import com.gitstudio.editor.ui.screens.AiScreen
import com.gitstudio.editor.ui.screens.AiSessionsScreen
import com.gitstudio.editor.ui.screens.BranchesScreen
import com.gitstudio.editor.ui.screens.ChangesScreen
import com.gitstudio.editor.ui.screens.EditorScreen
import com.gitstudio.editor.ui.screens.HistoryScreen
import com.gitstudio.editor.ui.screens.RepoScreen
import com.gitstudio.editor.ui.screens.RulesScreen
import com.gitstudio.editor.ui.screens.SearchScreen
import com.gitstudio.editor.ui.screens.SettingsScreen
import com.gitstudio.editor.ui.screens.SnapshotsScreen
import com.gitstudio.editor.ui.screens.StatsScreen
import com.gitstudio.editor.ui.theme.GitTheme

private data class Tab(val id: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("repo", "仓库", Icons.Outlined.FolderOpen),
    Tab("changes", "更改", Icons.Outlined.EditNote),
    Tab("editor", "编辑", Icons.Outlined.Code),
    Tab("history", "历史", Icons.Outlined.History),
    Tab("snapshots", "备份", Icons.Outlined.CloudUpload)
)

@Composable
fun AppRoot(vm: MainViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val palette = GitTheme.palette

    var tab by rememberSaveable { mutableStateOf("repo") }
    var overlay by rememberSaveable { mutableStateOf<String?>(null) }
    var listMode by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            vm.consumeMessage()
        }
    }
    LaunchedEffect(state.error) {
        state.error?.let {
            snackbar.showSnackbar(it)
            vm.consumeError()
        }
    }

    BackHandler(enabled = overlay != null) { overlay = null }

    val context = androidx.compose.ui.platform.LocalContext.current
    val upd = state.appUpdate

    if (upd != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { vm.dismissAppUpdate() },
            title = { Text("发现新版本 ${upd.version}") },
            text = {
                Column {
                    Text(
                        "当前是 0.9.x，新版本已发布在 GitHub Releases。",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    if (upd.notes.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            upd.notes.take(400),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.text
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val url = upd.apkUrl ?: upd.pageUrl
                    runCatching {
                        context.startActivity(
                            android.content.Intent(
                                android.content.Intent.ACTION_VIEW,
                                android.net.Uri.parse(url)
                            )
                        )
                    }
                    vm.dismissAppUpdate()
                }) { Text("去下载") }
            },
            dismissButton = {
                TextButton(onClick = { vm.dismissAppUpdate() }) { Text("稍后") }
            }
        )
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 700.dp
        val title = when (overlay) {
            "settings" -> "设置"
            "stats" -> "统计"
            "branches" -> "分支"
            "ai" -> "助手"
            "search" -> "搜索"
            "rules" -> "拦截规则"
            "aiSessions" -> "对话"
            else -> ""
        }

        val topBar: @Composable () -> Unit = {
            if (overlay != null) {
                OverlayBar(title = title, onBack = { overlay = null }) {
                    if (overlay == "settings") {
                        TextButton(onClick = { overlay = null }) {
                            Text("完成", color = palette.primaryDeep)
                        }
                    } else {
                        BarIcon(
                            Icons.Outlined.Settings,
                            "设置",
                            enabled = true,
                            tint = palette.textSecondary,
                            onClick = { overlay = "settings" }
                        )
                    }
                }
            } else {
                MainBar(
                    repoName = if (state.hasRepo && !listMode) state.repoName else "GitStudio",
                    branch = state.branch,
                    hasRepo = state.hasRepo,
                    onSettings = { overlay = "settings" },
                    onStats = { overlay = "stats" },
                    onAi = { overlay = "ai" },
                    onSearch = { overlay = "search" }
                )
            }
        }

        Scaffold(
            containerColor = palette.background,
            topBar = { if (!wide) topBar() },
            bottomBar = {
                if (overlay == null && !wide) {
                    BottomNav(current = tab, onSelect = { tab = it })
                }
            },
            snackbarHost = {
                SnackbarHost(snackbar) { data ->
                    Box(
                        Modifier
                            .padding(12.dp)
                            .background(palette.surfaceRaised, RoundedCornerShape(12.dp))
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Text(
                            data.visuals.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.text
                        )
                    }
                }
            }
        ) { padding ->
            Row(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                if (wide && overlay == null) {
                    SideRail(current = tab) { tab = it }
                }
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    if (wide) topBar()
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Box(
                            Modifier
                                .widthIn(max = 1120.dp)
                                .fillMaxWidth()
                                .fillMaxHeight()
                        ) {
                            val key = overlay ?: tab
                            AnimatedContent(
                                targetState = key,
                                transitionSpec = {
                                    (fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 40 })
                                        .togetherWith(fadeOut(tween(120)))
                                },
                                label = "screen"
                            ) { target ->
                                when {
                                    target == "settings" -> SettingsScreen(vm, settings) { overlay = "rules" }
                                    target == "stats" -> StatsScreen(state)
                                    target == "rules" -> RulesScreen(vm, state)
                                    target == "branches" -> BranchesScreen(vm, state)
                                    target == "ai" -> AiScreen(
                                        vm = vm,
                                        state = state,
                                        settings = settings,
                                        onOpenSettings = { overlay = "settings" },
                                        onOpenSessions = { overlay = "aiSessions" }
                                    )
                                    target == "aiSessions" -> AiSessionsScreen(
                                        vm = vm,
                                        state = state,
                                        onOpenSession = { overlay = "ai" },
                                        onBack = { overlay = "ai" }
                                    )
                                    target == "search" -> SearchScreen(vm, state) { path ->
                                        vm.openFile(path)
                                        tab = "editor"
                                        overlay = null
                                    }
                                    target == "repo" -> RepoScreen(
                                        vm = vm,
                                        state = state,
                                        listMode = listMode,
                                        onBackToList = { listMode = true },
                                        onEnterRepo = { listMode = false },
                                        onOpenSettings = { overlay = "settings" },
                                        onOpenStats = { overlay = "stats" },
                                        onOpenBranches = { overlay = "branches" },
                                        onOpenSnapshots = { tab = "snapshots" },
                                        onGoChanges = { tab = "changes" },
                                        onOpenAi = { overlay = "ai" },
                                        onSearch = { overlay = "search" }
                                    )
                                    target == "changes" -> ChangesScreen(vm, state, settings.fontSize)
                                    target == "editor" -> EditorScreen(vm, state, settings)
                                    target == "history" -> HistoryScreen(vm, state)
                                    target == "snapshots" -> SnapshotsScreen(vm, state, settings.backupRetention)
                                }
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = state.loading,
                enter = fadeIn(tween(140)),
                exit = fadeOut(tween(140))
            ) {
                BusyOverlay(state.busyLabel ?: "处理中…")
            }
        }
    }
}

@Composable
private fun BottomNav(current: String, onSelect: (String) -> Unit) {
    val palette = GitTheme.palette
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        GlassPanel(corner = 24.dp) {
            NavigationBar(
                containerColor = Color.Transparent,
                tonalElevation = 0.dp,
                modifier = Modifier.height(62.dp)
            ) {
                tabs.forEach { item ->
                    NavigationBarItem(
                        selected = current == item.id,
                        onClick = { onSelect(item.id) },
                        icon = { Icon(item.icon, item.label, modifier = Modifier.size(21.dp)) },
                        label = { Text(item.label, fontSize = 10.5.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = palette.primaryDeep,
                            selectedTextColor = palette.primaryDeep,
                            indicatorColor = palette.primarySoft,
                            unselectedIconColor = palette.textTertiary,
                            unselectedTextColor = palette.textTertiary
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun SideRail(current: String, onSelect: (String) -> Unit) {
    val palette = GitTheme.palette
    Column(
        Modifier
            .fillMaxHeight()
            .padding(start = 12.dp, top = 8.dp, bottom = 12.dp)
    ) {
        GlassPanel(corner = 24.dp) {
            Column(
                Modifier
                    .padding(8.dp)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                tabs.forEach { item ->
                    val active = current == item.id
                    Column(
                        Modifier
                            .width(56.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (active) palette.primarySoft else Color.Transparent)
                            .clickable { onSelect(item.id) }
                            .padding(vertical = 9.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            item.icon,
                            item.label,
                            tint = if (active) palette.primaryDeep else palette.textTertiary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            item.label,
                            fontSize = 10.sp,
                            color = if (active) palette.primaryDeep else palette.textTertiary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MainBar(
    repoName: String,
    branch: String,
    hasRepo: Boolean,
    onSettings: () -> Unit,
    onStats: () -> Unit,
    onAi: () -> Unit,
    onSearch: () -> Unit
) {
    val palette = GitTheme.palette
    Box(
        Modifier
            .fillMaxWidth()
            .background(palette.background),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(26.dp)
                    .background(palette.primary, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "G",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                repoName,
                style = MaterialTheme.typography.titleSmall,
                color = palette.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (hasRepo) {
                Spacer(Modifier.width(8.dp))
                Pill(branch, palette.primaryDeep, palette.primarySoft)
            }
            Spacer(Modifier.weight(1f))
            BarIcon(Icons.Outlined.Search, "搜索", enabled = hasRepo, tint = palette.textSecondary, onClick = onSearch)
            Spacer(Modifier.width(6.dp))
            BarIcon(Icons.Outlined.AutoAwesome, "助手", enabled = true, tint = palette.primaryDeep, onClick = onAi)
            Spacer(Modifier.width(6.dp))
            BarIcon(Icons.Outlined.Insights, "统计", enabled = hasRepo, tint = palette.textSecondary, onClick = onStats)
            Spacer(Modifier.width(6.dp))
            BarIcon(Icons.Outlined.Settings, "设置", enabled = true, tint = palette.textSecondary, onClick = onSettings)
        }
    }
}

@Composable
private fun BarIcon(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    tint: Color,
    onClick: () -> Unit
) {
    val palette = GitTheme.palette
    Box(
        Modifier
            .size(36.dp)
            .background(
                if (enabled) palette.surfaceRaised.copy(alpha = 0.85f) else palette.surfaceSunken.copy(alpha = 0.7f),
                RoundedCornerShape(13.dp)
            )
            .border(
                1.dp,
                if (enabled) Color.White.copy(alpha = 0.7f) else palette.divider.copy(alpha = 0.5f),
                RoundedCornerShape(13.dp)
            )
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            label,
            tint = if (enabled) tint else palette.textTertiary.copy(alpha = 0.6f),
            modifier = Modifier.size(17.dp)
        )
    }
}

@Composable
private fun OverlayBar(
    title: String,
    onBack: () -> Unit,
    trailing: @Composable () -> Unit = {}
) {
    val palette = GitTheme.palette
    Box(
        Modifier
            .fillMaxWidth()
            .background(palette.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Outlined.ArrowBack, "返回", tint = palette.text)
            }
            Text(title, style = MaterialTheme.typography.titleMedium, color = palette.text)
            Spacer(Modifier.weight(1f))
            trailing()
        }
    }
}

@Composable
private fun BusyOverlay(label: String) {
    val palette = GitTheme.palette
    Box(
        Modifier
            .fillMaxSize()
            .background(palette.background.copy(alpha = 0.78f))
            .clickable(enabled = false) {},
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = palette.surfaceRaised,
            shadowElevation = 6.dp
        ) {
            Row(
                Modifier.padding(horizontal = 22.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    color = palette.primary,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(30.dp)
                )
                Spacer(Modifier.width(14.dp))
                Text(label, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
            }
        }
    }
}