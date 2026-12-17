package com.gitstudio.editor.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.window.Dialog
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
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitstudio.editor.MainViewModel
import com.gitstudio.editor.ui.components.GlassPanel
import com.gitstudio.editor.ui.components.Pill
import com.gitstudio.editor.ui.screens.AiScreen
import com.gitstudio.editor.ui.screens.AiSessionsScreen
import com.gitstudio.editor.ui.screens.BranchesScreen
import com.gitstudio.editor.ui.screens.ChangesScreen
import com.gitstudio.editor.ui.screens.CodeCheckScreen
import com.gitstudio.editor.ui.screens.PatchScreen
import com.gitstudio.editor.ui.screens.EditorScreen
import com.gitstudio.editor.ui.screens.HistoryScreen
import com.gitstudio.editor.ui.screens.RepoScreen
import com.gitstudio.editor.ui.screens.RulesScreen
import com.gitstudio.editor.ui.screens.SearchScreen
import com.gitstudio.editor.ui.screens.SettingsScreen
import com.gitstudio.editor.ui.screens.SnapshotsScreen
import com.gitstudio.editor.ui.screens.StatsScreen
import com.gitstudio.editor.ui.screens.TodosScreen
import com.gitstudio.editor.ui.screens.TerminalScreen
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
        UpdateDialog(
            update = upd,
            current = CURRENT_VERSION,
            onDismiss = { vm.dismissAppUpdate() },
            onDownload = {
                val url = upd.apkUrl ?: upd.pageUrl
                runCatching {
                    context.startActivity(
                        android.content.Intent(
                            android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse(url)
                        )
                    )
                }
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
            "todos" -> "待办扫描"
            "check" -> "项目体检"
            "conflicts" -> "冲突处理"
            "terminal" -> "终端"
            "patch" -> "改造"
            else -> ""
        }

        val topBar: @Composable () -> Unit = {
            if (overlay != null && overlay != "terminal") {
                OverlayBar(title = title, onBack = { overlay = null }) {
                    if (overlay == "settings") {
                        TextButton(onClick = { overlay = null }) {
                            Text("完成", color = palette.primaryDeep)
                        }
                    } else {
                        // 齿轮在右上角浮动，这里同样只留出空位
                        Spacer(Modifier.width(44.dp))
                    }
                }
            } else if (overlay == null) {
                MainBar(
                    repoName = if (state.hasRepo && !listMode) state.repoName else "GitStudio",
                    branch = state.branch,
                    hasRepo = state.hasRepo,
                    remoteSlug = state.remoteSlug,
                    onOpenRemote = { slug ->
                        runCatching {
                            context.startActivity(
                                android.content.Intent(
                                    android.content.Intent.ACTION_VIEW,
                                    android.net.Uri.parse("https://github.com/$slug")
                                )
                            )
                        }
                    },
                    onStats = { overlay = "stats" },
                    onAi = { overlay = "ai" },
                    onSearch = { overlay = "search" },
                    onSettings = { overlay = "settings" }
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
                    // 右上角两个按钮：夜间切换 + 设置（内容区右上，手机平板一致）
                    if (overlay != "settings") {
                        Column(
                            Modifier
                                .align(Alignment.TopEnd)
                                .zIndex(20f)
                                .statusBarsPadding()
                                .padding(top = 6.dp, end = 10.dp),
                            horizontalAlignment = Alignment.End
                        ) {
                            // 平板：右侧常驻终端开关
                            if (wide && state.repoPath.isNotBlank()) {
                                Box(
                                    Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (state.dockTerm) palette.primarySoft.copy(alpha = 0.95f)
                                            else palette.surfaceRaised.copy(alpha = 0.86f)
                                        )
                                        .border(1.dp, palette.divider.copy(alpha = 0.6f), CircleShape)
                                        .clickable { vm.setDockTerm(!state.dockTerm) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Outlined.Terminal,
                                        "常驻终端",
                                        tint = palette.primaryDeep.copy(alpha = 0.9f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                            }
                            // 夜间
                            Box(
                                Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(palette.surfaceRaised.copy(alpha = 0.86f))
                                    .border(1.dp, palette.divider.copy(alpha = 0.6f), CircleShape)
                                    .clickable { vm.toggleNightMode() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    if (settings.themeMode == "DARK") Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                                    "夜间模式",
                                    tint = palette.primaryDeep.copy(alpha = 0.9f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Box(
                                Modifier
                                    .size(40.dp)
                                    .shadow(
                                        8.dp,
                                        CircleShape,
                                        ambientColor = palette.primary.copy(alpha = 0.16f),
                                        spotColor = palette.primary.copy(alpha = 0.2f)
                                    )
                                    .clip(CircleShape)
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                Color.White.copy(alpha = 0.82f),
                                                palette.primarySoft.copy(alpha = 0.78f)
                                            )
                                        )
                                    )
                                    .border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                                    .clickable { overlay = "settings" },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Outlined.Settings,
                                    "设置",
                                    tint = palette.primaryDeep.copy(alpha = 0.9f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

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
                                    target == "patch" -> PatchScreen(vm, state) { overlay = null }
                                    target == "conflicts" -> com.gitstudio.editor.ui.screens.ConflictsScreen(
                                        vm = vm,
                                        state = state,
                                        onOpenFile = { path ->
                                            vm.openFile(path)
                                            tab = "editor"
                                            overlay = null
                                        }
                                    )
                                    target == "check" -> CodeCheckScreen(
                                        vm = vm,
                                        state = state,
                                        onOpenFile = { path ->
                                            vm.openFile(path)
                                            tab = "editor"
                                            overlay = null
                                        },
                                        onOpenAi = {
                                            vm.aiQuick(com.gitstudio.editor.data.AiAction.PROJECT)
                                            overlay = "ai"
                                        }
                                    )
                                    target == "todos" -> TodosScreen(vm, state) { path ->
                                        vm.openFile(path)
                                        tab = "editor"
                                        overlay = null
                                    }
                                    target == "branches" -> BranchesScreen(vm, state)
                                    target == "terminal" -> TerminalScreen(vm, state, onBack = { overlay = null }, onAskAi = { overlay = "ai" })
                                    target == "ai" -> AiScreen(
                                        vm = vm,
                                        state = state,
                                        settings = settings,
                                        onOpenSettings = { overlay = "settings" },
                                        onOpenSessions = { overlay = "aiSessions" },
                                        onOpenPatch = { overlay = "patch" },
                                        onOpenFile = { path ->
                                            vm.openFile(path)
                                            tab = "editor"
                                            overlay = null
                                        }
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
                                        onOpenRules = { overlay = "rules" },
                                        onOpenTodos = { overlay = "todos" },
                                        onOpenTerminal = { overlay = "terminal" },
                                        onOpenCheck = { overlay = "check" },
                                        onOpenConflicts = { overlay = "conflicts" },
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
                if (wide && overlay == null && state.dockTerm && state.repoPath.isNotBlank()) {
                    Box(Modifier.width(1.dp).fillMaxHeight().background(palette.divider))
                    Box(
                        Modifier
                            .width(if (wide) 420.dp else 320.dp)
                            .fillMaxHeight()
                    ) {
                        androidx.compose.runtime.key(state.repoPath) {
                            com.gitstudio.editor.ui.screens.TerminalPanel(
                                vm = vm,
                                state = state,
                                embedded = false,
                                onClose = { vm.setDockTerm(false) }
                            )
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


private const val CURRENT_VERSION = "0.54.0"

/** 更新弹窗：不用系统 AlertDialog，改成和主界面同一套玻璃卡片。 */
@Composable
private fun UpdateDialog(
    update: com.gitstudio.editor.core.AppUpdate,
    current: String,
    onDismiss: () -> Unit,
    onDownload: () -> Unit
) {
    val palette = GitTheme.palette
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(palette.surfaceRaised, palette.surface)
                    )
                )
                .border(1.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(26.dp))
                .padding(22.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(42.dp)
                        .background(palette.primary, RoundedCornerShape(13.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.CloudUpload, null, tint = Color.White, modifier = Modifier.size(21.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("发现新版本", style = MaterialTheme.typography.titleMedium, color = palette.text)
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Pill("v${update.version}", palette.primaryDeep, palette.primarySoft)
                        Spacer(Modifier.width(6.dp))
                        Text("当前 v$current", fontSize = 11.sp, color = palette.textTertiary)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Text("更新内容", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .background(palette.surfaceSunken.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                    .padding(12.dp)
            ) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        update.notes.ifBlank { "包含界面优化与稳定性修复。" },
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        lineHeight = 18.sp
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("稍后", color = palette.textSecondary)
                }
                Button(
                    onClick = onDownload,
                    modifier = Modifier.weight(1.4f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary)
                ) {
                    Text("去下载 APK")
                }
            }
        }
    }
}

@Composable
private fun BottomNav(current: String, onSelect: (String) -> Unit) {
    val palette = GitTheme.palette
    val dark = palette.background.luminance() < 0.4f

    // 液态玻璃：底层透明，中间是一块半透明的圆角玻璃胶囊，
    // 靠多层渐变 + 亮边 + 顶部高光做出厚度和折射感。
    Box(
        Modifier
            .fillMaxWidth()
            .background(Color.Transparent)
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 8.dp)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 22.dp,
                    shape = RoundedCornerShape(28.dp),
                    clip = false,
                    ambientColor = palette.primary.copy(alpha = 0.20f),
                    spotColor = palette.primary.copy(alpha = 0.28f)
                )
                .clip(RoundedCornerShape(28.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            (if (dark) palette.surfaceRaised else Color.White).copy(alpha = if (dark) 0.42f else 0.62f),
                            palette.primarySoft.copy(alpha = if (dark) 0.16f else 0.30f),
                            (if (dark) palette.surface else Color.White).copy(alpha = if (dark) 0.55f else 0.50f)
                        )
                    )
                )
                .drawBehind {
                    // 上沿高光
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to Color.White.copy(alpha = if (dark) 0.16f else 0.60f),
                            0.45f to Color.White.copy(alpha = if (dark) 0.03f else 0.10f),
                            1f to Color.Transparent
                        ),
                        size = androidx.compose.ui.geometry.Size(size.width, size.height * 0.6f)
                    )
                    // 下沿反光，模拟厚度
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.82f to Color.Transparent,
                            1f to Color.White.copy(alpha = if (dark) 0.05f else 0.18f)
                        ),
                        size = size
                    )
                    // 斜向反光：光从左上打过来
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (dark) 0.05f else 0.16f),
                                Color.Transparent,
                                Color.Transparent
                            ),
                            start = androidx.compose.ui.geometry.Offset(0f, 0f),
                            end = androidx.compose.ui.geometry.Offset(size.width, size.height)
                        ),
                        size = size
                    )
                    // 磨砂颗粒：固定随机种子，保证每次重绘位置一致
                    val rnd = java.util.Random(
                        (size.width.toLong() * 31 + size.height.toLong() * 17)
                    )
                    val grains = List(140) {
                        androidx.compose.ui.geometry.Offset(
                            rnd.nextFloat() * size.width,
                            rnd.nextFloat() * size.height
                        )
                    }
                    drawPoints(
                        points = grains,
                        pointMode = androidx.compose.ui.graphics.PointMode.Points,
                        color = if (dark) Color.White.copy(alpha = 0.035f) else Color.White.copy(alpha = 0.5f),
                        strokeWidth = 1.4f
                    )
                }
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = if (dark) 0.20f else 0.90f),
                            Color.White.copy(alpha = if (dark) 0.06f else 0.35f),
                            palette.primary.copy(alpha = 0.18f)
                        )
                    ),
                    shape = RoundedCornerShape(28.dp)
                )
                .padding(horizontal = 6.dp, vertical = 5.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEach { item ->
                    NavCell(
                        tab = item,
                        active = current == item.id,
                        modifier = Modifier.weight(1f)
                    ) { onSelect(item.id) }
                }
            }
        }
    }
}

@Composable
private fun NavCell(
    tab: Tab,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = GitTheme.palette
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.92f else 1f, tween(120), label = "navScale")
    val bg by animateColorAsState(
        if (active) palette.surfaceRaised.copy(alpha = 0.92f) else Color.Transparent,
        tween(180),
        label = "navBg"
    )

    Column(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .padding(horizontal = 2.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(bg)
            .border(
                1.dp,
                if (active) Color.White.copy(alpha = 0.75f) else Color.Transparent,
                RoundedCornerShape(20.dp)
            )
            .clickable(interactionSource = interaction, indication = null) { onClick() }
            .padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            tab.icon,
            tab.label,
            tint = if (active) palette.primaryDeep else palette.textTertiary,
            modifier = Modifier.size(if (active) 22.dp else 21.dp)
        )
        Spacer(Modifier.height(3.dp))
        Text(
            tab.label,
            fontSize = 10.5.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            color = if (active) palette.primaryDeep else palette.textTertiary
        )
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
    remoteSlug: String,
    onOpenRemote: (String) -> Unit,
    onStats: () -> Unit,
    onAi: () -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit
) {
    val palette = GitTheme.palette
    Box(
        Modifier
            .fillMaxWidth()
            .background(palette.background)
            .statusBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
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
                if (remoteSlug.isNotBlank()) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        remoteSlug,
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace,
                        color = palette.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clickable { onOpenRemote(remoteSlug) }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            BarIcon(Icons.Outlined.Search, "搜索", enabled = hasRepo, tint = palette.textSecondary, onClick = onSearch)
            Spacer(Modifier.width(5.dp))
            BarIcon(Icons.Outlined.AutoAwesome, "助手", enabled = true, tint = palette.primaryDeep, onClick = onAi)
            Spacer(Modifier.width(5.dp))
            BarIcon(Icons.Outlined.Insights, "统计", enabled = hasRepo, tint = palette.textSecondary, onClick = onStats)
            // 设置由全局浮动按钮统一提供，这里只留出位置，避免两个齿轮打架
            Spacer(Modifier.width(52.dp))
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
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.surfaceRaised)
                    .border(1.dp, palette.divider.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                    .clickable { onBack() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Outlined.ArrowBack,
                    "返回",
                    tint = palette.text,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = palette.text
            )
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
                // 旋转的渐变光环 + 中心脉冲点
                val spin = rememberInfiniteTransition(label = "busySpin")
                val angle by spin.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing)),
                    label = "busyAngle"
                )
                val pulse by spin.animateFloat(
                    initialValue = 0.72f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        tween(720, easing = FastOutSlowInEasing),
                        RepeatMode.Reverse
                    ),
                    label = "busyPulse"
                )
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .size(34.dp)
                            .graphicsLayer { rotationZ = angle }
                            .border(
                                width = 2.5.dp,
                                brush = Brush.sweepGradient(
                                    listOf(
                                        palette.primary.copy(alpha = 0f),
                                        palette.primary.copy(alpha = 0.15f),
                                        palette.primary,
                                        palette.secondary
                                    )
                                ),
                                shape = CircleShape
                            )
                    )
                    Box(
                        Modifier
                            .size(8.dp)
                            .graphicsLayer {
                                scaleX = pulse
                                scaleY = pulse
                            }
                            .background(palette.primary, CircleShape)
                    )
                }
                Spacer(Modifier.width(14.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.4.sp
                )
            }
        }
    }
}