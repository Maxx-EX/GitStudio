package com.gitstudio.editor

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gitstudio.editor.core.AiAssistant
import com.gitstudio.editor.core.GitEngine
import com.gitstudio.editor.core.NativeGit
import com.gitstudio.editor.core.FileOp
import com.gitstudio.editor.core.OpAction
import com.gitstudio.editor.core.PatchParser
import com.gitstudio.editor.core.ProjectContext
import com.gitstudio.editor.data.AiAction
import com.gitstudio.editor.data.AiSession
import com.gitstudio.editor.data.AiSessionStore
import com.gitstudio.editor.data.AiBubble
import com.gitstudio.editor.data.AppSettings
import com.gitstudio.editor.data.BranchInfo
import com.gitstudio.editor.data.CommitInfo
import com.gitstudio.editor.data.EditorTab
import com.gitstudio.editor.data.FileChange
import com.gitstudio.editor.data.FileNode
import com.gitstudio.editor.data.GitException
import com.gitstudio.editor.data.NewRepoRequest
import com.gitstudio.editor.data.ProjectTemplate
import com.gitstudio.editor.data.RemoteConfig
import com.gitstudio.editor.data.DataMigrator
import com.gitstudio.editor.data.IgnorePresets
import com.gitstudio.editor.data.RepoSummary
import com.gitstudio.editor.data.SearchHit
import com.gitstudio.editor.data.SettingsStore
import com.gitstudio.editor.data.SnapshotMeta
import com.gitstudio.editor.data.SnapshotStore
import com.gitstudio.editor.data.WorkspaceStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** 代码里的待办标记，扫描结果按文件聚合成一条条。 */
data class TodoHit(
    val path: String,
    val line: Int,
    val kind: String,
    val text: String
)

/** 全仓库语法检查的一条结果 */
data class CodeIssue(
    val path: String,
    val line: Int,
    val message: String
)

/** 一个待写入文件的预览信息 */
/** 终端里的一行输出：0=普通输出，1=输入的命令，2=错误 */
data class TermLine(val text: String, val kind: Int = 0)

data class OpPreview(
    val path: String,
    val action: com.gitstudio.editor.core.OpAction,
    val added: Int,
    val removed: Int,
    val isNew: Boolean,
    val sample: List<Pair<Char, String>>
)

/** 工作区里的一处冲突：第几个 hunk、当前版本内容、远端版本内容 */
data class ConflictHunk(
    val file: String,
    val index: Int,
    val startLine: Int,
    val ours: List<String>,
    val theirs: List<String>
)

/** 仓库体积构成：.git、工作区、目录占比、最大文件 */
data class RepoSize(
    val gitBytes: Long = 0,
    val workBytes: Long = 0,
    val dirs: List<Pair<String, Long>> = emptyList(),
    val bigFiles: List<Pair<String, Long>> = emptyList()
) {
    val fileCount: Int get() = 0
}

/** 拉取前的安全检查结果：本地改动 / 未推送提交，会让拉取覆盖掉东西 */
data class PullGuard(
    val dirtyFiles: Int,
    val aheadCommits: Int,
    val behindSha: String
)

data class UiState(
    val loading: Boolean = false,
    val busyLabel: String? = null,
    val repoPath: String = "",
    val repoName: String = "",
    val branch: String = "main",
    val commitCount: Int = 0,
    val changes: List<FileChange> = emptyList(),
    val commits: List<CommitInfo> = emptyList(),
    val branches: List<BranchInfo> = emptyList(),
    val files: List<FileNode> = emptyList(),
    val snapshots: List<SnapshotMeta> = emptyList(),
    val recents: List<RepoSummary> = emptyList(),
    val tabs: List<EditorTab> = emptyList(),
    val activePath: String? = null,
    val diffs: Map<String, String> = emptyMap(),
    val fileHistory: List<CommitInfo> = emptyList(),
    val selectedCommit: CommitInfo? = null,
    val message: String? = null,
    val error: String? = null,
    val aiMessages: List<AiBubble> = emptyList(),
    val aiBusy: Boolean = false,
    /** 当前这一步在做什么，展示给用户看过程 */
    val aiStage: String = "",
    /** 完整思考/执行步骤，按顺序累积，界面上做步骤条 */
    val aiStages: List<String> = emptyList(),
    /** 上次被中断的对话现场 */
    val aiPending: com.gitstudio.editor.data.AiPending? = null,
    /** 流式输出中的半成品文本；null 表示没在流 */
    val aiStreaming: String? = null,
    /** 改代码前后的行级差异，写回前先给人看 */
    val aiDiff: String = "",
    val aiLastPrompt: String? = null,
    val aiPatchPath: String = "",
    val aiPatch: String = "",
    val appUpdate: com.gitstudio.editor.core.AppUpdate? = null,
    val aiOps: List<FileOp> = emptyList(),
    /** 写入前的预览：每个文件会新增/删除多少行，以及差异片段 */
    val aiOpPreview: List<OpPreview> = emptyList(),
    val aiOpLog: List<String> = emptyList(),
    val aiOpSummary: String = "",
    val aiOpsBusy: Boolean = false,
    val codeIssues: List<CodeIssue> = emptyList(),
    val codeChecking: Boolean = false,
    val todoHits: List<TodoHit> = emptyList(),
    val todoScanning: Boolean = false,
    val aiSessions: List<AiSession> = emptyList(),
    val aiActiveSession: String = "",
    val updateChecking: Boolean = false,
    val commitDraft: String = "",
    val snapshotBytes: Long = 0,
    val snapshotLatest: Long = 0,
    val headSha: String = "",
    val remoteSha: String = "",
    val remoteCheckedAt: Long = 0,
    val remoteChecking: Boolean = false,
    /** 设置里配的远程仓库 owner/name；空表示还没配 */
    val remoteSlug: String = "",
    val remoteHasToken: Boolean = false,
    /** 推送后向 GitHub 确认过仓库存在：null=没查过 */
    val remoteVerified: Boolean? = null,
    /** 终端：命令历史与输出 */
    val termLines: List<TermLine> = emptyList(),
    val termRunning: Boolean = false,
    /** 仓库页里的终端面板是否展开 */
    val termOpen: Boolean = true,
    /** 切夜间前用的浅色主题，切回来时恢复 */
    val lastLightTheme: String = "LIGHT",
    /** 终端当前目录（shell 的 $PWD） */
    val termCwd: String = "",
    /** 拉取被本地改动挡住时，弹出选择框 */
    val pullGuard: PullGuard? = null,
    /** 平板右侧常驻终端 */
    val dockTerm: Boolean = false,
    val repoSize: RepoSize? = null,
    val conflictHunks: List<ConflictHunk> = emptyList(),
    val conflictsBusy: Boolean = false,
    val repoSizeBusy: Boolean = false,
    /** 命令历史，最新的在最后 */
    val termHistory: List<String> = emptyList(),
    /** 远程构建（GitHub Actions）最近几次运行 */
    val ciRuns: List<com.gitstudio.editor.core.GitHubApi.CiRun> = emptyList(),
    val ciLoading: Boolean = false,
    val ciDispatching: Boolean = false,
    val ciMessage: String? = null,
    /** 某次运行的日志尾部；非空时界面弹日志面板 */
    val ciLog: String = "",
    val ciLogTitle: String = "",
    val ciLogLoading: Boolean = false,
    /** 最近一次下载到本机的产物路径 */
    val ciArtifactPath: String = "",
    /** 当前项目实际使用的远程地址（可能来自本项目，也可能是全局默认） */
    val remoteUrl: String = "",
    /** true = 这个地址是给本项目单独记的 */
    val remoteOwn: Boolean = false,
    /** GitHub 账号诊断：Token 属于谁、有哪些 scope */
    val ghLogin: String = "",
    val ghScopes: String = "",
    val ghCanCreate: Boolean = false,
    val ghBusy: Boolean = false,
    val ghNote: String = "",
    /** 当前项目实际的远程仓库在 GitHub 上是否存在 */
    val ghRepoExists: Boolean? = null
) {
    /** null = 还没检查过；true/false = 远端是否存在更新的提交。 */
    val remoteBehind: Boolean? get() = when {
        remoteSha.isEmpty() -> null
        headSha.isEmpty() -> null
        else -> remoteSha != headSha
    }
    val hasRepo: Boolean get() = repoPath.isNotEmpty()
    val stagedCount: Int get() = changes.count { it.isStaged }
    val changedCount: Int get() = changes.size
}

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val engine = GitEngine(app)
    private val settingsStore = SettingsStore(app)
    private val snapshotStore = SnapshotStore(app)
    private val updateChecker = com.gitstudio.editor.core.UpdateChecker()
    private val workspaceStore = WorkspaceStore(app)
    private val repoRemoteStore = com.gitstudio.editor.data.RepoRemoteStore(app)
    private val aliasStore = com.gitstudio.editor.data.AliasStore(app)
    private val aiSessionStore = AiSessionStore(app)
    private val ai = AiAssistant()
    private var lastAutoBackupAt = 0L
    /** 点了「提交并推送」时为 true，提交成功后接着推 */
    private var pushAfterCommit = false
    private var lastAutoCommitCount = -1
    private var aiJob: Job? = null

    /** 当前项目的有效远程：优先用本项目自己记的地址，没有再退回全局设置 */
    private fun effectiveRemote(): RemoteConfig {
        val global = settingsStore.current.remote
        val own = repoRemoteStore.get(_state.value.repoPath) ?: return global
        return global.copy(
            url = own.first,
            branch = own.second.ifBlank { global.branch }
        )
    }

    /** 把地址记到当前项目名下（同时更新全局那份，方便设置页显示） */
    private fun rememberRemote(url: String, branch: String = "", path: String? = null) {
        val target = path ?: _state.value.repoPath
        if (target.isNotBlank()) repoRemoteStore.put(target, url, branch)
        // 只记在本项目名下：以前这里顺手写全局设置，导致 A 项目建完仓后
        // B 项目推送会跟着推到 A 的仓库，看起来就是「推成功了但我的仓库还是没有」
        _state.update { it.copy(remoteUrl = url, remoteOwn = true) }
    }

    /** 只认本项目绑定的远程；没有绑定就返回空 url（绝不退到别的项目/全局地址去） */
    private fun projectRemote(): RemoteConfig {
        val global = settingsStore.current.remote
        val own = repoRemoteStore.get(_state.value.repoPath)
            ?: return global.copy(url = "", branch = global.branch)
        return global.copy(url = own.first, branch = own.second.ifBlank { global.branch })
    }

    /** 某个项目绑定的仓库 slug（owner/name），没有绑定返回 null */
    fun remoteSlugFor(path: String): String? {
        val url = repoRemoteStore.get(path)?.first ?: return null
        val slug = com.gitstudio.editor.core.parseGitHubSlug(url) ?: return null
        return "${slug.first}/${slug.second}"
    }

    /** 这个项目是否有还没推上去的提交：本地 HEAD 和上次推送成功时的 sha 不一致 */
    fun hasUnpushedFor(path: String): Boolean {
        if (path.isBlank()) return false
        val pushed = repoRemoteStore.getPushedSha(path)
        val head = runCatching { NativeGit.head(path)?.trim().orEmpty() }.getOrDefault("")
        if (head.isBlank()) return false
        return pushed.isBlank() || !pushed.equals(head, ignoreCase = true)
    }

    /** 某个项目实际会推向哪个地址 */
    private fun remoteUrlFor(path: String): String =
        repoRemoteStore.get(path)?.first ?: settingsStore.current.remote.url

    /** 清掉本项目自己的地址，回到全局设置里的那个 */
    /** 右上角一键切夜间：深色 ↔ 上一次的浅色 */
    fun toggleNightMode() {
        val cur = settingsStore.current.themeMode
        if (cur == "DARK") {
            val back = _state.value.lastLightTheme.ifBlank { "LIGHT" }
            settingsStore.update { it.copy(themeMode = back) }
        } else {
            _state.update { it.copy(lastLightTheme = cur.ifBlank { "LIGHT" }) }
            settingsStore.update { it.copy(themeMode = "DARK") }
        }
    }

    /** 新建远程仓库默认可见性 */
    fun setNewRepoPrivate(private: Boolean) {
        settingsStore.update { it.copy(newRepoPrivate = private) }
        showMessage(if (private) "以后新建的仓库默认私有" else "以后新建的仓库默认公开")
    }

    fun clearRepoRemote() {
        val path = _state.value.repoPath
        if (path.isBlank()) return
        repoRemoteStore.clear(path)
        _state.update {
            it.copy(remoteUrl = settingsStore.current.remote.url, remoteOwn = false)
        }
        showMessage("已清掉本项目的远程地址，回到设置里的默认地址")
    }

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    val settings: StateFlow<AppSettings> = settingsStore.settings

    init {
        warmUpWorkspace()
        viewModelScope.launch {
            _state.update {
                val stats = snapshotStore.stats()
                val sessions = aiSessionStore.load()
                it.copy(
                    aiSessions = sessions,
                    aiActiveSession = sessions.firstOrNull()?.id.orEmpty(),
                    aiMessages = sessions.firstOrNull()?.messages ?: emptyList(),
                    aiPending = settingsStore.loadAiPending(),
                    recents = workspaceStore.list(),
                    snapshots = snapshotStore.list(),
                    snapshotBytes = stats.totalBytes,
                    snapshotLatest = stats.latestAt
                )
            }
            if (_state.value.aiSessions.isEmpty()) newAiSession()
            startAutoBackupLoop()
            workspaceStore.list().firstOrNull()?.let { openRepo(it.path, silent = true) }
            checkAppUpdate(silent = true)
            syncRemoteInfo()
        }
    }

    // ------------------------------------------------------------------
    // 仓库
    // ------------------------------------------------------------------

    /** 回到项目列表：只清空当前打开状态，不删任何文件，最近打开仍保留。 */
    fun closeRepo() {
        _state.update {
            it.copy(
                repoPath = "",
                repoName = "",
                branch = "main",
                commitCount = 0,
                changes = emptyList(),
                commits = emptyList(),
                branches = emptyList(),
                files = emptyList(),
                tabs = emptyList(),
                activePath = null,
                diffs = emptyMap(),
                fileHistory = emptyList(),
                selectedCommit = null,
                headSha = "",
                remoteSha = "",
                remoteCheckedAt = 0
            )
        }
        showMessage("已回到项目列表")
    }

    fun openRepo(path: String, silent: Boolean = false) {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, busyLabel = "读取仓库…", error = null) }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                  coroutineScope {
                    val dir = File(path)
                    if (!dir.exists()) dir.mkdirs()
                    if (!engine.isRepository(path)) {
                        if (!engine.init(path)) throw GitException("初始化仓库失败：${engine.lastError()}")
                    }
                    // 并行读取，平板 / 大仓库打开速度不受串行拖累
                    val changesJob = async { engine.status(path) }
                    val commitsJob = async { engine.log(path, "HEAD", 80) }
                    val branchesJob = async { engine.branches(path) }
                    val filesJob = async { engine.files(path) }
                    val countJob = async { engine.commitCount(path) }
                    val headJob = async { engine.headSha(path) }
                    val branches = branchesJob.await()
                    val branch = branches.firstOrNull { it.isHead }?.name ?: "main"
                    Loaded(
                        path, changesJob.await(), commitsJob.await(), branches, branch,
                        filesJob.await(), countJob.await(), headJob.await()
                    )
                  }
                }
            }

            result.onSuccess { loaded ->
                workspaceStore.touch(loaded.path, loaded.branch, loaded.count)
                val recentList = workspaceStore.list()
                _state.update {
                    it.copy(
                        loading = false,
                        busyLabel = null,
                        repoPath = loaded.path,
                        repoName = File(loaded.path).name,
                        branch = loaded.branch,
                        changes = loaded.changes,
                        commits = loaded.commits,
                        branches = loaded.branches,
                        files = loaded.files,
                        commitCount = loaded.count,
                        recents = recentList,
                        tabs = emptyList(),
                        activePath = null,
                        diffs = emptyMap()
                    )
                }
                _state.update {
                    it.copy(
                        remoteUrl = remoteUrlFor(loaded.path),
                        remoteOwn = repoRemoteStore.get(loaded.path) != null
                    )
                }
                syncRemoteInfo()
                maybeAutoSnapshot(loaded.path, loaded.branch, loaded.count)
                if (!silent) showMessage("已打开 ${File(loaded.path).name}")
                // 打开仓库时静默对一次远端，状态条直接显示「有更新」而不是等用户去点
                if (settingsStore.current.remote.url.isNotBlank()) checkRemoteUpdate(silent = true)
                if (ciTarget() != null) ciRefresh(silent = true)
            }.onFailure { e ->
                _state.update {
                    it.copy(loading = false, busyLabel = null, error = e.message ?: "打开失败")
                }
                if (silent) {
                    // 静默失败（上次的仓库已被删除）时清空，不打扰用户
                    _state.update { it.copy(error = null) }
                }
            }
        }
    }

    fun createRepo(name: String, template: ProjectTemplate = ProjectTemplate.EMPTY) {
        createRepo(NewRepoRequest(name = name, template = template))
    }

    /**
     * 新建仓库。createRemote 时会先在 GitHub 建同名仓库，再把本地首个提交推上去，
     * 同时把远端地址和 Token 写进设置，后面推送/拉取不用再配一遍。
     */
    fun createRepo(request: NewRepoRequest) {
        val safe = request.name.trim().ifBlank { "my-project" }
        var dir = File(engine.defaultWorkspace(), safe)
        viewModelScope.launch {
            _state.update {
                it.copy(
                    loading = true,
                    busyLabel = if (request.createRemote) "正在创建本地仓库…" else "正在创建项目…",
                    error = null
                )
            }
            // 第一步只做本地：这一步失败才算真失败
            val local = withContext(Dispatchers.IO) {
                runCatching {
                    if (dir.exists() && dir.listFiles()?.isNotEmpty() == true && !engine.isRepository(dir.absolutePath)) {
                        throw GitException("目录「$safe」已存在且不为空，换个名字或先清空")
                    }
                    dir.mkdirs()
                    if (!engine.isRepository(dir.absolutePath) && !engine.init(dir.absolutePath)) {
                        // 外部存储建不了 .git（没给所有文件权限）：退到应用私有目录，先能用
                        val alt = File(engine.fallbackWorkspace(), safe)
                        alt.mkdirs()
                        if (!engine.isRepository(alt.absolutePath) && !engine.init(alt.absolutePath)) {
                            throw GitException("初始化仓库失败：${engine.lastError()}")
                        }
                        dir = alt
                    }
                    request.template.files(safe).forEach { (path, content) ->
                        engine.writeFile(dir.absolutePath, path, content)
                    }
                    // 模板文件没落盘（极端情况下存储不可写）时补一个 README，
                    // 否则后面 commit 会因为空仓库直接失败，整次创建看起来就像「建不了」
                    if (engine.status(dir.absolutePath).isEmpty()) {
                        engine.writeFile(dir.absolutePath, "README.md", "# $safe\n\n新建于 GitStudio。\n")
                    }
                    val pending = engine.status(dir.absolutePath)
                    if (pending.isEmpty()) {
                        throw GitException("目录写不进去：${dir.absolutePath}。去系统设置里给 GitStudio「所有文件访问权限」后重试")
                    }
                    pending.forEach { engine.stage(dir.absolutePath, it.path) }
                    val (author, email) = settingsStore.identity(engine)
                    // 初始提交失败不该毁掉整个仓库：本地已经 init 好了，照常打开
                    runCatching {
                        engine.commit(
                            dir.absolutePath,
                            "chore: 初始化 ${request.template.title} 项目骨架",
                            author,
                            email,
                            false
                        )
                    }
                    dir.absolutePath
                }
            }

            local.onFailure { e ->
                _state.update { it.copy(loading = false, busyLabel = null, error = e.message ?: "创建失败") }
                return@launch
            }

            // 本地已经好了，先把仓库打开；远程即使失败也不影响本地可用
            val path = local.getOrThrow()
            _state.update { it.copy(loading = false, busyLabel = null) }
            openRepo(path)

            if (!request.createRemote) {
                showMessage("已创建 ${File(path).name}（${request.template.title}）")
                return@launch
            }

            val token = request.token.ifBlank { settingsStore.current.remote.token }
            if (token.isBlank()) {
                _state.update { it.copy(error = "本地仓库已建好，但远程需要 GitHub Token：设置里填一个，然后点推送就能建") }
                return@launch
            }
            _state.update { it.copy(loading = true, busyLabel = "正在创建 GitHub 仓库…") }
            val remoteName = request.remoteName.trim().ifBlank { safe }
            val remote = withContext(Dispatchers.IO) {
                runCatching {
                    val branch = engine.currentBranch(path)
                    val url = runCatching {
                        githubApi.createRepo(token, remoteName, request.private)
                    }.getOrElse { e ->
                        // 同名仓库已经存在：直接按 owner/name 用起来，别让整次创建白费
                        val msg = e.message ?: ""
                        if (!msg.contains("已存在")) throw e
                        val user = githubApi.currentLogin(token)
                        if (user.isBlank()) throw e
                        "https://github.com/$user/${githubApi.sanitizeRepoName(remoteName)}.git"
                    }
                    settingsStore.update { it.copy(remote = it.remote.copy(token = token)) }
                    rememberRemote(url, branch, path)
                    _state.update { it.copy(busyLabel = "正在推送首个提交…") }
                    engine.push(path, RemoteConfig(url = url, token = token, branch = branch), branch)
                    url
                }
            }
            remote.onSuccess { url ->
                _state.update { it.copy(loading = false, busyLabel = null) }
                showMessage("本地与远程仓库都好了：${url.removePrefix("https://github.com/").removeSuffix(".git")}")
                refresh()
                ciRefresh(silent = true)
            }.onFailure { e ->
                _state.update {
                    it.copy(
                        loading = false,
                        busyLabel = null,
                        error = "本地仓库已建好；远程失败：${e.message ?: "未知错误"}（配好地址后点推送可重试）"
                    )
                }
            }
        }
    }

    fun cloneRepo(url: String, token: String, branch: String, name: String) {
        if (url.isBlank()) {
            _state.update { it.copy(error = "请先填写仓库地址") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(loading = true, busyLabel = "正在克隆…", error = null) }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val safeName = name.ifBlank {
                        url.trimEnd('/').substringAfterLast('/').removeSuffix(".git").ifBlank { "repo" }
                    }
                    val dir = File(engine.defaultWorkspace(), safeName)
                    val savedToken = settingsStore.current.remote.token
                    val effectiveToken = token.ifBlank { savedToken }
                    val remote = settingsStore.current.remote.copy(
                        url = url,
                        token = effectiveToken,
                        branch = branch
                    )
                    val fetched = engine.clone(dir.absolutePath, remote, branch)
                    dir.absolutePath to fetched
                }
            }
            result.onSuccess { (path, fetched) ->
                settingsStore.update {
                    it.copy(remote = it.remote.copy(token = if (token.isNotBlank()) token else it.remote.token))
                }
                repoRemoteStore.put(path, url, branch)
                _state.update { it.copy(loading = false, busyLabel = null) }
                openRepo(path)
                showMessage(
                    if (fetched.upToDate) "仓库已就绪"
                    else "克隆完成，收到 ${fetched.objectCount} 个对象"
                )
            }.onFailure { e ->
                _state.update {
                    it.copy(loading = false, busyLabel = null, error = e.message ?: "克隆失败")
                }
            }
        }
    }

    /** 扫一遍仓库里的 TODO / FIXME / HACK / XXX，最多 300 条，跳过 .git 与二进制大文件 */
    fun scanTodos() {
        val root = _state.value.repoPath
        if (root.isBlank()) return
        if (_state.value.todoScanning) return
        viewModelScope.launch {
            _state.update { it.copy(todoScanning = true) }
            val hits = withContext(Dispatchers.IO) {
                val out = mutableListOf<TodoHit>()
                runCatching {
                    val pattern = Regex("""\b(TODO|FIXME|HACK|XXX)\b[:\s]*(.*)""")
                    File(root).walkTopDown()
                        .onEnter { it.name != ".git" && it.name != "build" && it.name != "node_modules" }
                        .filter { it.isFile && it.length() in 1..300_000 }
                        .take(900)
                        .forEach { file ->
                            runCatching {
                                val rel = file.relativeTo(File(root)).path
                                file.useLines { lines ->
                                    lines.forEachIndexed { index, line ->
                                        if (out.size >= 300) return@forEachIndexed
                                        val m = pattern.find(line) ?: return@forEachIndexed
                                        out += TodoHit(
                                            path = rel,
                                            line = index + 1,
                                            kind = m.groupValues[1],
                                            text = m.groupValues[2].trim().take(120)
                                        )
                                    }
                                }
                            }
                        }
                }
                out
            }
            _state.update { it.copy(todoScanning = false, todoHits = hits) }
            showMessage(if (hits.isEmpty()) "没有找到待办标记" else "找到 ${hits.size} 处待办")
        }
    }

    /** 全仓库语法体检：逐文件跑轻量检查，只收前 200 条 */
    fun scanCode() {
        val root = _state.value.repoPath
        if (root.isBlank()) return
        if (_state.value.codeChecking) return
        viewModelScope.launch {
            _state.update { it.copy(codeChecking = true) }
            val found = withContext(Dispatchers.IO) {
                val out = mutableListOf<CodeIssue>()
                runCatching {
                    File(root).walkTopDown()
                        .onEnter { it.name != ".git" && it.name != "build" && it.name != "node_modules" }
                        .filter { it.isFile && it.length() in 1..200_000 }
                        .take(400)
                        .forEach { file ->
                            if (out.size >= 200) return@forEach
                            val rel = file.relativeTo(File(root)).path
                            val text = runCatching { file.readText() }.getOrNull() ?: return@forEach
                            com.gitstudio.editor.editor.SyntaxChecker.check(text, rel).forEach { issue ->
                                if (out.size < 200) out += CodeIssue(rel, issue.line, issue.message)
                            }
                        }
                }
                out
            }
            _state.update { it.copy(codeChecking = false, codeIssues = found) }
            showMessage(if (found.isEmpty()) "没发现明显语法问题" else "发现 ${found.size} 处问题")
        }
    }

    /** 把设置里的远程信息同步进界面状态，避免界面显示「还没检查」却其实没配 */
    private fun syncRemoteInfo() {
        val remote = effectiveRemote()
        val slug = com.gitstudio.editor.core.parseGitHubSlug(remote.url)
        _state.update {
            it.copy(
                remoteSlug = slug?.let { (o, r) -> "$o/$r" }.orEmpty(),
                remoteHasToken = remote.token.isNotBlank()
            )
        }
    }


    // ------------------------------------------------------------------
    // GitHub 账号 / 建仓（全部走 API，不依赖网页）
    // ------------------------------------------------------------------

    /** 诊断：Token 属于谁、能不能建仓、目标仓库在不在 */
    fun ghProbe(silent: Boolean = false) {
        val token = effectiveRemote().token.ifBlank { settingsStore.current.remote.token }
        if (token.isBlank()) {
            if (!silent) _state.update { it.copy(ghNote = "设置里还没填 GitHub Token") }
            return
        }
        if (_state.value.ghBusy) return
        viewModelScope.launch {
            _state.update { it.copy(ghBusy = true, ghNote = "正在问 GitHub…") }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val acc = githubApi.account(token)
                    val url = effectiveRemote().url
                    val slug = com.gitstudio.editor.core.parseGitHubSlug(url)
                    val exists = slug?.let {
                        githubApi.repoExists(token, it.first, it.second)
                    }
                    Triple(acc, slug?.let { "${it.first}/${it.second}" }, exists)
                }
            }
            result.onSuccess { (acc, slug, exists) ->
                _state.update {
                    it.copy(
                        ghBusy = false,
                        ghLogin = acc.login,
                        ghScopes = acc.scopes,
                        ghCanCreate = acc.canCreateRepo,
                        ghRepoExists = exists,
                        ghNote = when {
                            slug == null -> "还没配远程仓库：点「建仓并推送」会在 ${acc.login} 下建一个"
                            exists == true -> "$slug 已存在"
                            exists == false -> "$slug 在 GitHub 上不存在（可能是别人的地址，或没权限）"
                            else -> "读不到仓库状态"
                        }
                    )
                }
            }.onFailure { e ->
                _state.update {
                    it.copy(ghBusy = false, ghNote = if (silent) "" else (e.message ?: "读取失败"))
                }
            }
        }
    }

    /** 纯 API 建仓 + 推送：名字取本地目录名，建在你自己的账号下 */
    fun ghCreateAndPush() {
        val token = effectiveRemote().token.ifBlank { settingsStore.current.remote.token }
        if (token.isBlank()) {
            _state.update { it.copy(ghNote = "先填 GitHub Token（Settings → 远程）") }
            return
        }
        val path = repo()
        if (path.isBlank()) {
            _state.update { it.copy(ghNote = "先打开一个仓库") }
            return
        }
        if (_state.value.ghBusy) return
        val name = githubApi.sanitizeRepoName(File(path).name)
        viewModelScope.launch {
            _state.update { it.copy(ghBusy = true, ghNote = "正在创建 $name…") }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val url = runCatching { githubApi.createRepo(token, name, true) }
                        .getOrElse { e ->
                            // 已经有了就直接用，不再重复建
                            if ((e.message ?: "").contains("已存在")) {
                                val login = githubApi.currentLogin(token)
                                if (login.isBlank()) throw e
                                "https://github.com/$login/$name.git"
                            } else throw e
                        }
                    rememberRemote(url, _state.value.branch.ifBlank { "main" }, path)
                    url
                }
            }
            result.onSuccess { url ->
                _state.update { it.copy(ghBusy = false, ghNote = "仓库就绪：${url.removePrefix("https://github.com/").removeSuffix(".git")}") }
                refresh()
                ghProbe(silent = true)
                push()
            }.onFailure { e ->
                _state.update { it.copy(ghBusy = false, ghNote = e.message ?: "建仓失败") }
            }
        }
    }

    /**
     * 把仓库从应用私有目录搬到 /storage/emulated/0/GitStudio 下。
     * 早期外部存储不可写时会退到私有目录，后来权限给了，文件还留在旧位置。
     */
    fun moveRepoToPublic() {
        val from = File(repo())
        if (!from.isDirectory) {
            _state.update { it.copy(error = "当前仓库目录不存在") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(loading = true, busyLabel = "正在迁移到公共目录…") }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val root = File(android.os.Environment.getExternalStorageDirectory(), "GitStudio")
                    root.mkdirs()
                    val probe = File(root, ".probe")
                    probe.writeText("ok")
                    probe.delete()
                    val target = File(root, from.name)
                    if (target.absolutePath == from.absolutePath) throw GitException("已经在公共目录了")
                    target.mkdirs()
                    from.copyRecursively(target, overwrite = true)
                    target.absolutePath
                }
            }
            result.onSuccess { newPath ->
                val oldPath = repo()
                val url = repoRemoteStore.get(oldPath)?.first
                val branch = repoRemoteStore.get(oldPath)?.second.orEmpty()
                repoRemoteStore.clear(oldPath)
                if (!url.isNullOrBlank()) repoRemoteStore.put(newPath, url, branch)
                workspaceStore.remove(oldPath)
                workspaceStore.touch(newPath, _state.value.branch, _state.value.commitCount)
                _state.update { it.copy(loading = false, busyLabel = null) }
                openRepo(newPath)
                showMessage("已迁到 $newPath（旧目录保留，确认无误后可手动删）")
            }.onFailure { e ->
                _state.update {
                    it.copy(
                        loading = false,
                        busyLabel = null,
                        error = "迁移失败：${e.message ?: "外部存储不可写"}（先在系统设置里给「所有文件访问权限」）"
                    )
                }
            }
        }
    }

    fun refresh() {
        syncRemoteInfo()
        val path = _state.value.repoPath
        if (path.isEmpty()) return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val changes = engine.status(path)
                    // 直接用磁盘文件树：空文件、未跟踪文件、AI 刚建的文件都能看到
                    val diskFiles = engine.treeFiles(path).ifEmpty { engine.files(path) }
                    Loaded(
                        path,
                        changes,
                        engine.log(path, "HEAD", 200),
                        engine.branches(path),
                        engine.currentBranch(path),
                        diskFiles,
                        engine.commitCount(path),
                        engine.headSha(path)
                    )
                }
            }
            result.onSuccess { loaded ->
                // 先落盘工作区记录，再回填 state，避免「刚克隆回来的仓库不在最近列表」
                workspaceStore.touch(loaded.path, loaded.branch, loaded.count)
                _state.update {
                    it.copy(
                        changes = loaded.changes,
                        commits = loaded.commits,
                        branches = loaded.branches,
                        branch = loaded.branch,
                        files = loaded.files,
                        commitCount = loaded.count,
                        headSha = loaded.head,
                        loading = false
                    )
                }
                workspaceStore.touch(path, loaded.branch, loaded.count)
            }.onFailure { e ->
                _state.update { it.copy(error = e.message ?: "刷新失败", loading = false) }
            }
        }
    }

    // ------------------------------------------------------------------
    // 变更
    // ------------------------------------------------------------------

    fun stage(path: String) = simpleAction("已暂存") { engine.stage(repo(), path) }
    fun unstage(path: String) = simpleAction("已取消暂存") { engine.unstage(repo(), path) }
    fun discard(path: String) = simpleAction("已还原文件") { engine.discard(repo(), path) }

    fun stageAll() = simpleAction("已全部暂存") {
        engine.status(repo()).forEach { engine.stage(repo(), it.path) }
    }

    fun loadDiff(path: String, staged: Boolean) {
        val key = diffKey(path, staged)
        if (_state.value.diffs.containsKey(key)) return
        viewModelScope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching { engine.diff(repo(), path, staged) }.getOrDefault("")
            }
            _state.update { it.copy(diffs = it.diffs + (key to text)) }
        }
    }

    /** 一次点完：先提交，成功后立刻推送（远程没有就顺手建） */
    fun commitAndPush(message: String, amend: Boolean) {
        pushAfterCommit = true
        commit(message, amend)
    }

    fun commit(message: String, amend: Boolean) {
        val current = _state.value
        if (current.loading) return
        val text = message.trim()
        if (text.isBlank()) {
            _state.update { it.copy(error = "写一句提交信息再提交") }
            return
        }
        // 没暂存但有改动：直接全暂存再提交，省掉「先一个个点 + 号」这一步
        val autoStage = current.stagedCount == 0 && current.changes.isNotEmpty()
        if (current.stagedCount == 0 && current.changes.isEmpty()) {
            _state.update { it.copy(error = "工作区没有改动，不用提交") }
            return
        }
        val (author, email) = settingsStore.identity(engine)
        viewModelScope.launch {
            _state.update { it.copy(loading = true, busyLabel = if (autoStage) "正在暂存并提交…" else "正在提交…") }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    if (autoStage) {
                        engine.status(repo()).forEach { engine.stage(repo(), it.path) }
                    }
                    val sha = engine.commit(repo(), text, author, email, amend)
                    sha to engine.commitCount(repo())
                }
            }
            result.onSuccess { (sha, count) ->
                _state.update {
                    it.copy(
                        loading = false,
                        busyLabel = null,
                        commitDraft = "",
                        commitCount = count,
                        error = null
                    )
                }
                refresh()
                val prefix = if (autoStage) "已暂存全部改动并提交 " else "已提交 "
                showMessage(prefix + sha.take(7))
                if (settingsStore.current.autoSave) autoSnapshot("提交后自动备份")
                val rm = settingsStore.current.remote
                if (pushAfterCommit) {
                    pushAfterCommit = false
                    showMessage(prefix + sha.take(7) + "，正在推送…")
                    push()
                } else if (rm.url.isBlank() && rm.token.isNotBlank()) {
                    // 还没有远程仓库但配了 Token：这次提交顺手把仓库建到 GitHub 上
                    showMessage(prefix + sha.take(7) + "，正在创建远程仓库…")
                    push()
                }
            }.onFailure { e ->
                pushAfterCommit = false
                // 提交失败时草稿原样留着，别让人重写一遍
                _state.update {
                    it.copy(
                        loading = false,
                        busyLabel = null,
                        error = friendlyCommitError(e.message ?: "提交失败")
                    )
                }
            }
        }
    }

    /** 把 git 的英文报错翻成能照着改的一句话 */
    private fun friendlyCommitError(raw: String): String = when {
        raw.contains("empty ident", true) || raw.contains("unable to auto-detect", true) ->
            "提交失败：作者身份没填。去设置里写上名字和邮箱再提交"
        raw.contains("nothing to commit", true) ->
            "没有可提交的改动：这些文件可能已经被提交过了"
        raw.contains("Author identity unknown", true) ->
            "提交失败：缺少作者信息。去设置里填名字和邮箱"
        raw.contains("index.lock", true) ->
            "上一次 git 操作没结束（index.lock 残留），稍等一下再试"
        raw.contains("not a git repository", true) ->
            "当前目录不是 git 仓库，回「仓库」页重新打开"
        else -> raw
    }

    fun createTag(name: String, message: String) = simpleAction("已创建标签 $name") {
        engine.createTag(repo(), name, message.ifBlank { null })
    }

    fun stash() = simpleAction("已收起当前修改") {
        engine.stash(repo(), "自动 stash")
    }

    fun stashPop() = simpleAction("已恢复 stash") {
        engine.stashPop(repo())
    }

    // ------------------------------------------------------------------
    // 分支
    // ------------------------------------------------------------------

    fun createBranch(name: String) = simpleAction("已创建分支 $name") {
        engine.createBranch(repo(), name)
    }

    fun switchBranch(name: String) = simpleAction("已切换到 $name") {
        // 切分支会改写工作区，先留一份快照再动
        runCatching {
            snapshotStore.create(
                File(repo()), "切换分支前自动备份", commitCount = engine.commitCount(repo()),
                branch = _state.value.branch
            )
            snapshotStore.prune(settingsStore.current.backupRetention)
        }
        engine.checkout(repo(), name)
    }

    fun deleteBranch(name: String) = simpleAction("已删除分支 $name") {
        engine.deleteBranch(repo(), name)
    }

    // ------------------------------------------------------------------
    // 远端
    // ------------------------------------------------------------------

    /**
     * 一键推送：初始化 → 补齐提交 → 本项目没绑远程就建一个并绑定 → 推 → REST 复核。
     * 每个项目各自绑定，不会串到别人或别的项目上去。
     */
    fun push() {
        if (_state.value.loading) return
        val path = repo()
        if (path.isBlank()) {
            _state.update { it.copy(error = "还没有打开仓库") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(loading = true, busyLabel = "正在准备推送…", error = null) }
            termLog("$ git push  (一键：初始化 → 提交 → 建仓/绑定 → 推送 → 复核)", 1)
            val result = withContext(Dispatchers.IO) {
                runCatching { oneClickPush(path) }
            }
            result.onSuccess { msg ->
                termLog("✓ $msg")
                finishPush(msg)
                refresh()
            }.onFailure { e ->
                val text = e.message ?: "推送失败"
                termLog("✗ $text", 2)
                _state.update {
                    it.copy(
                        loading = false,
                        busyLabel = null,
                        error = when {
                            text.contains("401") -> "Token 无效（401），去设置里重新填一次"
                            text.contains("403") -> "Token 没有写权限（403）：classic token 勾 repo；fine-grained 给 Contents 的 Read and write"
                            text.contains("Token") -> text
                            else -> text
                        }
                    )
                }
                refresh()
            }
        }
    }

    /** 真正干活的部分，跑在 IO 线程 */
    private suspend fun oneClickPush(path: String, branchOverride: String? = null): String {
        val branch = branchOverride?.takeIf { it.isNotBlank() }
            ?: (repoRemoteStore.get(path)?.second ?: "").takeIf { it.isNotBlank() && path != _state.value.repoPath }
            ?: _state.value.branch.ifBlank { "main" }
        val (author, email) = settingsStore.identity(engine)

        // ① 仓库没初始化就先 init（这就是「点了推送没反应」的常见原因）
        if (!File(path, ".git/HEAD").exists()) {
            termLog("  · 还没初始化，先 git init")
            if (!engine.init(path)) throw GitException("git init 失败：${engine.lastError()}")
            termLog("  · Initialized empty Git repository in $path/.git/")
        }

        // ② 把改动都提交掉：没提交就没有东西可推
        val changes = runCatching { engine.status(path) }.getOrDefault(emptyList())
        val commits = runCatching { engine.commitCount(path) }.getOrDefault(0)
        if (commits == 0 || changes.isNotEmpty()) {
            changes.forEach { engine.stage(path, it.path) }
            if (changes.isNotEmpty() || commits == 0) {
                val msg = if (commits == 0) "初始化提交" else
                    "自动提交 " + java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault())
                        .format(java.util.Date())
                val sha = runCatching { engine.commit(path, msg, author, email, false) }.getOrElse {
                    throw GitException("提交失败：${it.message}")
                }
                termLog("  · [$branch ${sha.take(7)}] $msg（${changes.size} 个文件）")
            }
        }

        // ③ 本项目自己的远程：没绑定就在这个账号下建一个同名仓库（默认 public，任何人可见）
        val global = settingsStore.current.remote
        val token = global.token
        val own = repoRemoteStore.get(path)?.first.orEmpty()
        var url = own

        if (url.isBlank()) {
            if (token.isBlank()) throw GitException("还没有 GitHub Token：设置 → 远程 里填一个，之后会自动建仓")
            val rawName = File(path).name.ifBlank { "gitstudio-project" }
            val name = githubApi.sanitizeRepoName(rawName)
            val makePrivate = settingsStore.current.newRepoPrivate
            termLog("  · 本项目还没有绑定远程，正在 GitHub 建 $name（${if (makePrivate) "private" else "public"}）")
            _state.update { it.copy(busyLabel = "正在创建 $name …") }
            val created = runCatching { githubApi.createRepo(token, name, makePrivate) }
            url = created.getOrElse { e ->
                // 422：已经有同名仓库，直接复用（不覆盖内容）
                val login = runCatching { githubApi.currentLogin(token) }.getOrNull()
                if (login.isNullOrBlank()) throw GitException("建仓失败：${e.message}")
                val guess = "https://github.com/$login/$name.git"
                val probe = runCatching { githubApi.repoProbe(token, login, name) }.getOrNull()
                if (probe?.code == 200) {
                    termLog("  · 已有同名仓库，复用 $guess")
                    guess
                } else {
                    throw GitException("建仓失败：${e.message}")
                }
            }
            rememberRemote(url, branch, path)
            termLog("  · 已绑定 remote origin -> $url")
        } else {
            termLog("  · 本项目绑定：$url")
        }

        // ④ 推
        _state.update { it.copy(busyLabel = "正在推送…") }
        val cfg = RemoteConfig(url = url, token = token, branch = branch)
        val msg = pushWithRetry(path, cfg, branch) { step -> termLog("  · $step") }

        // ⑤ REST 复核：仓库到底存不存在、是不是私库
        termLog("  · " + restVerifyRemote(token))
        runCatching {
            val head = NativeGit.head(path)?.trim().orEmpty()
            if (head.isNotBlank()) repoRemoteStore.setPushedSha(path, head)
        }
        return msg
    }

    /**
     * 推送完成后回读远端头：接口说成功、远端却还是别的提交，说明地址指到了另一个仓库。
     * 这类「说推成功了但账号里没有」只能靠回读发现。
     */
    private fun verifyPushed(localSha: String, branch: String) {
        if (localSha.isBlank()) return
        val remote = effectiveRemote()
        viewModelScope.launch {
            val head = withContext(Dispatchers.IO) {
                runCatching { engine.remoteHead(remote, branch) }.getOrNull()
            }
            if (!head.isNullOrBlank() && head != localSha) {
                _state.update {
                    it.copy(
                        error = "推送报告成功，但远端 $branch 仍然是 ${head.take(7)}，不是本地的 ${localSha.take(7)}。" +
                            "说明这个地址指向的是另一个仓库：${remote.url}，去「远程地址」里改成你自己的仓库"
                    )
                }
            }
        }
    }

    /**
     * 多项目批量推送：只用每个项目自己绑定的远程，互不串。
     * 没绑定的直接跳过（不自动建仓，避免一次点错建出一堆空仓库）。
     */
    fun pushAllProjects() {
        if (_state.value.loading) return
        val targets = _state.value.recents
        if (targets.isEmpty()) {
            showMessage("还没有打开过的项目")
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(loading = true, busyLabel = "批量推送中…", error = null) }
            termLog("")
            termLog("$ push --all  共 ${targets.size} 个项目", 1)
            var ok = 0
            var skipped = 0
            val failed = mutableListOf<String>()
            for (r in targets) {
                val binding = runCatching { repoRemoteStore.get(r.path) }.getOrNull()
                val url = binding?.first.orEmpty()
                if (url.isBlank()) {
                    skipped++
                    termLog("· ${r.name}  跳过：未绑定远程", 0)
                    continue
                }
                termLog("· ${r.name}  →  $url")
                _state.update { it.copy(busyLabel = "推送 ${r.name} …") }
                runCatching { oneClickPush(r.path, binding?.second.orEmpty()) }
                    .onSuccess { msg ->
                        ok++
                        termLog("  ✓ $msg", 1)
                    }
                    .onFailure { e ->
                        failed.add(r.name)
                        termLog("  ✗ ${e.message ?: "推送失败"}", 2)
                    }
            }
            termLog("")
            termLog("结果：成功 $ok · 跳过未绑定 $skipped · 失败 ${failed.size}", if (failed.isEmpty()) 1 else 2)
            if (failed.isNotEmpty()) termLog("失败项目：${failed.joinToString("、")}", 2)
            _state.update { it.copy(loading = false, busyLabel = null) }
            showMessage(
                if (failed.isEmpty()) "批量推送完成：$ok 个项目已推送"
                else "批量推送：成功 $ok，失败 ${failed.size}"
            )
            refresh()
        }
    }

    private fun finishPush(msg: String) {
        _state.update {
            it.copy(
                loading = false,
                busyLabel = null,
                remoteSha = it.headSha,
                remoteCheckedAt = System.currentTimeMillis()
            )
        }
        showMessage(msg)
        // 推完去 GitHub 看一眼仓库到底在不在：接口说成功但仓库不存在的情况要能立刻暴露
        val remote = effectiveRemote()
        val slug = com.gitstudio.editor.core.parseGitHubSlug(remote.url)
        val token = remote.token
        if (slug != null && token.isNotBlank()) {
            viewModelScope.launch {
                val exists = withContext(Dispatchers.IO) {
                    runCatching { githubApi.repoExists(token, slug.first, slug.second) }.getOrDefault(false)
                }
                _state.update { it.copy(remoteVerified = exists, remoteSlug = "${slug.first}/${slug.second}") }
                if (!exists) {
                    _state.update {
                        it.copy(
                            error = "推送报告成功，但 GitHub API 读不到 ${slug.first}/${slug.second}。" +
                                "这个地址不是你账号下的仓库（或 Token 没权限），去「远程地址」换成自己的仓库再推一次"
                        )
                    }
                }
            }
        }
    }

    /** 从 https://github.com/owner/repo.git 里取出 owner 和 repo */
    private fun parseRepoSlug(url: String): Pair<String, String>? {
        val clean = url.trim().removeSuffix("/")
        val tail = if (clean.contains("github.com")) {
            clean.substringAfter("github.com").trimStart('/')
        } else {
            clean.substringAfter("://").substringAfter('/', "").ifBlank { clean }
        }
        val parts = tail.removeSuffix(".git").split('/').filter { it.isNotBlank() }
        if (parts.size < 2) return null
        return parts[0] to parts[1]
    }


    fun pull() = pullInternal(force = false)

    /** 用户在弹框里选了「丢弃本地改动，直接拉」 */
    fun pullForce() {
        _state.update { it.copy(pullGuard = null) }
        pullInternal(force = true)
    }

    /** 弹框里选了「先提交再拉」 */
    fun commitThenPull() {
        _state.update { it.copy(pullGuard = null) }
        viewModelScope.launch {
            val path = repo()
            val changes = _state.value.changes
            if (changes.isNotEmpty()) {
                _state.update { it.copy(loading = true, busyLabel = "正在提交…") }
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        changes.forEach { c -> runCatching { engine.stage(path, c.path) } }
                        val (author, email) = settingsStore.identity(engine)
                        engine.commit(path, "拉取前自动提交 " + stamp(), author, email)
                    }.isSuccess
                }
                _state.update { it.copy(loading = false, busyLabel = null) }
                if (!ok) {
                    _state.update { it.copy(error = "自动提交失败，先手动处理改动") }
                    refresh()
                    return@launch
                }
                refresh()
            }
            pullInternal(force = false)
        }
    }

    /** 把某个大文件加进 .gitignore（已存在则不重复加） */
    fun ignoreFile(relPath: String) {
        val path = _state.value.repoPath
        if (path.isBlank() || relPath.isBlank()) return
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val f = File(path, ".gitignore")
                    val old = if (f.exists()) f.readText() else ""
                    val entry = "/" + relPath.trimStart('/')
                    val lines = old.lines().map { it.trim() }
                    if (lines.contains(entry) || lines.contains(relPath)) return@runCatching false
                    val head = if (old.isBlank() || old.endsWith("\n")) old else old + "\n"
                    val add = if (old.isBlank()) "# 大文件不入库（GitStudio）\n$entry\n" else "\n# 大文件不入库（GitStudio）\n$entry\n"
                    engine.writeFile(path, ".gitignore", head + add)
                    true
                }.getOrDefault(false)
            }
            if (ok) {
                showMessage("已加入 .gitignore：$relPath")
                loadRepoSize()
                refresh()
            } else {
                showMessage(".gitignore 里已经有这一条了")
            }
        }
    }

    /** 一次性补全 Android/Gradle 常见忽略项，只加缺的那些 */
    fun appendAndroidGitignore() {
        val path = _state.value.repoPath
        if (path.isBlank()) return
        val wanted = listOf(
            "build/", ".gradle/", "local.properties", ".idea/", "*.iml",
            "captures/", ".cxx/", "*.apk", "*.aab", "*.jks", "*.keystore", ".DS_Store"
        )
        viewModelScope.launch {
            val added = withContext(Dispatchers.IO) {
                runCatching {
                    val f = File(path, ".gitignore")
                    val old = if (f.exists()) f.readText() else ""
                    val have = old.lines().map { it.trim() }.toSet()
                    val missing = wanted.filter { it !in have }
                    if (missing.isEmpty()) return@runCatching 0
                    val head = if (old.isBlank() || old.endsWith("\n")) old else old + "\n"
                    val block = (if (old.isBlank()) "" else "\n") +
                        "# Android / Gradle（GitStudio 补全）\n" + missing.joinToString("\n") + "\n"
                    engine.writeFile(path, ".gitignore", head + block)
                    missing.size
                }.getOrDefault(0)
            }
            if (added > 0) {
                showMessage("已补全 $added 条忽略规则")
                loadRepoSize()
                refresh()
            } else {
                showMessage(".gitignore 已经很全了")
            }
        }
    }

    /** 扫描所有带冲突标记的文件，按 hunk 拆开，供逐块选择保留哪边 */
    fun loadConflicts() {
        val path = _state.value.repoPath
        if (path.isBlank() || _state.value.conflictsBusy) return
        _state.update { it.copy(conflictsBusy = true) }
        viewModelScope.launch {
            val hunks = withContext(Dispatchers.IO) {
                runCatching {
                    val root = File(path)
                    val out = mutableListOf<ConflictHunk>()
                    root.walkTopDown()
                        .onEnter { it.name != ".git" && it.name != "build" && it.name != ".gradle" && it.name != "node_modules" }
                        .filter { it.isFile && it.length() < 2_000_000 }
                        .forEach { f ->
                            val text = runCatching { f.readText() }.getOrNull() ?: return@forEach
                            if (!text.contains("<<<<<<<")) return@forEach
                            val rel = f.relativeTo(root).path
                            out.addAll(parseHunks(rel, text.lines()))
                        }
                    out
                }.getOrDefault(emptyList())
            }
            _state.update { it.copy(conflictHunks = hunks, conflictsBusy = false) }
        }
    }

    /** 把冲突行拆成 hunk；容忍没有 ||||||| 基线的普通冲突 */
    private fun parseHunks(rel: String, lines: List<String>): List<ConflictHunk> {
        val out = mutableListOf<ConflictHunk>()
        var i = 0
        var idx = 0
        while (i < lines.size) {
            if (!lines[i].startsWith("<<<<<<<")) { i++; continue }
            val start = i
            val ours = mutableListOf<String>()
            val theirs = mutableListOf<String>()
            var side = 0 // 0=ours 1=base 2=theirs
            i++
            while (i < lines.size) {
                val l = lines[i]
                when {
                    l.startsWith("|||||||") -> { side = 1; i++ }
                    l.startsWith("=======") && side != 2 -> { side = 2; i++ }
                    l.startsWith(">>>>>>>") -> { i++; break }
                    side == 0 -> { ours.add(l); i++ }
                    side == 2 -> { theirs.add(l); i++ }
                    else -> i++ // 基线内容丢掉
                }
            }
            out.add(ConflictHunk(rel, idx, start + 1, ours, theirs))
            idx++
        }
        return out
    }

    /** keepOurs=true 保留本地版本，false 保留远端版本；只处理这一处 */
    fun resolveHunk(file: String, index: Int, keepOurs: Boolean) {
        val path = _state.value.repoPath
        if (path.isBlank()) return
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val f = File(path, file)
                    if (!f.exists()) return@runCatching false
                    val lines = f.readText().lines()
                    val hunks = parseHunks(file, lines)
                    val target = hunks.firstOrNull { it.index == index } ?: return@runCatching false
                    // 重新定位这一段的行范围
                    var start = -1
                    var end = -1
                    var seen = -1
                    var i = 0
                    while (i < lines.size) {
                        if (lines[i].startsWith("<<<<<<<")) {
                            seen++
                            if (seen == index) { start = i; break }
                        }
                        i++
                    }
                    if (start < 0) return@runCatching false
                    end = start
                    while (end < lines.size && !lines[end].startsWith(">>>>>>>")) end++
                    if (end >= lines.size) return@runCatching false
                    val chosen = if (keepOurs) target.ours else target.theirs
                    val newLines = lines.subList(0, start) + chosen + lines.subList(end + 1, lines.size)
                    engine.writeFile(path, file, newLines.joinToString("\n"))
                    true
                }.getOrDefault(false)
            }
            if (ok) {
                showMessage(if (keepOurs) "已保留本地版本" else "已保留远端版本")
                reloadTabFromDisk(file)
                loadConflicts()
                refresh()
            } else {
                showMessage("这段冲突已经变了，重新扫一下")
                loadConflicts()
            }
        }
    }

    /** 整份文件按一边解决，剩下的全清掉 */
    fun resolveAllInFile(file: String, keepOurs: Boolean) {
        val path = _state.value.repoPath
        if (path.isBlank()) return
        viewModelScope.launch {
            val n = withContext(Dispatchers.IO) {
                runCatching {
                    val f = File(path, file)
                    if (!f.exists()) return@runCatching 0
                    var lines = f.readText().lines()
                    var count = 0
                    while (true) {
                        val hunks = parseHunks(file, lines)
                        if (hunks.isEmpty()) break
                        val h = hunks.first()
                        var start = -1
                        var i = 0
                        while (i < lines.size) {
                            if (lines[i].startsWith("<<<<<<<")) { start = i; break }
                            i++
                        }
                        if (start < 0) break
                        var end = start
                        while (end < lines.size && !lines[end].startsWith(">>>>>>>")) end++
                        if (end >= lines.size) break
                        val chosen = if (keepOurs) h.ours else h.theirs
                        lines = lines.subList(0, start) + chosen + lines.subList(end + 1, lines.size)
                        count++
                    }
                    if (count > 0) engine.writeFile(path, file, lines.joinToString("\n"))
                    count
                }.getOrDefault(0)
            }
            showMessage(if (n > 0) "已处理 $file 的 $n 处冲突" else "没有可处理的冲突")
            reloadTabFromDisk(file)
            loadConflicts()
            refresh()
        }
    }

    /** 统计仓库体积：.git、工作区、一级目录占比、最大文件 */
    fun loadRepoSize() {
        val path = _state.value.repoPath
        if (path.isBlank() || _state.value.repoSizeBusy) return
        _state.update { it.copy(repoSizeBusy = true) }
        viewModelScope.launch {
            val size = withContext(Dispatchers.IO) {
                runCatching {
                    val root = File(path)
                    val gitDir = File(root, ".git")
                    var gitBytes = 0L
                    if (gitDir.exists()) {
                        gitDir.walkTopDown().filter { it.isFile }.forEach { gitBytes += it.length() }
                    }
                    var workBytes = 0L
                    val dirTotals = mutableMapOf<String, Long>()
                    val files = mutableListOf<Pair<String, Long>>()
                    root.walkTopDown()
                        .onEnter { it.name != ".git" && it.name != "build" && it.name != ".gradle" && it.name != "node_modules" }
                        .filter { it.isFile }
                        .forEach { f ->
                            val len = f.length()
                            workBytes += len
                            val rel = f.relativeTo(root).path
                            val top = if (rel.contains('/')) rel.substringBefore('/') else "(根目录)"
                            dirTotals[top] = (dirTotals[top] ?: 0L) + len
                            if (len > 200_000) files.add(rel to len)
                        }
                    RepoSize(
                        gitBytes = gitBytes,
                        workBytes = workBytes,
                        dirs = dirTotals.entries.sortedByDescending { it.value }.take(6).map { it.key to it.value },
                        bigFiles = files.sortedByDescending { it.second }.take(6)
                    )
                }.getOrNull()
            }
            _state.update { it.copy(repoSize = size ?: it.repoSize, repoSizeBusy = false) }
        }
    }

    fun setDockTerm(on: Boolean) {
        _state.update { it.copy(dockTerm = on) }
    }

    fun dismissPullGuard() {
        _state.update { it.copy(pullGuard = null) }
    }

    private fun pullInternal(force: Boolean) {
        val remote = projectRemote().let { if (it.url.isBlank()) effectiveRemote() else it }
        if (remote.url.isBlank()) {
            _state.update { it.copy(error = "先在设置里配置仓库地址与 Token") }
            return
        }
        val branch = _state.value.branch.ifBlank { remote.branch.ifBlank { "main" } }
        // 拉取会把本地工作区对齐到远端：先看会不会冲掉东西
        if (!force) {
            val dirty = _state.value.changes.size
            val ahead = aheadCount()
            if (dirty > 0) {
                _state.update {
                    it.copy(
                        pullGuard = PullGuard(dirty, ahead, ""),
                        error = null
                    )
                }
                return
            }
        }

        viewModelScope.launch {
            _state.update { it.copy(loading = true, busyLabel = "正在拉取…", error = null) }
            if (force) termLog("$ git fetch --force ${remote.url}")
            var backupBranch = ""
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    runCatching {
                        snapshotStore.create(
                            File(repo()), "拉取前自动备份", commitCount = engine.commitCount(repo()),
                            branch = branch
                        )
                        snapshotStore.prune(settingsStore.current.backupRetention)
                    }
                    backupBranch = runCatching { engine.backupBranch(repo()) }.getOrDefault("")
                    engine.fetch(repo(), remote, branch)
                }
            }
            result.onSuccess { fetched ->
                _state.update {
                    it.copy(
                        loading = false,
                        busyLabel = null,
                        remoteSha = fetched.sha,
                        remoteCheckedAt = System.currentTimeMillis()
                    )
                }
                showMessage(
                    when {
                        fetched.upToDate -> "已是最新"
                        backupBranch.isNotEmpty() -> "已更新到 ${fetched.sha.take(7)}，原状态存为 $backupBranch"
                        else -> "已更新到 ${fetched.sha.take(7)}"
                    }
                )
                refresh()
            }.onFailure { e ->
                _state.update {
                    it.copy(loading = false, busyLabel = null, error = e.message ?: "拉取失败")
                }
            }
        }
    }

    /** 本地比远端多几个提交：在提交列表里找远端 sha 的位置就是领先数 */
    private fun aheadCount(): Int {
        val local = _state.value.commits.map { it.sha }
        val remoteSha = _state.value.remoteSha
        if (remoteSha.isBlank() || local.isEmpty()) return 0
        val idx = local.indexOfFirst { it == remoteSha }
        return if (idx < 0) 0 else idx
    }

    /** 扫描工作区里的冲突标记，列文件与行号 */
    fun scanConflicts() {
        viewModelScope.launch {
            val path = repo()
            val hits = withContext(Dispatchers.IO) {
                runCatching {
                    val root = File(path)
                    val out = mutableListOf<Pair<String, List<Int>>>()
                    root.walkTopDown()
                        .onEnter { it.name != ".git" && it.name != "build" && it.name != "node_modules" && !it.name.startsWith(".") }
                        .filter { it.isFile && it.length() < 2_000_000 }
                        .forEach { f ->
                            val text = runCatching { f.readText() }.getOrNull() ?: return@forEach
                            if (!text.contains("<<<<<<<")) return@forEach
                            val lines = text.lines()
                            val marks = lines.indices.filter { i ->
                                val t = lines[i]
                                t.startsWith("<<<<<<<") || t.startsWith("=======") || t.startsWith(">>>>>>>")
                            }.map { it + 1 }
                            if (marks.isNotEmpty()) {
                                out.add(f.relativeTo(root).path to marks.take(12))
                            }
                        }
                    out
                }.getOrDefault(emptyList())
            }
            if (hits.isEmpty()) {
                showMessage("没有发现冲突标记")
            } else {
                termLog("$ git conflicts")
                hits.forEach { (f, marks) ->
                    termLog("· $f  标记行：${marks.joinToString(", ")}", 2)
                }
                termLog("在编辑器里删掉 <<<<<<< / ======= / >>>>>>> 三行并合并内容，然后提交", 1)
                loadConflicts()
                showMessage("发现 ${hits.size} 个文件带冲突标记，已列在终端")
            }
        }
    }

    /**
     * 同步：先把远端拉到本地（有本地改动会先快照），再把本地推上去。
     * 手机上最常见的就是「拉一下再推一下」，合成一个按钮少点一次。
     */
    fun sync() {
        val remote = projectRemote()
        if (remote.url.isBlank()) {
            _state.update { it.copy(error = "还没有远程地址：先在设置里配 Token，推送时会自动建仓") }
            push()
            return
        }
        if (_state.value.loading) return
        val branch = _state.value.branch.ifBlank { remote.branch.ifBlank { "main" } }
        viewModelScope.launch {
            _state.update { it.copy(loading = true, busyLabel = "正在拉取…", error = null) }
            termLog("$ git pull --rebase ${remote.url}")
            val pulled = withContext(Dispatchers.IO) {
                runCatching {
                    runCatching {
                        snapshotStore.create(
                            File(repo()), "同步前自动备份", commitCount = engine.commitCount(repo()),
                            branch = branch
                        )
                        snapshotStore.prune(settingsStore.current.backupRetention)
                    }
                    engine.fetch(repo(), remote, branch)
                }
            }
            pulled.onFailure { e ->
                _state.update {
                    it.copy(loading = false, busyLabel = null, error = "同步中断（拉取）：${e.message ?: "失败"}")
                }
                return@launch
            }
            val fetched = pulled.getOrThrow()
            _state.update {
                it.copy(
                    busyLabel = "正在推送…",
                    remoteSha = fetched.sha,
                    remoteCheckedAt = System.currentTimeMillis()
                )
            }
            val pushed = withContext(Dispatchers.IO) {
                runCatching { pushWithRetry(repo(), remote, branch) }
            }
            pushed.onSuccess { msg ->
                termLog("✓ 已同步：$msg")
                finishPush("已同步：${if (fetched.upToDate) "本地本来就是最新" else "收到 ${fetched.sha.take(7)}"}；$msg")
                refresh()
            }.onFailure { e ->
                _state.update {
                    it.copy(
                        loading = false,
                        busyLabel = null,
                        error = "拉取成功，推送失败：${e.message ?: "失败"}"
                    )
                }
                refresh()
            }
        }
    }


    // ------------------------------------------------------------------
    // 终端：常驻 shell + 内置 git / gh
    // ------------------------------------------------------------------

    @Volatile private var shell: Process? = null
    @Volatile private var shellBuf = StringBuilder()
    private var shellReader: Thread? = null
    @Volatile private var termCapture: StringBuilder? = null

    fun clearTerminal() = _state.update { it.copy(termLines = emptyList()) }

    fun setTerminalOpen(open: Boolean) = _state.update { it.copy(termOpen = open) }

    /** 有捕获缓冲时先攒着，命令跑完再一次性写进终端（这样管道能用） */
    /** 无条件写进终端（按钮触发的推送/建仓也走这里，用户能在终端看到输出） */
    private fun termLog(text: String, kind: Int = 0) {
        if (text.isEmpty()) return
        _state.update { it.copy(termLines = (it.termLines + TermLine(text, kind)).takeLast(800)) }
    }

    private fun termSay(text: String, kind: Int = 0) {
        if (text.isEmpty()) return
        val cap = termCapture
        if (cap != null) {
            cap.append(text).append('\n')
            return
        }
        _state.update { it.copy(termLines = (it.termLines + TermLine(text, kind)).takeLast(800)) }
    }

    private fun ensureShell(): Process {
        shell?.let { if (it.isAlive) return it }
        val cwd = _state.value.repoPath.ifBlank { workspacePath() }
        val pb = ProcessBuilder("/system/bin/sh")
        pb.directory(File(cwd).takeIf { it.isDirectory })
        pb.environment()["PATH"] = "/system/bin:/system/xbin:/vendor/bin"
        pb.environment()["TERM"] = "dumb"
        pb.environment()["HOME"] = File(getApplication<Application>().filesDir, "home").apply { mkdirs() }.absolutePath
        pb.environment()["PS1"] = "$ "
        pb.redirectErrorStream(true)
        val proc = pb.start()
        shellBuf = StringBuilder()
        val reader = Thread {
            val buf = ByteArray(4096)
            try {
                while (true) {
                    val n = proc.inputStream.read(buf)
                    if (n <= 0) break
                    val chunk = String(buf, 0, n)
                    synchronized(shellBuf) { shellBuf.append(chunk) }
                }
            } catch (_: Throwable) {
            }
        }.apply { isDaemon = true; start() }
        shell = proc
        shellReader = reader
        return proc
    }

    /** 在常驻 shell 里执行一条命令，返回（输出, 退出码） */
    private fun shExec(command: String, timeoutMs: Long = 20000): Pair<String, Int> {
        val proc = ensureShell()
        val token = "__GS_END_${System.nanoTime()}__"
        synchronized(shellBuf) { shellBuf.setLength(0) }
        runCatching {
            val stdin = proc.outputStream
            stdin.write((command + "\n").toByteArray())
            stdin.write(("printf '" + "\\n" + token + "%s|%s" + "\\n" + "' \"$?\" \"\$PWD\"\n").toByteArray())
            stdin.flush()
        }.onFailure { return Pair("sh: 写不进去（${it.message}）\n", 1) }

        val deadline = System.currentTimeMillis() + timeoutMs
        val sb = StringBuilder()
        while (System.currentTimeMillis() < deadline) {
            val chunk: String
            synchronized(shellBuf) {
                chunk = shellBuf.toString()
                shellBuf.setLength(0)
            }
            sb.append(chunk)
            val text = sb.toString()
            val idx = text.indexOf(token)
            if (idx >= 0) {
                val end = text.indexOf('\n', idx)
                val meta = text.substring(idx + token.length, if (end < 0) text.length else end).trim()
                val code = meta.substringBefore('|').trim().toIntOrNull() ?: 0
                val pwd = meta.substringAfter('|', "").trim()
                if (pwd.isNotBlank()) _state.update { it.copy(termCwd = pwd) }
                val out = text.substring(0, idx).trimEnd('\n', '\r')
                return Pair(out, code)
            }
            Thread.sleep(40)
        }
        return Pair(sb.toString().trimEnd('\n', '\r') + "\n（超时：命令可能还在跑）", 124)
    }

    /** 管道：把左边收集到的文本喂给右边的 shell 命令 */
    private fun shPipe(pipeCmd: String, input: String): String = runCatching {
        val cwd = _state.value.repoPath.ifBlank { workspacePath() }
        val proc = ProcessBuilder("/system/bin/sh", "-c", pipeCmd)
            .directory(File(cwd).takeIf { it.isDirectory })
            .redirectErrorStream(true)
            .start()
        proc.outputStream.use { it.write(input.toByteArray()); it.flush() }
        val out = proc.inputStream.bufferedReader().readText()
        proc.waitFor(10, java.util.concurrent.TimeUnit.SECONDS)
        out.trimEnd('\n')
    }.getOrElse { "（管道执行失败：${it.message}）" }

    fun runTerminal(rawInput: String) {
        var input = rawInput.trim()
        if (input.isEmpty()) return
        if (_state.value.termRunning) return
        // 别名展开：只替换第一个词，后面的参数原样接上
        val firstWord = input.substringBefore(' ')
        val aliasVal = runCatching { aliasStore.get(firstWord) }.getOrNull()
        if (aliasVal != null) {
            val restArgs = input.removePrefix(firstWord).trim()
            input = if (restArgs.isEmpty()) aliasVal else "$aliasVal $restArgs"
        }
        termSay("$ $input", 1)
        _state.update {
            it.copy(termHistory = (it.termHistory + input).takeLast(80))
        }

        viewModelScope.launch {
            _state.update { it.copy(termRunning = true) }
            runCatching {
                // 先按第一个管道切开：左边可能是内置命令，右边一定是 shell
                val segs = splitTopLevelPipes(input)
                val head = segs.first()
                val tail = segs.drop(1)
                val argvs = head.trim().split(Regex("\\s+"))
                val builtin = argvs.firstOrNull()

                if (builtin == "alias") {
                    val body = input.removePrefix("alias").trim()
                    if (body.isEmpty()) {
                        val map = aliasStore.all()
                        if (map.isEmpty()) termLog("还没有别名。用法：alias st git status", 0) else {
                            map.forEach { (k, v) -> termLog("alias $k='$v'") }
                        }
                    } else {
                        val clean = body.removePrefix("-d ").trim()
                        val name = clean.substringBefore('=').substringBefore(' ').trim()
                        val value = if (clean.contains('=')) clean.substringAfter('=').trim()
                        else clean.removePrefix(name).trim()
                        if (value.isBlank()) {
                            aliasStore.remove(name)
                            termLog("已删除别名 $name", 1)
                        } else {
                            aliasStore.put(name, value)
                            termLog("✓ $name → $value", 1)
                        }
                    }
                } else if (builtin == "unalias") {
                    val name = argvs.getOrNull(1)
                    if (name == null) termLog("用法：unalias st", 2) else {
                        aliasStore.remove(name)
                        termLog("已删除别名 $name", 1)
                    }
                } else if (builtin == "clear" || builtin == "cls") {
                    clearTerminal()
                } else if (builtin == "diagnose" || builtin == "gs" && argvs.getOrNull(1) == "diagnose") {
                    runDiagnose()
                } else if (builtin == "push" || builtin == "sync") {
                    // 裸命令也走一键推送，省得记 git 参数；push all 走多项目批量
                    if (argvs.getOrNull(1) == "all" || argvs.getOrNull(1) == "--all") {
                        pushAllProjects()
                    } else {
                        termLog("→ 一键推送", 1)
                        push()
                    }
                } else if (builtin == "git" || builtin == "gh") {
                    val cap = StringBuilder()
                    termCapture = cap
                    try {
                        if (builtin == "git") runGitCommand(argvs.drop(1)) else runGhCommand(argvs.drop(1))
                    } finally {
                        termCapture = null
                    }
                    var text = cap.toString().trimEnd('\n')
                    if (text.isEmpty()) text = ""
                    if (tail.isEmpty()) {
                        if (text.isNotEmpty()) termSay(text)
                    } else {
                        var piped = text
                        tail.forEach { p -> piped = withContext(Dispatchers.IO) { shPipe(p, piped) } }
                        if (piped.isNotBlank()) termSay(piped)
                    }
                } else {
                    val cwd = _state.value.repoPath.ifBlank { workspacePath() }
                    if (!File(cwd).isDirectory) {
                        throw GitException("工作目录不存在：$cwd")
                    }
                    val (out, code) = withContext(Dispatchers.IO) { shExec(input) }
                    if (out.isNotBlank()) termSay(out)
                    if (code != 0) termSay("（退出码 $code）", 2)
                }
            }.onFailure { e -> termSay(e.message ?: "命令执行失败", 2) }
            _state.update { it.copy(termRunning = false) }
        }
    }




    /**
     * 用 REST 复核（不经过 git 协议）：返回一句人能读懂的话。
     * git 协议说 ok、REST 说 404，说明中间层伪造了响应或 token 看不到这个仓库。
     */
    private suspend fun restVerifyRemote(token: String): String {
        val slug = com.gitstudio.editor.core.parseGitHubSlug(effectiveRemote().url) ?: return ""
        return withContext(Dispatchers.IO) {
            runCatching { githubApi.repoProbe(token, slug.first, slug.second) }.fold(
                onSuccess = { p ->
                    when (p.code) {
                        200 -> "REST 复核：GET /repos/${slug.first}/${slug.second} → 200，" +
                            if (p.privateRepo) "**private**（未登录或换账号看会显示 0 个仓库，正常）"
                            else "public（任何人打开 github.com/${slug.first}/${slug.second} 都能看到）"
                        404 -> "REST 复核：GET /repos/${slug.first}/${slug.second} → **404**。" +
                            "git 协议说成功但 API 说没有，说明请求被中间层伪装，或 token 不属于该仓库"
                        401 -> "REST 复核：401，Token 已失效"
                        else -> "REST 复核：HTTP ${p.code} ${p.body.take(120)}"
                    }
                },
                onFailure = { e -> "REST 复核失败：${e.message}" }
            )
        }
    }

    /** 网络类失败自动重试一次（429/5xx/超时/连接被重置），其余直接抛 */
    private fun pushWithRetry(
        path: String,
        cfg: RemoteConfig,
        branch: String,
        onStep: ((String) -> Unit)? = null
    ): String {
        return try {
            engine.push(path, cfg, branch, onStep)
        } catch (e: Exception) {
            if (!isRetryable(e.message)) throw e
            onStep?.invoke("失败：${e.message}，1.5 秒后重试一次…")
            Thread.sleep(1500)
            engine.push(path, cfg, branch, onStep)
        }
    }

    private fun isRetryable(msg: String?): Boolean {
        val m = msg ?: return false
        return listOf("超时", "timeout", "网络", "429", "502", "503", "504", "Broken pipe", "reset").any {
            m.contains(it, ignoreCase = true)
        }
    }

    /** 一键诊断：把「到底卡在哪」的关键证据全打出来 */
    private suspend fun runDiagnose() {
        val path = _state.value.repoPath
        val remote = effectiveRemote()
        termSay("=== GitStudio 诊断 ===")
        termSay("仓库：${path.ifBlank { "(没有打开)" }}")
        termSay("分支：${_state.value.branch}")
        termSay("远程：${remote.url.ifBlank { "(未配置)" }}")
        termSay("Token：${if (remote.token.isBlank()) "未配置" else "已配置（${remote.token.take(4)}…${remote.token.takeLast(4)}）"}")
        termSay("")

        // 1. 本地
        if (path.isNotBlank()) {
            val head = withContext(Dispatchers.IO) { NativeGit.head(path) }?.trim().orEmpty()
            termSay("[1] 本地 HEAD：${head.ifBlank { "(没有提交)" }}")
            val changes = withContext(Dispatchers.IO) { runCatching { engine.status(path) }.getOrNull() }
            termSay("    未提交改动：${changes?.size ?: -1} 个")
            val isRepo = File(path, ".git/HEAD").exists()
            termSay("    .git/HEAD 存在：${if (isRepo) "是" else "否（不是 git 仓库）"}")
        } else {
            termSay("[1] 跳过：没有打开仓库")
        }

        // 2. Token
        if (remote.token.isNotBlank()) {
            withContext(Dispatchers.IO) {
                runCatching { githubApi.account(remote.token) }
            }.onSuccess { acc ->
                termSay("[2] Token 属于：${acc.login}（scope: ${acc.scopes.ifBlank { "fine-grained" }}）")
            }.onFailure { e ->
                termSay("[2] Token 校验失败：${e.message}", 2)
            }
        } else {
            termSay("[2] 跳过：没有 Token", 2)
        }

        // 3. 仓库是否存在
        val slug = com.gitstudio.editor.core.parseGitHubSlug(remote.url)
        if (slug != null && remote.token.isNotBlank()) {
            val probe = withContext(Dispatchers.IO) {
                runCatching { githubApi.repoProbe(remote.token, slug.first, slug.second) }
            }
            probe.onSuccess { p ->
                termSay("[3] GET /repos/${slug.first}/${slug.second} → HTTP ${p.code}")
                when (p.code) {
                    200 -> termSay(
                        "    仓库存在：${if (p.privateRepo) "private" else "public"}，" +
                            "默认分支 ${p.defaultBranch.ifBlank { "(空)" }}"
                    )
                    404 -> termSay("    仓库不存在！这就是「GitHub 上看不到」的直接原因", 2)
                    403 -> termSay("    没有权限看到这个仓库（Token 不属于该账号，或缺 repo scope）", 2)
                    else -> termSay("    ${p.body.take(200)}", 2)
                }
            }.onFailure { e -> termSay("[3] 查询失败：${e.message}", 2) }
        } else {
            termSay("[3] 跳过：远程地址解析不出 owner/repo")
        }

        // 4. 远端引用
        if (remote.url.isNotBlank()) {
            val refs = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = engine.discoverRaw(
                        engine.normalizeBaseUrl(remote.url),
                        remote.token,
                        "receive-pack"
                    )
                    NativeGit.refSha(raw, "refs/heads/${_state.value.branch}")
                }
            }
            refs.onSuccess { sha ->
                termSay("[4] 远端 refs/heads/${_state.value.branch}：${sha?.trim()?.ifBlank { null } ?: "(不存在，需要首推)"}")
            }.onFailure { e ->
                termSay("[4] info/refs 拉取失败：${e.message}", 2)
                termSay("    这一条失败通常说明是网络或 Token 问题，不是仓库问题", 2)
            }
        }
        // 5. 账号仓库列表里有没有它
        if (remote.token.isNotBlank() && slug != null) {
            val listed = withContext(Dispatchers.IO) {
                runCatching {
                    val (code, body) = githubApi.rawGet(remote.token, "/user/repos?per_page=100&sort=updated")
                    if (code != 200) "HTTP $code" else {
                        val arr = org.json.JSONArray(body)
                        var found = false
                        val names = StringBuilder()
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            val full = o.optString("full_name")
                            if (names.length < 300) names.append(full).append("  ")
                            if (full.equals("${slug.first}/${slug.second}", ignoreCase = true)) found = true
                        }
                        "count=${arr.length()} found=$found|${names.toString().trim()}"
                    }
                }
            }
            listed.onSuccess { line ->
                if (line.startsWith("count=")) {
                    val body = line.substringAfter("count=")
                    val total = body.substringBefore(" found=")
                    val found = body.substringAfter("found=").substringBefore("|")
                    termSay("[5] 账号下仓库列表：共 $total 个，包含 ${slug.first}/${slug.second}：${if (found == "true") "是" else "否"}")
                    termSay("    ${body.substringAfter("|").take(200)}")
                } else {
                    termSay("[5] 列表查询失败：$line", 2)
                }
            }.onFailure { e -> termSay("[5] 列表查询失败：${e.message}", 2) }
        } else {
            termSay("[5] 跳过：没有 Token 或解析不出 owner/repo")
        }

        termSay("")
        termSay("诊断结束。把上面 5 段发给开发者即可定位。")
    }

    /** 按 | 切分，跳过引号内的竖线 */
    private fun splitTopLevelPipes(line: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var quote: Char? = null
        for (c in line) {
            when {
                quote != null -> { cur.append(c); if (c == quote) quote = null }
                c == '\'' || c == '"' -> { quote = c; cur.append(c) }
                c == '|' -> { out.add(cur.toString().trim()); cur.setLength(0) }
                else -> cur.append(c)
            }
        }
        out.add(cur.toString().trim())
        return out
    }

    private fun repoOrThrow(): String {
        val path = _state.value.repoPath
        if (path.isBlank()) throw GitException("还没有打开仓库：先回「仓库」页打开一个")
        return path
    }

    private suspend fun runGitCommand(args: List<String>) {
        val sub = args.firstOrNull() ?: "help"
        val rest = args.drop(1).filter { it != "-v" && it != "--verbose" }
        if (sub == "--version" || sub == "version") {
            termSay("gitstudio git 0.6 (C11 内置内核)")
            return
        }
        val path = repoOrThrow()

        when (sub) {
            "status" -> {
                val changes = withContext(Dispatchers.IO) { engine.status(path) }
                val branch = _state.value.branch
                if (changes.isEmpty()) {
                    termSay("On branch $branch\nnothing to commit, working tree clean")
                } else {
                    val staged = changes.filter { it.isStaged }
                    val unstaged = changes.filter { !it.isStaged && !it.isUntracked }
                    val untracked = changes.filter { it.isUntracked }
                    val sb = StringBuilder("On branch $branch\n")
                    if (staged.isNotEmpty()) {
                        sb.append("Changes to be committed:\n")
                        staged.forEach { sb.append("        modified:   ${it.path}\n") }
                    }
                    if (unstaged.isNotEmpty()) {
                        sb.append("Changes not staged for commit:\n")
                        unstaged.forEach { sb.append("        modified:   ${it.path}\n") }
                    }
                    if (untracked.isNotEmpty()) {
                        sb.append("Untracked files:\n")
                        untracked.forEach { sb.append("        ${it.path}\n") }
                    }
                    termSay(sb.toString().trimEnd())
                }
            }
            "log" -> {
                val raw = rest.filter { !it.startsWith("-") }
                val limit = when {
                    rest.contains("-1") || raw.firstOrNull() == "1" -> 1
                    rest.contains("-5") -> 5
                    raw.firstOrNull()?.toIntOrNull() != null -> raw.first().toInt()
                    else -> 15
                }
                val oneline = rest.contains("--oneline")
                val commits = withContext(Dispatchers.IO) { engine.log(path, "HEAD", limit) }
                if (commits.isEmpty()) {
                    termSay("fatal: 还没有任何提交")
                } else if (oneline) {
                    commits.forEach { termSay("${it.sha.take(7)} ${it.summary}") }
                } else {
                    val fmt = java.text.SimpleDateFormat("EEE MMM d HH:mm:ss yyyy", java.util.Locale.ENGLISH)
                    commits.forEach {
                        termSay(
                            "commit ${it.sha}\nAuthor: ${it.author} <${it.email}>\nDate:   ${fmt.format(java.util.Date(it.timeSeconds * 1000))}\n\n    ${it.summary}\n"
                        )
                    }
                }
            }
            "branch", "br" -> {
                val list = withContext(Dispatchers.IO) { engine.branches(path) }
                val newName = rest.firstOrNull { !it.startsWith("-") }
                if (newName != null) {
                    withContext(Dispatchers.IO) { engine.createBranch(path, newName) }
                    termSay("已创建分支 $newName")
                    refresh()
                } else if (rest.contains("-d") || rest.contains("-D")) {
                    val target = rest.lastOrNull { !it.startsWith("-") } ?: throw GitException("用法：git branch -d <name>")
                    withContext(Dispatchers.IO) { engine.deleteBranch(path, target) }
                    termSay("已删除分支 $target")
                    refresh()
                } else if (list.isEmpty()) {
                    termSay("（还没有分支）")
                } else {
                    list.forEach { termSay(if (it.isHead) "* \u001b[32m${it.name}\u001b[0m" else "  ${it.name}") }
                }
            }
            "checkout", "switch" -> {
                val target = rest.firstOrNull { !it.startsWith("-") } ?: throw GitException("用法：git checkout <branch|rev>")
                withContext(Dispatchers.IO) { engine.checkout(path, target) }
                termSay("Switched to '$target'")
                refresh()
            }
            "remote" -> {
                val action = rest.firstOrNull { !it.startsWith("-") }
                val urlArg = rest.firstOrNull { it.startsWith("http") || it.startsWith("git@") }
                val r = effectiveRemote()
                when (action) {
                    "add", "set-url" -> {
                        val url = urlArg ?: throw GitException("用法：git remote $action origin <url>")
                        rememberRemote(url, _state.value.branch, _state.value.repoPath)
                        termSay("origin\t$url")
                        refresh()
                    }
                    "remove", "rm" -> {
                        repoRemoteStore.clear(_state.value.repoPath)
                        _state.update { it.copy(remoteUrl = "", remoteOwn = false) }
                        termSay("已移除 origin")
                    }
                    else -> {
                        if (r.url.isBlank()) termSay("（没有配置远程）")
                        else if (rest.contains("-v")) {
                            termSay("origin\t${r.url} (fetch)\norigin\t${r.url} (push)")
                        } else termSay("origin")
                    }
                }
            }
            "rev-parse" -> {
                val rev = rest.firstOrNull() ?: "HEAD"
                val sha = withContext(Dispatchers.IO) { NativeGit.resolve(path, rev) }
                termSay(sha?.trim().orEmpty().ifBlank { "fatal: ambiguous argument '$rev'" })
            }
            "add" -> {
                val flags = rest.filter { it.startsWith("-") }
                val target = rest.lastOrNull { !it.startsWith("-") }
                val msg = withContext(Dispatchers.IO) {
                    if (flags.contains("-A") || flags.contains("--all") || target == null || target == ".") {
                        val all = engine.status(path)
                        all.forEach { engine.stage(path, it.path) }
                        "已暂存 ${all.size} 个文件"
                    } else {
                        engine.stage(path, target)
                        "已暂存 $target"
                    }
                }
                termSay(msg)
                refresh()
            }
            "reset", "unstage", "restore" -> {
                val staged = rest.contains("--staged")
                val target = rest.lastOrNull { !it.startsWith("-") }
                val msg = withContext(Dispatchers.IO) {
                    if (target == null) {
                        val all = engine.status(path).filter { it.isStaged }
                        all.forEach { engine.unstage(path, it.path) }
                        "已取消暂存 ${all.size} 个文件"
                    } else if (rest.contains("--hard") || staged) {
                        engine.unstage(path, target)
                        "已取消暂存 $target"
                    } else {
                        engine.discard(path, target)
                        "已还原 $target"
                    }
                }
                termSay(msg)
                refresh()
            }
            "commit" -> {
                val mIdx = rest.indexOfFirst { it == "-m" }
                val message = if (mIdx >= 0) rest.drop(mIdx + 1).joinToString(" ").trim('"', '\'')
                else throw GitException("用法：git commit -m \"提交信息\"")
                val (author, email) = settingsStore.identity(engine)
                val sha = withContext(Dispatchers.IO) {
                    engine.status(path).filter { !it.isStaged }.forEach { engine.stage(path, it.path) }
                    engine.commit(path, message, author, email, rest.contains("--amend"))
                }
                termSay("[${_state.value.branch} ${sha.take(7)}] $message")
                refresh()
            }
            "diff" -> {
                val target = rest.lastOrNull { !it.startsWith("-") }
                val staged = rest.contains("--staged") || rest.contains("--cached")
                val text = withContext(Dispatchers.IO) {
                    if (target != null) engine.diff(path, target, staged)
                    else engine.status(path).joinToString("\n") { engine.diff(path, it.path, staged) }
                }
                termSay(if (text.isBlank()) "（没有差异）" else text)
            }
            "show" -> {
                val rev = rest.firstOrNull { !it.startsWith("-") } ?: "HEAD"
                val sha = withContext(Dispatchers.IO) { NativeGit.resolve(path, rev) }?.trim().orEmpty()
                if (sha.isBlank()) throw GitException("unknown revision: $rev")
                val info = withContext(Dispatchers.IO) { engine.log(path, sha, 1) }.firstOrNull()
                val fmt = java.text.SimpleDateFormat("EEE MMM d HH:mm:ss yyyy", java.util.Locale.ENGLISH)
                termSay(
                    "commit ${info?.sha ?: sha}\nAuthor: ${info?.author ?: ""} <${info?.email ?: ""}>\n" +
                        "Date:   ${info?.let { fmt.format(java.util.Date(it.timeSeconds * 1000)) } ?: ""}\n\n    ${info?.summary ?: ""}"
                )
                val files = withContext(Dispatchers.IO) { engine.treeFiles(path, 400) }
                if (rest.contains("--stat")) {
                    files.take(60).forEach { termSay("  ${it.path}") }
                }
            }
            "tag" -> {
                val name = rest.firstOrNull { !it.startsWith("-") }
                if (name == null) {
                    termSay("（用 git tag <name> 打标签）")
                } else {
                    withContext(Dispatchers.IO) { engine.createTag(path, name, null) }
                    termSay("已打标签 $name")
                    refresh()
                }
            }
            "conflicts" -> {
                scanConflicts()
            }
            "all" -> {
                pushAllProjects()
            }
            "size", "du" -> {
                val root = File(path)
                suspend fun dirSize(f: File): Long = withContext(Dispatchers.IO) {
                    f.walkTopDown().filter { it.isFile }.sumOf { it.length() }
                }
                val gitDir = File(root, ".git")
                val gitSize = if (gitDir.exists()) dirSize(gitDir) else 0L
                val workSize = dirSize(root) - gitSize
                fun human(b: Long): String = when {
                    b >= 1024L * 1024 * 1024 -> String.format("%.2f GB", b / 1024.0 / 1024 / 1024)
                    b >= 1024L * 1024 -> String.format("%.1f MB", b / 1024.0 / 1024)
                    b >= 1024 -> String.format("%.0f KB", b / 1024.0)
                    else -> "$b B"
                }
                termSay("仓库：${root.name}")
                termSay("  .git  ${human(gitSize)}")
                termSay("  工作区 ${human(workSize)}")
                val big = withContext(Dispatchers.IO) {
                    root.walkTopDown()
                        .onEnter { it.name != ".git" && it.name != "build" && it.name != "node_modules" }
                        .filter { it.isFile }
                        .sortedByDescending { it.length() }
                        .take(8)
                        .map { it.relativeTo(root).path to it.length() }
                        .toList()
                }
                if (big.isNotEmpty()) {
                    termSay("最大的文件：")
                    big.forEach { (f, len) -> termSay("  ${human(len)}\t$f") }
                }
            }
            "reflog" -> {
                val file = File(path, ".git/logs/HEAD")
                if (!file.exists()) throw GitException("没有 reflog（还没提交过）")
                val lines = file.readLines().takeLast(40).reversed()
                lines.forEachIndexed { idx, line ->
                    val parts = line.split("\t")
                    val head = parts.getOrNull(0).orEmpty()
                    val shas = head.split(" ")
                    val msg = parts.getOrNull(1).orEmpty().trim()
                    val to = shas.getOrNull(1)?.take(7) ?: "0000000"
                    val from = shas.getOrNull(0)?.take(7) ?: "0000000"
                    termSay("$to ${if (idx == 0) "HEAD@{0}" else "HEAD@{$idx}"} $from $msg")
                }
            }
            "stash" -> {
                if (rest.contains("pop") || rest.contains("apply")) {
                    withContext(Dispatchers.IO) { engine.stashPop(path) }
                    termSay("已恢复 stash")
                } else {
                    val msg = withContext(Dispatchers.IO) { engine.stash(path, null) }
                    termSay("Saved working directory: $msg")
                }
                refresh()
            }
            "push" -> {
                val remote = effectiveRemote()
                if (remote.url.isBlank()) throw GitException("fatal: 没有远程地址，先在设置里配 Token，或 git remote add origin <url>")
                termSay("枚举远端引用…")
                val msg = withContext(Dispatchers.IO) {
                    pushWithRetry(path, remote, _state.value.branch) { step -> termSay("  · $step") }
                }
                termSay(msg)
                termSay(restVerifyRemote(remote.token.ifBlank { settingsStore.current.remote.token }))
                runCatching {
                    val head = NativeGit.head(path)?.trim().orEmpty()
                    if (head.isNotBlank()) repoRemoteStore.setPushedSha(path, head)
                }
                finishPush(msg)
                refresh()
            }
            "pull", "fetch" -> {
                val remote = effectiveRemote()
                if (remote.url.isBlank()) throw GitException("fatal: 没有远程地址")
                val fetched = withContext(Dispatchers.IO) { engine.fetch(path, remote, _state.value.branch) }
                termSay("From ${remote.url}\n   已更新到 ${fetched.sha.take(7)}（${if (fetched.upToDate) "Already up to date" else "收到 ${fetched.objectCount} 个对象"}）")
                refresh()
            }
            "sync" -> {
                sync()
                termSay("已在仓库页开始同步（先拉后推）")
            }
            "config" -> {
                val (author, email) = settingsStore.identity(engine)
                termSay("user.name=$author\nuser.email=$email\nremote.origin.url=${effectiveRemote().url}")
            }
            "ls-files" -> {
                val files = withContext(Dispatchers.IO) { engine.treeFiles(path) }
                files.take(400).forEach { termSay(it.path) }
                if (files.size > 400) termSay("… 共 ${files.size} 个文件")
            }
            "init" -> {
                withContext(Dispatchers.IO) { engine.init(path) }
                termSay("Initialized empty Git repository in $path/.git/")
                refresh()
            }
            "clone" -> {
                val url = rest.firstOrNull { !it.startsWith("-") } ?: throw GitException("用法：git clone <url> [dir]")
                val dir = rest.dropWhile { it != url }.getOrNull(1) ?: url.substringAfterLast('/').removeSuffix(".git")
                termSay("Cloning into '$dir'…")
                val target = File(workspacePath(), dir).absolutePath
                File(target).mkdirs()
                withContext(Dispatchers.IO) {
                    engine.init(target)
                    engine.clone(target, RemoteConfig(url = url, token = effectiveRemote().token, branch = "main"), "main")
                }
                rememberRemote(url, "main", target)
                termSay("done.")
                termSay("已把 origin 记到这个目录：$target")
            }
            "help", "--help" -> termSay(
                "内置子命令：status / log [n] [--oneline] / branch [-d] / checkout / switch / remote [-v] /\n" +
                    "  rev-parse / add -A|<path> / reset [--staged] / commit -m \"msg\" / diff [--staged] [path] /\n" +
                    "  show [rev] / tag <name> / stash [pop] / push / pull / fetch / sync / config / ls-files / init / clone"
            )
            else -> throw GitException("git: '$sub' 不在内置内核里（当前支持见 git help）")
        }
    }

    /** 取形如 -t "标题" 的参数值，支持 --key=value */
    private fun argOf(args: List<String>, key: String): String? {
        for (i in args.indices) {
            val a = args[i]
            if (a == key) return args.getOrNull(i + 1)
            if (a.startsWith("$key=")) return a.substringAfter("=")
        }
        return null
    }

    private suspend fun runGhCommand(args: List<String>) {
        val token = effectiveRemote().token.ifBlank { settingsStore.current.remote.token }
        if (token.isBlank()) throw GitException("没有 Token：去设置 → 远程 里填一个")
        val sub = args.firstOrNull() ?: "help"
        val rest = args.drop(1)

        when (sub) {
            "auth" -> {
                val acc = withContext(Dispatchers.IO) { githubApi.account(token) }
                termSay(
                    "github.com\n  ✓ Logged in to github.com account ${acc.login} (token)\n" +
                        "  - scopes: ${acc.scopes.ifBlank { "(fine-grained)" }}\n" +
                        "  - 可建仓: ${if (acc.canCreateRepo) "是" else "否（缺 repo 权限）"}"
                )
            }
            "repo" -> {
                val action = rest.firstOrNull() ?: "view"
                val targets = rest.drop(1).filter { !it.startsWith("-") }
                when (action) {
                    "create" -> {
                        // 兼容 gh 官方参数：--private/--public --source=. --remote=origin --push -d "描述"
                        fun flagValue(vararg flags: String): String? {
                            for (f in flags) {
                                rest.forEachIndexed { idx, a ->
                                    if (a == f) return rest.getOrNull(idx + 1)
                                    if (a.startsWith("$f=")) return a.substringAfter("=")
                                }
                            }
                            return null
                        }
                        val sourceArg = flagValue("--source", "-s")
                        val sourcePath = when {
                            sourceArg == null -> _state.value.repoPath.ifBlank { workspacePath() }
                            sourceArg == "." -> _state.value.repoPath.ifBlank { workspacePath() }
                            else -> File(sourceArg.removePrefix("./")).let {
                                if (it.isAbsolute) it.absolutePath else File(_state.value.repoPath.ifBlank { workspacePath() }, sourceArg).absolutePath
                            }
                        }
                        val remoteName = flagValue("--remote", "-r") ?: "origin"
                        val description = flagValue("--description", "-d")
                        val name = targets.firstOrNull() ?: File(sourcePath).name
                        val isPrivate = !rest.contains("--public")

                        termSay("Creating repository $name (${if (isPrivate) "private" else "public"}) under ${token.take(0)}GitHub …")
                        termSay("  · source: $sourcePath")
                        termSay("  · remote: $remoteName")

                        val created = withContext(Dispatchers.IO) {
                            runCatching { githubApi.createRepo(token, name, isPrivate, description.orEmpty()) }
                        }
                        created.onFailure { e ->
                            throw GitException("建仓失败：${e.message}")
                        }
                        val url = created.getOrThrow()
                        termSay("✓ Created repository ${url.removePrefix("https://github.com/").removeSuffix(".git")} on GitHub")
                        termSay("  · ${url}")
                        rememberRemote(url, _state.value.branch, sourcePath)
                        termSay("  · remote $remoteName -> $url")
                        termSay("  · 可见性：${if (isPrivate) "private（只有登录该账号才能看到，别人打开是 0 个仓库）" else "public"}")
                        termSay(restVerifyRemote(token))

                        if (rest.contains("--push") || rest.contains("-p")) {
                            termSay("Pushing to $remoteName …")
                            val cfg = RemoteConfig(url = url, token = token, branch = _state.value.branch.ifBlank { "main" })
                            val msg = withContext(Dispatchers.IO) {
                                pushWithRetry(sourcePath, cfg, cfg.branch) { step -> termSay("  · $step") }
                            }
                            termSay(msg)
                            finishPush(msg)
                            refresh()
                        }
                    }
                    "list" -> {
                        val (code, body) = withContext(Dispatchers.IO) { githubApi.rawGet(token, "/user/repos?per_page=30&sort=updated") }
                        if (code != 200) { termSay("HTTP $code\n${body.take(400)}") } else {
                            val arr = org.json.JSONArray(body)
                            for (i in 0 until arr.length()) {
                                val o = arr.getJSONObject(i)
                                termSay("${o.optString("full_name")}\t${if (o.optBoolean("private")) "private" else "public"}")
                            }
                        }
                    }
                    "delete" -> {
                        val slug = targets.firstOrNull()?.split("/")?.takeIf { it.size == 2 }
                            ?: com.gitstudio.editor.core.parseGitHubSlug(effectiveRemote().url)?.let { listOf(it.first, it.second) }
                            ?: throw GitException("用法：gh repo delete owner/name --yes")
                        val (code, body) = withContext(Dispatchers.IO) {
                            githubApi.rawDelete(token, "/repos/${slug[0]}/${slug[1]}")
                        }
                        termSay(if (code == 204) "✓ Deleted repository ${slug[0]}/${slug[1]}" else "HTTP $code\n${body.take(400)}")
                    }
                    "edit" -> {
                        val slug = targets.firstOrNull()?.split("/")?.takeIf { it.size == 2 }
                            ?: com.gitstudio.editor.core.parseGitHubSlug(effectiveRemote().url)?.let { listOf(it.first, it.second) }
                            ?: throw GitException("用法：gh repo edit owner/name --visibility public")
                        val vis = when {
                            rest.contains("--visibility") -> rest[rest.indexOf("--visibility") + 1].lowercase()
                            rest.contains("--public") -> "public"
                            rest.contains("--private") -> "private"
                            else -> throw GitException("用法：gh repo edit owner/name --visibility public|private")
                        }
                        val payload = "{\"private\":${vis == "private"}}"
                        val (code, body) = withContext(Dispatchers.IO) {
                            githubApi.rawCall(token, "PATCH", "/repos/${slug[0]}/${slug[1]}", payload)
                        }
                        if (code == 200) {
                            termSay("✓ ${slug[0]}/${slug[1]} 现在是 $vis")
                            termSay("  打开 https://github.com/${slug[0]}/${slug[1]} 就能看到")
                        } else {
                            termSay("HTTP $code\n${body.take(400)}", 2)
                        }
                    }
                    "view", "info" -> {
                        val slug = targets.firstOrNull()?.split("/")?.takeIf { it.size == 2 }
                            ?: com.gitstudio.editor.core.parseGitHubSlug(effectiveRemote().url)?.let { listOf(it.first, it.second) }
                            ?: throw GitException("用法：gh repo view owner/name")
                        val probe = withContext(Dispatchers.IO) { githubApi.repoProbe(token, slug[0], slug[1]) }
                        if (probe.code == 200) {
                            termSay(
                                "${slug[0]}/${slug[1]}\n" +
                                    "  http ${probe.code} · ${if (probe.privateRepo) "private" else "public"} · default ${probe.defaultBranch.ifBlank { "(空仓库)" }}"
                            )
                        } else {
                            termSay("HTTP ${probe.code}\n${probe.body.take(600)}")
                        }
                    }
                    "clone" -> {
                        val slug = targets.firstOrNull() ?: throw GitException("用法：gh repo clone owner/name")
                        val dir = targets.getOrNull(1) ?: slug.substringAfterLast('/')
                        val url = "https://github.com/$slug.git"
                        termSay("Cloning into '$dir'…")
                        val target = File(workspacePath(), dir).absolutePath
                        File(target).mkdirs()
                        withContext(Dispatchers.IO) {
                            engine.init(target)
                            engine.clone(target, RemoteConfig(url = url, token = token, branch = "main"), "main")
                        }
                        termSay("done.")
                    }
                }
            }
            "pr", "issue" -> {
                val slug = com.gitstudio.editor.core.parseGitHubSlug(effectiveRemote().url)
                    ?: throw GitException("先给当前仓库配远程")
                if (sub == "pr" && rest.firstOrNull() == "create") {
                    val title = argOf(rest, "-t") ?: argOf(rest, "--title")
                        ?: throw GitException("用法：gh pr create -t \"标题\" [-b \"说明\"] [--base main] [--draft]")
                    val bodyText = argOf(rest, "-b") ?: argOf(rest, "--body") ?: ""
                    val baseBranch = argOf(rest, "--base") ?: "main"
                    val headBranch = argOf(rest, "--head") ?: _state.value.branch.ifBlank { "main" }
                    val draft = rest.contains("--draft")
                    val payload = org.json.JSONObject()
                        .put("title", title)
                        .put("head", headBranch)
                        .put("base", baseBranch)
                        .put("body", bodyText)
                        .put("draft", draft)
                        .toString()
                    val (code, body) = withContext(Dispatchers.IO) {
                        githubApi.rawCall(token, "POST", "/repos/${slug.first}/${slug.second}/pulls", payload)
                    }
                    if (code == 201) {
                        val o = org.json.JSONObject(body)
                        termSay("✓ 已建 PR #${o.optInt("number")}：${o.optString("html_url")}")
                    } else {
                        termSay("HTTP $code", 2)
                        termSay(body.take(500), 2)
                        if (code == 422) {
                            termSay("")
                            termSay("常见原因：head 分支还没推上去；或 base 与 head 相同；或这两个分支之间没有新提交")
                        }
                    }
                    return@runGhCommand
                }
                val slug2 = slug
                    ?: throw GitException("先给当前仓库配远程，或用 gh api /repos/owner/name/pulls")
                val kind = if (sub == "pr") "pulls" else "issues"
                val (code, body) = withContext(Dispatchers.IO) {
                    githubApi.rawGet(token, "/repos/${slug2.first}/${slug2.second}/$kind?per_page=15&state=all")
                }
                if (code != 200) { termSay("HTTP $code\n${body.take(400)}") } else {
                    val arr = org.json.JSONArray(body)
                    if (arr.length() == 0) termSay("No ${kind} found")
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        termSay("#${o.optInt("number")}\t${o.optString("state")}\t${o.optString("title")}")
                    }
                }
            }
            "release" -> {
                val slug = com.gitstudio.editor.core.parseGitHubSlug(effectiveRemote().url)
                    ?: throw GitException("先给当前仓库配远程")
                val (code, body) = withContext(Dispatchers.IO) {
                    githubApi.rawGet(token, "/repos/${slug.first}/${slug.second}/releases?per_page=15")
                }
                if (code != 200) { termSay("HTTP $code\n${body.take(400)}") } else {
                    val arr = org.json.JSONArray(body)
                    if (arr.length() == 0) termSay("no releases")
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        termSay("${o.optString("tag_name")}\t${o.optString("name")}\t${o.optString("published_at")}")
                    }
                }
            }
            "workflow" -> {
                val slug = com.gitstudio.editor.core.parseGitHubSlug(effectiveRemote().url)
                    ?: throw GitException("先给当前仓库配远程")
                val action = rest.firstOrNull() ?: "list"
                val base2 = "/repos/${slug.first}/${slug.second}"
                suspend fun findWorkflow(key: String): String {
                    val (code, body) = withContext(Dispatchers.IO) {
                        githubApi.rawGet(token, "$base2/actions/workflows?per_page=100")
                    }
                    if (code != 200) throw GitException("列 workflow 失败：HTTP $code ${body.take(120)}")
                    val arr = org.json.JSONObject(body).optJSONArray("workflows")
                        ?: throw GitException("这个仓库里没有 workflow：把 .github/workflows/*.yml 推到默认分支之后再看")
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val id = o.optLong("id").toString()
                        val name = o.optString("name")
                        val path = o.optString("path")
                        if (key == id || key.equals(name, true) || key.equals(path, true) || path.endsWith("/" + key)) {
                            return id
                        }
                    }
                    throw GitException("找不到 workflow「$key」，先 gh workflow list 看名字")
                }
                when (action) {
                    "list" -> {
                        val (code, body) = withContext(Dispatchers.IO) {
                            githubApi.rawGet(token, "$base2/actions/workflows?per_page=100")
                        }
                        if (code != 200) { termSay("HTTP $code\n${body.take(300)}", 2) } else {
                            val arr = org.json.JSONObject(body).optJSONArray("workflows")
                            if (arr == null || arr.length() == 0) {
                                termSay("没有找到 workflow。", 2)
                                termSay("检查两点：1) 文件在 .github/workflows/ 下；2) 推的是默认分支")
                            } else {
                                for (i in 0 until arr.length()) {
                                    val o = arr.getJSONObject(i)
                                    termSay("${o.optLong("id")}\t${o.optString("state")}\t${o.optString("name")}\t${o.optString("path")}")
                                }
                                termSay("")
                                termSay("state=active 才能跑；disabled_manually 用 gh workflow enable <名字> 打开")
                            }
                        }
                    }
                    "run", "dispatch" -> {
                        val key = rest.getOrNull(1) ?: throw GitException("用法：gh workflow run <文件名|名字|id> [--ref 分支]")
                        val id = findWorkflow(key)
                        val ref = if (rest.contains("--ref")) rest[rest.indexOf("--ref") + 1] else _state.value.branch.ifBlank { "main" }
                        val payload = "{\"ref\":\"$ref\"}"
                        val (code, body) = withContext(Dispatchers.IO) {
                            githubApi.rawCall(token, "POST", "$base2/actions/workflows/$id/dispatches", payload)
                        }
                        if (code == 204) {
                            termSay("✓ 已触发 workflow $key（ref=$ref）")
                            termSay("  几秒后 gh run list 能看见它")
                        } else termSay("HTTP $code\n${body.take(400)}", 2)
                    }
                    "doctor", "why" -> {
                        // 本地 yml 自检 + 远端状态对照，直接回答“为什么没跑起来”
                        val root = File(_state.value.repoPath, ".github/workflows")
                        if (!root.isDirectory) {
                            termSay("✗ 本地没有 .github/workflows 目录", 2)
                            termSay("  先在仓库根目录建 .github/workflows/xxx.yml，再提交并推到默认分支")
                            return@runGhCommand
                        }
                        val files = root.listFiles { f -> f.isFile && (f.name.endsWith(".yml") || f.name.endsWith(".yaml")) }
                            .orEmpty().sortedBy { it.name }
                        if (files.isEmpty()) {
                            termSay("✗ .github/workflows 里没有 .yml 文件（扩展名必须是 yml/yaml，不能是 .txt）", 2)
                            return@runGhCommand
                        }
                        val (c1, b1) = withContext(Dispatchers.IO) {
                            githubApi.rawGet(token, "$base2/actions/workflows?per_page=100")
                        }
                        val remoteWf = mutableMapOf<String, org.json.JSONObject>()
                        if (c1 == 200) {
                            org.json.JSONObject(b1).optJSONArray("workflows")?.let { arr ->
                                for (i in 0 until arr.length()) {
                                    val o = arr.getJSONObject(i)
                                    remoteWf[o.optString("path")] = o
                                }
                            }
                        }
                        val (c2, b2) = withContext(Dispatchers.IO) {
                            githubApi.rawGet(token, "$base2/actions/permissions")
                        }
                        if (c2 == 200 && !org.json.JSONObject(b2).optBoolean("enabled", true)) {
                            termSay("✗ 这个仓库的 Actions 整体被关掉了（enabled=false）", 2)
                            termSay("  去网页 Settings → Actions → General 打开，或看是不是组织策略")
                        }
                        termSay("本地 workflow 共 ${files.size} 个：")
                        files.forEach { f ->
                            val text = runCatching { f.readText() }.getOrDefault("")
                            val path = ".github/workflows/${f.name}"
                            val onLine = text.lines().firstOrNull { it.trimStart().startsWith("on:") }?.trim()
                            val events = when {
                                onLine == null -> "缺少 on:"
                                onLine.removePrefix("on:").isNotBlank() -> onLine.removePrefix("on:").trim()
                                else -> text.lines().dropWhile { !it.trimStart().startsWith("on:") }.drop(1)
                                    .takeWhile { it.startsWith(" ") || it.trim().isEmpty() }
                                    .mapNotNull { l -> l.trim().substringBefore(":").takeIf { it.isNotBlank() && !l.trim().startsWith("#") } }
                                    .joinToString(", ")
                            }
                            val remote = remoteWf[path]
                            val state = remote?.optString("state") ?: "远端未识别"
                            termSay("")
                            termSay("· ${f.name}")
                            termSay("  触发：${events.ifBlank { "未解析到" }}")
                            termSay("  远端：$state")
                            when {
                                remote == null -> {
                                    termSay("  → 远端没有这个 workflow：文件可能只在本地/别的分支，先推到默认分支", 2)
                                }
                                state == "disabled_manually" -> {
                                    termSay("  → 被手动禁用了：gh workflow enable ${f.name}", 2)
                                }
                                state == "disabled_inactivity" -> {
                                    termSay("  → 长期不活跃被自动禁用：gh workflow enable ${f.name}", 2)
                                }
                                events.contains("workflow_dispatch") && !events.contains("push") -> {
                                    termSay("  → 只能手动触发：gh workflow run ${f.name} --ref ${_state.value.branch.ifBlank { "main" }}")
                                }
                                else -> termSay("  → 状态正常，推一次提交或手动 run 验证")
                            }
                            if (text.contains("secrets.") && !text.contains("secrets.GITHUB_TOKEN")) {
                                val names = Regex("secrets\\.([A-Za-z0-9_]+)").findAll(text).map { it.groupValues[1] }.toSet()
                                termSay("  用到 Secret：${names.joinToString(", ")}（缺了会在运行时报错）")
                            }
                        }
                    }
                    "enable", "disable" -> {
                        val key = rest.getOrNull(1) ?: throw GitException("用法：gh workflow $action <文件名|名字|id>")
                        val id = findWorkflow(key)
                        val (code, body) = withContext(Dispatchers.IO) {
                            githubApi.rawCall(token, "PUT", "$base2/actions/workflows/$id/$action", null)
                        }
                        if (code == 204) termSay("✓ 已${if (action == "enable") "启用" else "禁用"} workflow $key")
                        else termSay("HTTP $code\n${body.take(400)}", 2)
                    }
                    else -> throw GitException("gh workflow: 支持 list / run / enable / disable")
                }
            }
            "run" -> {
                val slug = com.gitstudio.editor.core.parseGitHubSlug(effectiveRemote().url)
                    ?: throw GitException("先给当前仓库配远程")
                // gh run view <id>：看这一次运行里每个 job / step 的结果
                if (rest.firstOrNull() == "view") {
                    val id = rest.getOrNull(1) ?: throw GitException("用法：gh run view <run-id>")
                    val (jc, jb) = withContext(Dispatchers.IO) {
                        githubApi.rawGet(token, "/repos/${slug.first}/${slug.second}/actions/runs/$id/jobs?per_page=50")
                    }
                    if (jc != 200) { termSay("HTTP $jc\n${jb.take(300)}", 2) } else {
                        val jobs = org.json.JSONObject(jb).optJSONArray("jobs")
                        if (jobs == null || jobs.length() == 0) termSay("这次运行没有 job（可能还没开始）") else {
                            for (i in 0 until jobs.length()) {
                                val j = jobs.getJSONObject(i)
                                termSay("■ ${j.optString("name")}  ${j.optString("status")}/${j.optString("conclusion")}", 1)
                                val steps = j.optJSONArray("steps")
                                if (steps != null) {
                                    for (k in 0 until steps.length()) {
                                        val st = steps.getJSONObject(k)
                                        val mark = when (st.optString("conclusion")) {
                                            "success" -> "✓"
                                            "failure" -> "✗"
                                            "skipped" -> "-"
                                            else -> "·"
                                        }
                                        termSay("  $mark ${st.optInt("number")}. ${st.optString("name")}")
                                    }
                                }
                            }
                            termSay("")
                            termSay("失败时看日志：gh run logs $id  或仓库页 CI 卡片里的日志")
                        }
                    }
                    return@runGhCommand
                }
                val (code, body) = withContext(Dispatchers.IO) {
                    githubApi.rawGet(token, "/repos/${slug.first}/${slug.second}/actions/runs?per_page=10")
                }
                if (code != 200) { termSay("HTTP $code\n${body.take(300)}", 2) } else {
                    val arr = org.json.JSONObject(body).optJSONArray("workflow_runs")
                    if (arr == null || arr.length() == 0) termSay("no workflow runs（Actions 从没跑过）") else {
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            termSay("#${o.optInt("run_number")}\t${o.optString("status")}/${o.optString("conclusion")}\t${o.optString("head_branch")}\t${o.optString("name")}")
                        }
                    }
                }
            }
            "api" -> {
                val target = rest.firstOrNull() ?: throw GitException("用法：gh api /repos/owner/name")
                val method = when {
                    rest.contains("-X") -> rest[rest.indexOf("-X") + 1].uppercase()
                    rest.contains("--method") -> rest[rest.indexOf("--method") + 1].uppercase()
                    else -> "GET"
                }
                val bodyIdx = rest.indexOfFirst { it == "-f" || it == "--field" || it == "-d" }
                val payload = if (bodyIdx >= 0) rest.getOrNull(bodyIdx + 1) else null
                val resp = withContext(Dispatchers.IO) { githubApi.rawCall(token, method, target, payload) }
                termSay("HTTP ${resp.first}")
                if (resp.second.isNotBlank()) termSay(resp.second.take(3000))
            }
            "help", "--help" -> termSay(
                "内置：auth status / repo view|create|list|delete|clone / pr / issue / release / workflow /\n" +
                    "  api [GET|POST] <path> [-f '{\"k\":\"v\"}']\n" +
                    "任意 GitHub REST 接口都可以用 gh api 打通。"
            )
            else -> throw GitException("gh: 不认识的命令 '$sub'（gh help 看列表）")
        }
    }

    fun checkRemoteUpdate(silent: Boolean = false) {
        val remote = effectiveRemote()
        if (remote.url.isBlank()) {
            _state.update { it.copy(error = "先在设置里配置仓库地址与 Token") }
            return
        }
        val branch = _state.value.branch.ifBlank { remote.branch.ifBlank { "main" } }
        if (_state.value.remoteChecking) return
        viewModelScope.launch {
            _state.update { it.copy(remoteChecking = true) }
            val result = withContext(Dispatchers.IO) {
                runCatching { engine.remoteHead(remote, branch) }
            }
            result.onSuccess { sha ->
                _state.update {
                    it.copy(
                        remoteChecking = false,
                        remoteSha = sha.orEmpty(),
                        remoteCheckedAt = System.currentTimeMillis()
                    )
                }
                if (!silent) {
                    when {
                        sha.isNullOrEmpty() -> showMessage("远端还没有这个分支")
                        sha == _state.value.headSha -> showMessage("已是最新")
                        else -> showMessage("远端有新提交 ${sha.take(7)}")
                    }
                }
            }.onFailure { e ->
                _state.update {
                    it.copy(remoteChecking = false, error = if (silent) null else (e.message ?: "检查更新失败"))
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // 远程构建（GitHub Actions）
    // ------------------------------------------------------------------

    /** 当前配置对应的 GitHub 仓库；不是 github 地址或没 Token 返回 null */
    private fun ciTarget(): Triple<String, String, String>? {
        val remote = effectiveRemote()
        val token = remote.token.ifBlank { settingsStore.current.remote.token }
        if (token.isBlank()) return null
        val slug = com.gitstudio.editor.core.parseGitHubSlug(remote.url) ?: return null
        return Triple(slug.first, slug.second, token)
    }

    val ciAvailable: Boolean get() = ciTarget() != null

    fun ciRefresh(silent: Boolean = false) {
        val target = ciTarget()
        if (target == null) {
            if (!silent) {
                _state.update { it.copy(ciMessage = "先把远程地址设成 GitHub 仓库，并填上 Token") }
            }
            return
        }
        if (_state.value.ciLoading) return
        val (owner, repo, token) = target
        viewModelScope.launch {
            _state.update { it.copy(ciLoading = true) }
            val result = withContext(Dispatchers.IO) {
                runCatching { githubApi.ciRuns(token, owner, repo) }
            }
            result.onSuccess { runs ->
                _state.update {
                    it.copy(
                        ciLoading = false,
                        ciRuns = runs,
                        ciMessage = if (runs.isEmpty()) "还没有构建记录，点「立即构建」跑第一次" else null
                    )
                }
            }.onFailure { e ->
                _state.update {
                    it.copy(ciLoading = false, ciMessage = if (silent) null else (e.message ?: "读取构建记录失败"))
                }
            }
        }
    }

    fun ciDispatch() {
        val target = ciTarget()
        if (target == null) {
            _state.update { it.copy(ciMessage = "需要 GitHub 仓库地址 + 有 workflow 权限的 Token") }
            return
        }
        if (_state.value.ciDispatching) return
        val (owner, repo, token) = target
        val branch = settingsStore.current.remote.branch.ifBlank { _state.value.branch.ifBlank { "main" } }
        viewModelScope.launch {
            _state.update { it.copy(ciDispatching = true, ciMessage = "正在触发构建…") }
            val result = withContext(Dispatchers.IO) {
                runCatching { githubApi.ciDispatch(token, owner, repo, branch) }
            }
            result.onSuccess { name ->
                _state.update { it.copy(ciDispatching = false, ciMessage = "已触发「$name」，几十秒后出现在列表里") }
                // dispatch 之后 GitHub 要几秒才建 run，等一会儿再拉一次
                delay(6000)
                ciRefresh(silent = true)
            }.onFailure { e ->
                _state.update { it.copy(ciDispatching = false, ciMessage = e.message ?: "触发失败") }
            }
        }
    }


    /** 看某次运行的日志尾部 */
    fun ciOpenLog(run: com.gitstudio.editor.core.GitHubApi.CiRun) {
        val target = ciTarget()
        if (target == null) {
            _state.update { it.copy(ciMessage = "需要 GitHub 仓库地址 + 有 workflow 权限的 Token") }
            return
        }
        val (owner, repo, token) = target
        _state.update {
            it.copy(ciLogLoading = true, ciLog = "", ciLogTitle = "#${run.number} ${run.name}")
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { githubApi.ciLogTail(token, owner, repo, run.id) }
            }
            result.onSuccess { text ->
                _state.update { it.copy(ciLogLoading = false, ciLog = text) }
            }.onFailure { e ->
                _state.update {
                    it.copy(ciLogLoading = false, ciLog = "", ciLogTitle = "", ciMessage = e.message ?: "读取日志失败")
                }
            }
        }
    }

    fun ciCloseLog() {
        _state.update { it.copy(ciLog = "", ciLogTitle = "", ciLogLoading = false) }
    }

    /** 把最新一次构建的产物（zip，内含 APK）下到 Download/GitStudio */
    fun ciDownloadArtifact() {
        val target = ciTarget()
        if (target == null) {
            _state.update { it.copy(ciMessage = "需要 GitHub 仓库地址 + 有 workflow 权限的 Token") }
            return
        }
        val (owner, repo, token) = target
        viewModelScope.launch {
            _state.update { it.copy(ciLoading = true, ciMessage = "正在下载构建产物…") }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(
                        android.os.Environment.getExternalStoragePublicDirectory(
                            android.os.Environment.DIRECTORY_DOWNLOADS
                        ),
                        "GitStudio"
                    )
                    runCatching { githubApi.ciDownloadArtifact(token, owner, repo, dir) }
                        .getOrElse { githubApi.ciDownloadArtifact(token, owner, repo, File(getApplication<Application>().filesDir, "artifacts")) }
                }
            }
            result.onSuccess { file ->
                _state.update {
                    it.copy(
                        ciLoading = false,
                        ciArtifactPath = file.absolutePath,
                        ciMessage = "已下载到 ${file.absolutePath}（${file.length() / 1024 / 1024} MB，解压即 APK）"
                    )
                }
            }.onFailure { e ->
                _state.update { it.copy(ciLoading = false, ciMessage = e.message ?: "下载失败") }
            }
        }
    }

    /** 读 GitHub Releases 最新发行版；silent 时不打扰（无更新/网络异常都不提示） */
    fun checkAppUpdate(silent: Boolean = false) {
        if (_state.value.updateChecking) return
        viewModelScope.launch {
            _state.update { it.copy(updateChecking = true) }
            val current = runCatching {
                getApplication<Application>().packageManager
                    .getPackageInfo(getApplication<Application>().packageName, 0)
                    .versionName.orEmpty()
            }.getOrDefault("")
            val result = withContext(Dispatchers.IO) {
                runCatching { updateChecker.latest(current, settingsStore.current.remote.token) }
            }
            result.onSuccess { update ->
                _state.update { it.copy(updateChecking = false, appUpdate = update) }
                if (!silent) {
                    if (update == null) showMessage("已经是最新版本 $current")
                }
            }.onFailure { e ->
                _state.update { it.copy(updateChecking = false) }
                if (!silent) _state.update { it.copy(error = e.message ?: "检查更新失败") }
            }
        }
    }

    fun dismissAppUpdate() {
        _state.update { it.copy(appUpdate = null) }
    }

    private val githubApi = com.gitstudio.editor.core.GitHubApi()

    /** 在 GitHub 上建一个空仓库，并把当前仓库的 remote 指过去 */
    fun createRemoteRepo(name: String, private: Boolean) {
        val token = settingsStore.current.remote.token
        if (token.isBlank()) {
            _state.update { it.copy(error = "先在设置里填 GitHub Token，勾选 repo 权限") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(loading = true, busyLabel = "正在创建远程仓库…", error = null) }
            val result = withContext(Dispatchers.IO) { runCatching { githubApi.createRepo(token, name, private) } }
            result.onSuccess { cloneUrl ->
                settingsStore.update { it.copy(remote = it.remote.copy(url = cloneUrl)) }
                _state.update { it.copy(loading = false, busyLabel = null) }
                showMessage("远程仓库已创建：$cloneUrl")
            }.onFailure { e ->
                _state.update { it.copy(loading = false, busyLabel = null, error = e.message ?: "创建失败") }
            }
        }
    }

    /** Fork 当前仓库到自己的账号，随后推送就会落到 fork 上 */
    fun forkCurrentRepo() {
        val remote = effectiveRemote()
        val slug = com.gitstudio.editor.core.parseGitHubSlug(remote.url)
        if (slug == null) {
            _state.update { it.copy(error = "当前 remote 不是 GitHub 地址，先在设置里配置") }
            return
        }
        if (remote.token.isBlank()) {
            _state.update { it.copy(error = "Fork 需要 Token，先去设置填一个") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(loading = true, busyLabel = "正在 Fork…", error = null) }
            val result = withContext(Dispatchers.IO) {
                runCatching { githubApi.fork(remote.token, slug.first, slug.second) }
            }
            result.onSuccess { cloneUrl ->
                settingsStore.update { it.copy(remote = it.remote.copy(url = cloneUrl)) }
                _state.update { it.copy(loading = false, busyLabel = null) }
                showMessage("已 Fork 到你的账号，remote 已切到 $cloneUrl")
            }.onFailure { e ->
                _state.update { it.copy(loading = false, busyLabel = null, error = e.message ?: "Fork 失败") }
            }
        }
    }

    fun testConnection() {
        val remote = effectiveRemote()
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { engine.testConnection(remote) }
            }
            result.onSuccess { showMessage(it) }
                .onFailure { _state.update { s -> s.copy(error = it.message ?: "连接失败") } }
        }
    }

    // ------------------------------------------------------------------
    // 编辑器
    // ------------------------------------------------------------------

    fun saveNewFile(path: String) {
        val clean = path.trim().trimStart('/')
        if (clean.isEmpty()) return
        if (repo().isEmpty()) return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val target = File(repo(), clean)
                    target.parentFile?.mkdirs()
                    if (!target.exists()) target.writeText("")
                    runCatching { engine.writeFile(repo(), clean, "") }
                    clean
                }
            }
            result.onSuccess {
                showMessage("已创建 $clean")
                refresh()
                openFile(clean)
            }.onFailure { e ->
                _state.update { it.copy(error = e.message ?: "创建文件失败") }
            }
        }
    }

    /** 新建目录。git 不跟踪空目录，所以顺手放一个 .gitkeep，让它真的出现在文件和更改里 */
    fun createFolder(path: String) {
        val clean = path.trim().trimStart('/').trimEnd('/')
        if (clean.isEmpty() || repo().isEmpty()) return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(repo(), clean)
                    if (!dir.exists() && !dir.mkdirs()) throw IllegalStateException("创建目录失败")
                    if (dir.isFile) throw IllegalStateException("同名文件已存在")
                    val keep = File(dir, ".gitkeep")
                    if (!keep.exists()) keep.writeText("")
                    clean
                }
            }
            result.onSuccess {
                showMessage("已创建目录 $clean")
                refresh()
            }.onFailure { e ->
                _state.update { it.copy(error = e.message ?: "创建目录失败") }
            }
        }
    }

    /** 删除文件或目录（目录递归删），删完刷新列表；已跟踪文件会自然出现在「更改」里 */
    fun deletePath(path: String) {
        val clean = path.trim().trimStart('/')
        if (clean.isEmpty() || repo().isEmpty()) return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val target = File(repo(), clean)
                    if (!target.exists()) throw IllegalStateException("文件不存在")
                    val removed = if (target.isDirectory) target.deleteRecursively() else target.delete()
                    if (!removed) throw IllegalStateException("删除失败，可能没有写权限")
                    runCatching { if (target.isDirectory) engine.stage(repo(), clean) }
                    clean
                }
            }
            result.onSuccess { removed ->
                _state.update { st ->
                    st.copy(
                        tabs = st.tabs.filterNot { it.path == removed || it.path.startsWith("$removed/") },
                        activePath = st.activePath?.takeIf { !it.startsWith(removed) },
                        message = "已删除 $removed"
                    )
                }
                refresh()
            }.onFailure { e ->
                _state.update { it.copy(error = e.message ?: "删除失败") }
            }
        }
    }

    /** 重命名/移动文件，目标路径的父目录会自动创建 */
    fun renamePath(from: String, to: String) {
        val old = from.trim().trimStart('/')
        val new = to.trim().trimStart('/').trimEnd('/')
        if (old.isEmpty() || new.isEmpty() || old == new || repo().isEmpty()) return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val src = File(repo(), old)
                    val dst = File(repo(), new)
                    if (!src.exists()) throw IllegalStateException("源文件不存在")
                    if (dst.exists()) throw IllegalStateException("目标已存在")
                    dst.parentFile?.mkdirs()
                    if (!src.renameTo(dst)) throw IllegalStateException("重命名失败")
                    new
                }
            }
            result.onSuccess { target ->
                _state.update { st ->
                    st.copy(
                        tabs = st.tabs.map { if (it.path == old) it.copy(path = target) else it },
                        activePath = if (st.activePath == old) target else st.activePath,
                        message = "已重命名为 $target"
                    )
                }
                refresh()
            }.onFailure { e ->
                _state.update { it.copy(error = e.message ?: "重命名失败") }
            }
        }
    }

    /** 工作区根目录，界面上给用户看，方便去文件管理器里找 */
    @Volatile
    private var workspaceDir: String = ""

    fun workspacePath(): String = workspaceDir

    private fun warmUpWorkspace() {
        viewModelScope.launch(Dispatchers.IO) {
            workspaceDir = runCatching { engine.defaultWorkspace().absolutePath }.getOrDefault("")
        }
    }

    /** 冲突解决后重新读盘，避免编辑器里还留着带标记的旧内容 */
    private fun reloadTabFromDisk(path: String) {
        val hasTab = _state.value.tabs.any { it.path == path }
        if (!hasTab) return
        viewModelScope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching { engine.readWorkingFile(repo(), path) }.getOrDefault("")
            }
            _state.update { st ->
                st.copy(
                    tabs = st.tabs.map { if (it.path == path) it.copy(text = text, original = text) else it },
                    activePath = path
                )
            }
        }
    }

    fun openFile(path: String) {
        val existing = _state.value.tabs.firstOrNull { it.path == path }
        if (existing != null) {
            _state.update { it.copy(activePath = path) }
            return
        }
        viewModelScope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching { engine.readWorkingFile(repo(), path) }.getOrDefault("")
            }
            _state.update {
                it.copy(
                    tabs = it.tabs + EditorTab(path, text, text),
                    activePath = path
                )
            }
        }
    }

    private class EditHistory {
        val undo = ArrayDeque<String>()
        val redo = ArrayDeque<String>()
        var lastPushAt: Long = 0L
    }

    private val editHistories = mutableMapOf<String, EditHistory>()

    private fun recordHistory(path: String, before: String) {
        val history = editHistories.getOrPut(path) { EditHistory() }
        val now = System.currentTimeMillis()
        // 连续敲字合并成一步，避免每个字符都占一格
        if (now - history.lastPushAt < 450L && history.undo.isNotEmpty()) return
        history.undo.addLast(before)
        while (history.undo.size > 120) history.undo.removeFirst()
        history.redo.clear()
        history.lastPushAt = now
    }

    fun updateActiveText(text: String) {
        val s0 = _state.value
        val path = s0.activePath ?: return
        val before = s0.tabs.firstOrNull { it.path == path }?.text ?: return
        if (before == text) return
        recordHistory(path, before)
        _state.update { s ->
            s.copy(tabs = s.tabs.map { if (it.path == path) it.copy(text = text) else it })
        }
    }

    fun undoEdit() {
        val s = _state.value
        val path = s.activePath ?: return
        val tab = s.tabs.firstOrNull { it.path == path } ?: return
        val history = editHistories[path] ?: return
        val previous = history.undo.removeLastOrNull() ?: return
        history.redo.addLast(tab.text)
        history.lastPushAt = 0L
        _state.update { st ->
            st.copy(tabs = st.tabs.map { if (it.path == path) it.copy(text = previous) else it })
        }
    }

    fun redoEdit() {
        val s = _state.value
        val path = s.activePath ?: return
        val tab = s.tabs.firstOrNull { it.path == path } ?: return
        val history = editHistories[path] ?: return
        val next = history.redo.removeLastOrNull() ?: return
        history.undo.addLast(tab.text)
        history.lastPushAt = 0L
        _state.update { st ->
            st.copy(tabs = st.tabs.map { if (it.path == path) it.copy(text = next) else it })
        }
    }

    fun canUndo(): Boolean = editHistories[_state.value.activePath ?: ""]?.undo?.isNotEmpty() == true

    fun canRedo(): Boolean = editHistories[_state.value.activePath ?: ""]?.redo?.isNotEmpty() == true

    fun saveActive(silent: Boolean = false): Boolean {
        val s = _state.value
        val path = s.activePath ?: return false
        val tab = s.tabs.firstOrNull { it.path == path } ?: return false
        return runCatching {
            val content = if (settingsStore.current.trimOnSave) {
                tab.text.lineSequence().joinToString("\n") { it.trimEnd() }
            } else {
                tab.text
            }
            val target = File(repo(), path)
            target.parentFile?.mkdirs()
            target.writeText(content)
            runCatching { engine.writeFile(repo(), path, content) }
            _state.update { st ->
                st.copy(
                    tabs = st.tabs.map {
                        if (it.path == path) it.copy(text = content, original = content) else it
                    },
                    files = engine.files(repo())
                )
            }
            if (!silent) showMessage("已保存 ${tab.name}")
            refresh()
            true
        }.getOrElse { e ->
            _state.update { it.copy(error = e.message ?: "保存失败") }
            false
        }
    }

    /**
     * 退出或切到后台时调用：把所有有改动的标签页一次性落盘。
     * 先直接写磁盘，再让 native 侧同步索引，任何一步失败都不会丢内容。
     */
    fun saveAllTabs(silent: Boolean = true) {
        val snapshot = _state.value
        if (!snapshot.hasRepo) return
        val dirty = snapshot.tabs.filter { it.text != it.original }
        if (dirty.isEmpty()) return
        runCatching {
            dirty.forEach { tab ->
                val content = if (settingsStore.current.trimOnSave) {
                    tab.text.lineSequence().joinToString("\n") { it.trimEnd() }
                } else tab.text
                val target = File(snapshot.repoPath, tab.path)
                target.parentFile?.mkdirs()
                target.writeText(content)
                runCatching { engine.writeFile(snapshot.repoPath, tab.path, content) }
            }
            _state.update { st ->
                st.copy(tabs = st.tabs.map { tab ->
                    dirty.firstOrNull { it.path == tab.path }?.let { tab.copy(original = it.text) } ?: tab
                })
            }
            if (!silent) showMessage("已保存 ${dirty.size} 个文件")
        }.onFailure { e ->
            _state.update { it.copy(error = e.message ?: "自动保存失败") }
        }
    }

    fun closeTab(path: String) {
        _state.update { s ->
            val remaining = s.tabs.filterNot { it.path == path }
            s.copy(
                tabs = remaining,
                activePath = if (s.activePath == path) remaining.lastOrNull()?.path else s.activePath
            )
        }
    }

    fun selectTab(path: String) {
        _state.update { it.copy(activePath = path) }
    }

    fun loadFileHistory(path: String) {
        viewModelScope.launch {
            val history = withContext(Dispatchers.IO) {
                runCatching { engine.fileHistory(repo(), path) }.getOrDefault(emptyList())
            }
            _state.update { it.copy(fileHistory = history) }
        }
    }

    // ------------------------------------------------------------------
    // 快照
    // ------------------------------------------------------------------

    fun createSnapshot(label: String) {
        val path = _state.value.repoPath
        if (path.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(loading = true, busyLabel = "正在打包快照…") }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    snapshotStore.create(
                        File(path),
                        label,
                        commitCount = engine.commitCount(path),
                        branch = _state.value.branch,
                        headSha = engine.headSha(path)
                    )
                }
            }
            result.onSuccess { meta ->
                val cfg = settingsStore.current
                snapshotStore.prune(cfg.backupRetention, keepDays = cfg.backupKeepDays)
                _state.update {
                    it.copy(loading = false, busyLabel = null, snapshots = snapshotStore.list())
                }
                showMessage("快照已保存（${meta.fileCount} 个文件）")
            }.onFailure { e ->
                _state.update {
                    it.copy(loading = false, busyLabel = null, error = e.message ?: "备份失败")
                }
            }
        }
    }

    private fun autoSnapshot(label: String) {
        val path = _state.value.repoPath
        if (path.isEmpty()) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching {
                    snapshotStore.create(
                        File(path), label,
                        commitCount = engine.commitCount(path),
                        branch = _state.value.branch,
                        headSha = engine.headSha(path)
                    )
                    val cfg = settingsStore.current
                    snapshotStore.prune(cfg.backupRetention, keepDays = cfg.backupKeepDays)
                }
            }
            refreshSnapshots()
        }
    }

    fun restoreSnapshot(meta: SnapshotMeta) {
        val path = _state.value.repoPath
        if (path.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(loading = true, busyLabel = "正在恢复快照…") }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    snapshotStore.create(
                        File(path), "恢复前自动备份",
                        note = "恢复 ${meta.label} 之前的现场",
                        commitCount = engine.commitCount(path),
                        branch = _state.value.branch,
                        headSha = engine.headSha(path)
                    )
                    snapshotStore.restore(meta, File(path))
                }
            }
            result.onSuccess {
                _state.update { it.copy(loading = false, busyLabel = null, tabs = emptyList(), activePath = null) }
                refresh()
                showMessage("已恢复到「${meta.label}」")
            }.onFailure { e ->
                _state.update {
                    it.copy(loading = false, busyLabel = null, error = e.message ?: "恢复失败")
                }
            }
        }
    }

    /** 打开仓库时的兜底备份：有提交、且距上次备份超过 6 小时才做，避免刷屏 */
    private fun maybeAutoSnapshot(path: String, branch: String, count: Int) {
        if (count == 0) return
        val last = snapshotStore.list().firstOrNull()?.createdAt ?: 0L
        if (System.currentTimeMillis() - last < 6 * 3600 * 1000L) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching {
                    snapshotStore.create(File(path), "打开仓库时自动备份", commitCount = count, branch = branch)
                    snapshotStore.prune(settingsStore.current.backupRetention)
                }
            }
            _state.update { it.copy(snapshots = snapshotStore.list()) }
        }
    }

    fun verifyAllSnapshots() {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                val all = snapshotStore.list()
                val broken = all.count { !snapshotStore.verify(it) }
                all.size to broken
            }
            val (total, broken) = result
            showMessage(
                if (total == 0) "还没有快照"
                else if (broken == 0) "$total 个快照全部校验通过"
                else "$total 个快照中有 $broken 个损坏"
            )
        }
    }

    fun deleteSnapshot(meta: SnapshotMeta) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { snapshotStore.delete(meta.id) }
            refreshSnapshots()
        }
    }

    fun exportSnapshot(uri: Uri) {
        val latest = _state.value.snapshots.firstOrNull()
            ?: return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = getApplication<Application>().contentResolver
                    val input = File(getApplication<Application>().filesDir, "snapshots/${latest.id}.zip")
                    resolver.openOutputStream(uri)?.use { out ->
                        input.inputStream().use { it.copyTo(out) }
                    } ?: throw GitException("无法写入目标文件")
                }
            }
            result.onSuccess { showMessage("已导出 ${latest.label}") }
                .onFailure { _state.update { s -> s.copy(error = it.message ?: "导出失败") } }
        }
    }

    fun importSnapshot(uri: Uri) {
        val path = _state.value.repoPath
        if (path.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(loading = true, busyLabel = "正在导入备份…") }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val cache = File(getApplication<Application>().cacheDir, "import-${System.currentTimeMillis()}.zip")
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
                        cache.outputStream().use { output -> input.copyTo(output) }
                    } ?: throw GitException("无法读取所选文件")
                    snapshotStore.importZip(cache, File(path))
                }
            }
            result.onSuccess {
                _state.update { it.copy(loading = false, busyLabel = null) }
                refreshSnapshots()
                showMessage("备份已导入")
            }.onFailure { e ->
                _state.update {
                    it.copy(loading = false, busyLabel = null, error = e.message ?: "导入失败")
                }
            }
        }
    }


    // ------------------------------------------------------------------
    // 备份增强
    // ------------------------------------------------------------------

    private fun refreshSnapshots() {
        val stats = snapshotStore.stats()
        _state.update {
            it.copy(
                snapshots = snapshotStore.list(),
                snapshotBytes = stats.totalBytes,
                snapshotLatest = stats.latestAt
            )
        }
    }

    /**
     * 自动备份：每 60 秒醒一次，满足「开关开启 + 距上次到间隔 + 内容确实变了」才落盘，
     * 避免空转把磁盘塞满。
     */
    private fun startAutoBackupLoop() {
        viewModelScope.launch {
            while (true) {
                delay(60_000)
                val cfg = settingsStore.current
                if (!cfg.autoBackup) continue
                val snapshot = _state.value
                if (!snapshot.hasRepo) continue
                val interval = cfg.autoBackupMinutes.coerceAtLeast(1) * 60_000L
                if (System.currentTimeMillis() - lastAutoBackupAt < interval) continue
                if (snapshot.changes.isEmpty() && snapshot.commitCount == lastAutoCommitCount) continue

                lastAutoBackupAt = System.currentTimeMillis()
                lastAutoCommitCount = snapshot.commitCount
                withContext(Dispatchers.IO) {
                    runCatching {
                        snapshotStore.create(
                            File(snapshot.repoPath),
                            "自动备份",
                            note = "间隔 ${cfg.autoBackupMinutes} 分钟",
                            commitCount = snapshot.commitCount,
                            branch = snapshot.branch,
                            headSha = engine.headSha(snapshot.repoPath)
                        )
                        snapshotStore.prune(
                            cfg.backupRetention,
                            keepDays = cfg.backupKeepDays
                        )
                    }
                }
                refreshSnapshots()
            }
        }
    }

    fun verifySnapshot(meta: SnapshotMeta) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { snapshotStore.verify(meta) }
            showMessage(if (ok) "「${meta.label}」完整性正常" else "「${meta.label}」校验失败，文件可能已损坏")
        }
    }

    fun exportAllSnapshots(uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val cache = File(getApplication<Application>().cacheDir, "all-snapshots.zip")
                    snapshotStore.exportAll(cache)
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                        cache.inputStream().use { it.copyTo(out) }
                    } ?: throw GitException("无法写入目标文件")
                }
            }
            result.onSuccess { showMessage("全部快照已导出") }
                .onFailure { _state.update { s -> s.copy(error = it.message ?: "导出失败") } }
        }
    }

    // ------------------------------------------------------------------
    // AI
    // ------------------------------------------------------------------

    fun setCommitDraft(text: String) {
        _state.update { it.copy(commitDraft = text) }
    }

    /** 变更页的「AI 写提交信息」：只读暂存区，不替用户提交 */
    fun aiGenerateCommitMessage() {
        val snapshot = _state.value
        if (!snapshot.hasRepo) return
        viewModelScope.launch {
            _state.update { it.copy(aiBusy = true) }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val staged = snapshot.changes.filter { it.isStaged }
                    val target = if (staged.isNotEmpty()) staged else snapshot.changes
                    val diff = target.take(6).joinToString("\n") { change ->
                        runCatching { engine.diff(snapshot.repoPath, change.path, change.isStaged) }
                            .getOrDefault("")
                    }
                    ai.commitMessage(
                        settingsStore.current.ai,
                        diff,
                        target.map { it.path },
                        snapshot.branch
                    )
                }
            }
            result.onSuccess { text ->
                _state.update {
                    it.copy(aiBusy = false, commitDraft = text, message = "提交信息已生成，可继续修改")
                }
            }.onFailure { e ->
                _state.update { it.copy(aiBusy = false, error = e.message ?: "生成失败") }
            }
        }
    }

    /**
     * 项目级改造：读整仓 → 让模型出文件级计划 → 解析成可确认的操作。
     * 每一步都往 aiOpLog 里写一行，界面上能看着它一步步走完。
     */
    fun aiRefactor(instruction: String) {
        val snapshot = _state.value
        if (!snapshot.hasRepo) {
            _state.update { it.copy(error = "先打开一个仓库") }
            return
        }
        if (snapshot.aiOpsBusy) aiJob?.cancel()
        aiJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    aiOpsBusy = true,
                    aiOps = emptyList(),
                    aiOpSummary = "",
                    aiOpLog = listOf("① 扫描仓库文件…")
                )
            }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val pack = ProjectContext.pack(
                        File(snapshot.repoPath),
                        instruction.ifBlank { "整体优化" },
                        budget = 90_000
                    )
                    _state.update {
                        it.copy(
                            aiOpLog = it.aiOpLog +
                                "② 已读入 ${pack.fileCount} 个文件 / ${pack.chars} 字符"
                        )
                    }
                    _state.update { it.copy(aiOpLog = it.aiOpLog + "③ 请求模型生成改造方案…") }
                    val raw = ai.refactor(
                        settingsStore.current.ai,
                        pack.text,
                        instruction,
                        pack.fileCount
                    )
                    val ops = PatchParser.parse(raw)
                    Triple(raw, ops, pack.fileCount)
                }
            }
            result.onSuccess { (raw, ops, files) ->
                val head = raw.substringBefore("```file:").trim().take(600)
                _state.update {
                    it.copy(
                        aiOpsBusy = false,
                        aiOps = ops,
                        aiOpSummary = head.ifBlank { "模型给了一份改造方案，共 ${ops.size} 个文件" },
                        aiOpLog = it.aiOpLog +
                            "④ 解析出 ${ops.size} 个文件改动（基于 $files 个文件）"
                    )
                }
                if (ops.isNotEmpty()) refreshOpPreview(ops)
                if (ops.isEmpty()) {
                    _state.update {
                        it.copy(
                            aiOpLog = it.aiOpLog +
                                "⚠ 没解析到文件块，模型可能没按格式输出，可重试或换模型"
                        )
                    }
                }
            }.onFailure { e ->
                _state.update {
                    it.copy(
                        aiOpsBusy = false,
                        aiOpLog = it.aiOpLog + "✗ 失败：${e.message ?: "未知错误"}"
                    )
                }
            }
        }
    }

    /** 把计划写进工作区：新增会建目录，删除直接删文件 */
    /** 计算写入前的预览：读旧文件、算出增删行，供界面确认 */
    fun refreshOpPreview(ops: List<FileOp> = _state.value.aiOps) {
        if (ops.isEmpty() || !_state.value.hasRepo) return
        viewModelScope.launch {
            val previews = withContext(Dispatchers.IO) {
                val root = File(_state.value.repoPath)
                ops.map { op ->
                    val target = File(root, op.path)
                    val before = runCatching {
                        if (target.isFile && target.length() < 400_000) target.readText() else ""
                    }.getOrDefault("")
                    val change = com.gitstudio.editor.core.LineDiff.diff(before, op.content)
                    OpPreview(
                        path = op.path,
                        action = op.action,
                        added = if (op.isDelete) 0 else change.added,
                        removed = if (op.isDelete) before.lines().size else change.removed,
                        isNew = before.isBlank(),
                        sample = change.lines
                    )
                }
            }
            _state.update { it.copy(aiOpPreview = previews) }
        }
    }

    fun applyAiOps(ops: List<FileOp> = _state.value.aiOps) {
        val snapshot = _state.value
        if (ops.isEmpty() || !snapshot.hasRepo) return
        viewModelScope.launch {
            _state.update { it.copy(aiOpsBusy = true) }
            val done = withContext(Dispatchers.IO) {
                val root = File(snapshot.repoPath)
                var ok = 0
                var fail = 0
                val buffered = mutableListOf<String>()
                var sinceFlush = 0
                fun flushLogs(force: Boolean = false) {
                    if (buffered.isEmpty()) return
                    if (!force && sinceFlush < 5) return
                    val lines = buffered.toList()
                    buffered.clear()
                    sinceFlush = 0
                    _state.update { it.copy(aiOpLog = it.aiOpLog + lines) }
                }
                ops.forEach { op ->
                    runCatching {
                        val target = File(root, op.path)
                        when (op.action) {
                            OpAction.DELETE -> {
                                if (target.exists() && !target.delete()) throw IllegalStateException("删不掉")
                            }
                            else -> {
                                target.parentFile?.mkdirs()
                                // 先保证磁盘上真的有这个文件（空内容也写），再让 native 侧同步
                                target.writeText(op.content)
                                runCatching { engine.writeFile(snapshot.repoPath, op.path, op.content) }
                            }
                        }
                        ok++
                        buffered += "✓ ${op.action.label} ${op.path}（${op.lineCount} 行）"
                        sinceFlush++
                        flushLogs()
                    }.onFailure { e ->
                        fail++
                        buffered += "✗ ${op.path}：${e.message ?: "写入失败"}"
                        sinceFlush++
                        flushLogs()
                    }
                }
                flushLogs(force = true)
                ok to fail
            }
            val touched = ops.take(6).joinToString("、") { it.path.substringAfterLast('/') }
            _state.update {
                it.copy(
                    aiOpsBusy = false,
                    aiOps = if (done.second == 0) emptyList() else it.aiOps,
                    aiOpLog = it.aiOpLog + "⑤ 完成：成功 ${done.first} 个，失败 ${done.second} 个",
                    aiMessages = it.aiMessages + AiBubble(
                        "assistant",
                        if (done.second == 0)
                            "已写入 ${done.first} 个文件：$touched。\n改动都在工作区里，去「更改」页可以逐个看差异、再提交。"
                        else "有 ${done.second} 个文件没写成，看上面的执行日志。",
                        "写入"
                    ),
                    message = if (done.second == 0) "已应用 ${done.first} 个文件改动，去「更改」页检查" else "有 ${done.second} 个文件写入失败"
                )
            }
            refresh()
        }
    }

    fun clearAiOps() {
        _state.update { it.copy(aiOps = emptyList(), aiOpSummary = "", aiOpLog = emptyList()) }
    }

    fun aiQuick(action: AiAction, instruction: String = "") {
        val snapshot = _state.value
        if (_state.value.aiBusy) aiJob?.cancel()
        if (!snapshot.hasRepo && action != AiAction.README) {
            _state.update { it.copy(aiMessages = it.aiMessages + AiBubble("assistant", "先打开一个仓库，我才有代码可看。")) }
            return
        }
        aiJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    aiBusy = true,
                    aiStages = emptyList(),
                    aiOps = emptyList(),
                    aiOpLog = emptyList(),
                    aiOpSummary = "",
                    aiMessages = it.aiMessages + AiBubble("user", action.title, action.title)
                )
            }
            var workspaceNote = ""
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val cfg = settingsStore.current.ai
                    when (action) {
                        AiAction.COMMIT -> {
                            val staged = snapshot.changes.filter { it.isStaged }
                            val target = if (staged.isNotEmpty()) staged else snapshot.changes
                            val diff = target.take(6).joinToString("\n") { change ->
                                runCatching { engine.diff(snapshot.repoPath, change.path, change.isStaged) }
                                    .getOrDefault("")
                            }
                            ai.commitMessage(cfg, diff, target.map { it.path }, snapshot.branch)
                        }
                        AiAction.EXPLAIN -> {
                            val tab = snapshot.tabs.firstOrNull { it.path == snapshot.activePath }
                            if (tab == null) "还没有打开文件。去「编辑」页点开一个文件，我再解释。"
                            else {
                                val lang = com.gitstudio.editor.editor.LanguageRegistry
                                    .displayName(tab.path)
                                ai.explain(cfg, tab.text, tab.path, lang)
                            }
                        }
                        AiAction.REVIEW -> {
                            val staged = snapshot.changes.filter { it.isStaged }
                            val target = if (staged.isNotEmpty()) staged else snapshot.changes
                            val diff = target.take(8).joinToString("\n") { change ->
                                runCatching { engine.diff(snapshot.repoPath, change.path, change.isStaged) }
                                    .getOrDefault("")
                            }
                            ai.review(cfg, diff, target.map { it.path })
                        }
                        AiAction.README -> {
                            val files = snapshot.files.map { it.path }
                            ai.readme(cfg, snapshot.repoName.ifBlank { "my-project" }, files)
                        }
                        AiAction.PROJECT -> {
                            val root = File(snapshot.repoPath)
                            val pack = com.gitstudio.editor.core.ProjectContext.pack(
                                root,
                                "项目结构、模块职责、问题",
                                budget = 52_000
                            )
                            _state.update {
                                it.copy(
                                    aiStages = listOf(
                                        "扫描仓库文件…",
                                        "已读入 ${pack.fileCount} 个文件 / ${pack.chars} 字符"
                                    )
                                )
                            }
                            ai.project(
                                cfg,
                                buildProjectBrief(snapshot) + "\n\n仓库内容：\n" + pack.text
                            )
                        }
                        AiAction.REFACTOR -> "「改项目」走文件级计划流程，从助手页的「改项目」进入。"
                        AiAction.WORKSPACE -> {
                            workspaceNote = "已按需读取仓库文件"
                            ai.agent(cfg, File(snapshot.repoPath), instruction)
                        }
                        AiAction.MODIFY -> {
                            val tab = snapshot.tabs.firstOrNull { it.path == snapshot.activePath }
                            if (tab == null) "还没有打开文件。去「编辑」页点开一个文件，我再改。"
                            else {
                                val lang = com.gitstudio.editor.editor.LanguageRegistry
                                    .displayName(tab.path)
                                ai.modify(cfg, tab.text, tab.path, lang, instruction)
                            }
                        }
                    }
                }
            }
            result.onSuccess { raw ->
                val path = _state.value.activePath.orEmpty()
                val block = if (action == AiAction.MODIFY && path.isNotBlank()) extractCode(raw) else null
                val text: String = if (block != null) {
                    "已按当前文件重写，共 ${block.lines().size} 行。确认没问题就点下面「写回文件」。"
                } else if (action == AiAction.WORKSPACE) {
                    "$raw\n\n—— $workspaceNote"
                } else raw.orEmpty()
                _state.update {
                    val extra = if (action == AiAction.COMMIT && text.isNotBlank())
                        it.copy(commitDraft = text) else it
                    extra.copy(
                        aiBusy = false,
                        aiMessages = it.aiMessages + AiBubble("assistant", text, action.title),
                        aiPatchPath = if (block != null) path else it.aiPatchPath,
                        aiPatch = block ?: it.aiPatch
                    )
                }
                persistSessions()
            }.onFailure { e ->
                _state.update {
                    it.copy(
                        aiBusy = false,
                        aiMessages = it.aiMessages +
                            AiBubble("assistant", "这次没接通：${e.message ?: "未知错误"}", action.title)
                    )
                }
                persistSessions()
            }
        }
    }

    fun resumeAiPending() {
        val pending = _state.value.aiPending ?: return
        discardAiPending()
        aiSend(pending.prompt)
    }

    fun discardAiPending() {
        settingsStore.clearAiPending()
        _state.update { it.copy(aiPending = null) }
    }

    /** 把终端最近输出丢给助手，让它判断问题 */
    fun aiDiagnose() {
        val tail = _state.value.termLines.takeLast(80).joinToString("\n") { it.text }
        if (tail.isBlank()) {
            showMessage("终端还没有输出，先跑一条 diagnose")
            return
        }
        aiSend(
            "这是我 GitStudio 内置终端的真实输出（git / gh 都走 App 自己的实现）：\n" +
                "-----\n" + tail + "\n-----\n" +
                "请判断：1) 问题出在哪一层；2) 下一步我该敲什么命令；3) 如果是我代码里的 bug，指出大概位置。"
        )
    }

    fun aiSend(input: String) {
        val text = input.trim()
        if (text.isEmpty()) return
        val history = _state.value.aiMessages
        if (_state.value.aiBusy) aiJob?.cancel()
        aiJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    aiBusy = true,
                    aiLastPrompt = text,
                    aiStages = emptyList(),
                    aiPending = null,
                    aiOps = emptyList(),
                    aiOpLog = emptyList(),
                    aiOpSummary = "",
                    aiMessages = it.aiMessages + AiBubble("user", text)
                )
            }
            settingsStore.saveAiPending(text, emptyList())
            val stageSink: (String) -> Unit = { stage ->
                val nextStages = (_state.value.aiStages + stage).distinct()
                _state.update {
                    it.copy(
                        aiStage = stage,
                        aiStages = nextStages
                    )
                }
                // 每步都落盘，进程被杀也能恢复
                settingsStore.saveAiPending(text, nextStages)
            }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val cfg = settingsStore.current.ai
                    if (settingsStore.current.aiReadProject && _state.value.hasRepo) {
                        ai.agent(
                            cfg = cfg,
                            root = File(_state.value.repoPath),
                            question = text,
                            history = history,
                            onStage = stageSink,
                            fullRead = settingsStore.current.aiFullRead
                        )
                    } else {
                        stageSink("未开启「读项目」，只按当前上下文回答")
                        ai.chat(cfg, history, text)
                    }
                }
            }
            result.onSuccess { reply ->
                settingsStore.clearAiPending()
                val parsed = com.gitstudio.editor.core.PatchParser.parse(reply)
                val guessed = if (parsed.isEmpty()) {
                    com.gitstudio.editor.core.PatchParser.guessTarget(
                        reply,
                        _state.value.files.map { it.path }
                    )
                } else null
                val ops = parsed.ifEmpty { listOfNotNull(guessed) }
                _state.update {
                    it.copy(
                        aiBusy = false,
                        aiStage = "",
                        aiPending = null,
                        aiMessages = it.aiMessages + AiBubble("assistant", reply),
                        aiOps = if (ops.isNotEmpty()) ops else it.aiOps,
                        aiOpSummary = when {
                            parsed.isNotEmpty() -> "模型给出 ${ops.size} 个文件操作，确认后一次写入"
                            guessed != null -> "回复里点名了 ${guessed.path}，已按代码块准备改写，确认后写入"
                            else -> it.aiOpSummary
                        },
                        aiStages = if (ops.isNotEmpty())
                            it.aiStages + "解析到 ${ops.size} 个文件操作" else it.aiStages
                    )
                }
                if (ops.isNotEmpty()) refreshOpPreview(ops)
                persistSessions()
            }.onFailure { e ->
                val stages = _state.value.aiStages
                settingsStore.saveAiPending(text, stages)
                _state.update {
                    it.copy(
                        aiBusy = false,
                        aiPending = com.gitstudio.editor.data.AiPending(text, stages),
                        aiMessages = it.aiMessages +
                            AiBubble("assistant", "这次没接通：${e.message ?: "未知错误"}", "中断")
                    )
                }
                persistSessions()
            }
        }
    }

    /** 拼一份给模型看的仓库画像：结构、提交、改动、依赖清单 */
    private fun buildProjectBrief(s: UiState): String {
        val sb = StringBuilder()
        sb.append("仓库：").append(s.repoName).append("（分支 ").append(s.branch)
            .append("，提交 ").append(s.commitCount).append(" 次）\n")

        val paths = s.files.map { it.path }
        sb.append("文件数：").append(paths.size).append("\n")
        sb.append("顶层结构：").append(
            paths.map { it.substringAfterLast('/', "") }
                .map { p -> p.substringBefore('/') }
                .filter { it.isNotEmpty() }
                .distinct().take(40).joinToString(", ")
        ).append("\n")

        val important = paths.filter {
            it.endsWith(".gradle.kts") || it.endsWith("build.gradle") || it.endsWith("AndroidManifest.xml") ||
                it.endsWith("package.json") || it.endsWith("pubspec.yaml") || it.endsWith("Cargo.toml") ||
                it.endsWith("requirements.txt") || it.endsWith("CMakeLists.txt") || it.endsWith("README.md")
        }.take(20)
        if (important.isNotEmpty()) sb.append("关键文件：").append(important.joinToString(", ")).append("\n")

        val dirs = paths.mapNotNull { it.substringBefore('/', "").ifBlank { null } }
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(12)
        if (dirs.isNotEmpty()) {
            sb.append("目录分布：").append(dirs.joinToString(", ") { "${it.key}(${it.value})" }).append("\n")
        }

        if (s.commits.isNotEmpty()) {
            sb.append("最近提交：\n")
            s.commits.take(10).forEach { c ->
                sb.append("- ").append(c.summary.lineSequence().first().take(70)).append("\n")
            }
        }

        if (s.changes.isNotEmpty()) {
            sb.append("未提交改动：").append(s.changes.size).append(" 个文件\n")
            s.changes.take(20).forEach { c -> sb.append("- ").append(c.worktree).append(" ").append(c.path).append("\n") }
        }

        val todos = s.todoHits.size
        if (todos > 0) sb.append("待办标记：").append(todos).append(" 处\n")
        return sb.toString()
    }

    /** 从模型回复里抽出第一个围栏代码块。 */
    private fun extractCode(raw: String): String? {
        val m = Regex("```[^\\n]*\\n([\\s\\S]*?)```").find(raw) ?: return null
        val body = m.groupValues[1].trimEnd()
        return body.ifBlank { null }
    }

    /** 把助手生成的整份文件写回磁盘，并同步已打开的标签。 */
    fun applyAiPatch() {
        val state = _state.value
        val path = state.aiPatchPath
        val content = state.aiPatch
        if (path.isBlank() || content.isBlank()) return
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { engine.writeFile(state.repoPath, path, content) }.isSuccess
            }
            _state.update {
                if (!ok) it.copy(error = "写回失败，检查文件权限")
                else it.copy(
                    aiPatch = "",
                    aiPatchPath = "",
                    tabs = it.tabs.map { t -> if (t.path == path) t.copy(text = content, original = content) else t }
                )
            }
            if (ok) refresh()
        }
    }

    fun discardAiPatch() {
        _state.update { it.copy(aiPatch = "", aiPatchPath = "") }
    }

    /** 新建一段对话并切过去 */
    fun newAiSession() {
        val id = java.util.UUID.randomUUID().toString()
        _state.update {
            it.copy(
                aiActiveSession = id,
                aiMessages = emptyList(),
                aiLastPrompt = null,
                aiSessions = listOf(AiSession(id, "新对话", System.currentTimeMillis(), emptyList())) + it.aiSessions
            )
        }
        persistSessions()
    }

    /** 切到已有对话 */
    fun openAiSession(id: String) {
        val session = _state.value.aiSessions.firstOrNull { it.id == id } ?: return
        aiJob?.cancel()
        _state.update {
            it.copy(
                aiActiveSession = id,
                aiMessages = session.messages,
                aiBusy = false,
                aiLastPrompt = null,
                aiPatch = "",
                aiPatchPath = ""
            )
        }
    }

    fun deleteAiSession(id: String) {
        _state.update { state ->
            val rest = state.aiSessions.filter { it.id != id }
            val nextActive = if (state.aiActiveSession == id) rest.firstOrNull()?.id.orEmpty() else state.aiActiveSession
            state.copy(
                aiSessions = rest,
                aiActiveSession = nextActive,
                aiMessages = rest.firstOrNull { it.id == nextActive }?.messages ?: emptyList()
            )
        }
        persistSessions()
    }

    fun renameAiSession(id: String, title: String) {
        val clean = title.trim().take(24)
        if (clean.isEmpty()) return
        _state.update { state ->
            state.copy(aiSessions = state.aiSessions.map { if (it.id == id) it.copy(title = clean) else it })
        }
        persistSessions()
    }

    /** 把当前消息写回会话列表并落盘，任何改动后调用 */
    private fun persistSessions() {
        val s = _state.value
        val id = s.aiActiveSession.ifBlank { return }
        val title = s.aiMessages.firstOrNull { it.role == "user" }?.text
            ?.replace("\n", " ")?.take(20)?.ifBlank { null }
            ?: "新对话"
        val sessions = s.aiSessions.map { session ->
            if (session.id == id) session.copy(title = if (session.messages.isEmpty()) title else session.title,
                messages = s.aiMessages, updatedAt = System.currentTimeMillis())
            else session
        }
        _state.update { it.copy(aiSessions = sessions) }
        viewModelScope.launch(Dispatchers.IO) { aiSessionStore.save(sessions) }
    }

    fun aiClear() {
        _state.update { it.copy(aiMessages = emptyList(), aiLastPrompt = null) }
    }

    /**
     * 重试上一次提问：不重复插入用户气泡，只把失败的那条助手消息替换掉。
     * 网络刚恢复时比重新打字快。
     */
    fun aiRetry() {
        val prompt = _state.value.aiLastPrompt ?: return
        if (_state.value.aiBusy) return
        val trimmed = _state.value.aiMessages.let { list ->
            if (list.isNotEmpty()) {
                val tail = list.last()
                if (tail.role == "assistant" && tail.text.startsWith("这次没接通")) list.dropLast(1) else list
            } else list
        }
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            _state.update { it.copy(aiBusy = true, aiMessages = trimmed) }
            val result = withContext(Dispatchers.IO) {
                runCatching { ai.chat(settingsStore.current.ai, trimmed, prompt) }
            }
            result.onSuccess { reply ->
                _state.update {
                    it.copy(aiBusy = false, aiMessages = it.aiMessages + AiBubble("assistant", reply))
                }
                persistSessions()
            }.onFailure { e ->
                _state.update {
                    it.copy(
                        aiBusy = false,
                        aiMessages = it.aiMessages +
                            AiBubble("assistant", "这次没接通：${e.message ?: "未知错误"}")
                    )
                }
                persistSessions()
            }
        }
    }

    /** 设置页的「测试 AI」 */
    fun testAi() {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { ai.test(settingsStore.current.ai) }
            }
            result.onSuccess { showMessage("连接正常：${it.take(20)}") }
                .onFailure { _state.update { s -> s.copy(error = it.message ?: "连接失败") } }
        }
    }

    // ------------------------------------------------------------------
    // 设置
    // ------------------------------------------------------------------

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        settingsStore.update(transform)
    }

    fun saveRemote(remote: RemoteConfig) {
        settingsStore.update { it.copy(remote = remote) }
        showMessage("远端配置已保存")
    }

    fun removeRecent(path: String) {
        workspaceStore.remove(path)
        _state.update { it.copy(recents = workspaceStore.list()) }
    }

    fun exportAppData(uri: Uri) {
        viewModelScope.launch {
            val json = withContext(Dispatchers.IO) {
                runCatching {
                    val text = DataMigrator.exportJson(settingsStore.current, workspaceStore.list())
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) }
                    text.length
                }
            }
            json.onSuccess { showMessage("配置已导出（$it 字节，含远端与助手凭据）") }
                .onFailure { _state.update { s -> s.copy(error = it.message ?: "导出失败") } }
        }
    }

    fun importAppData(uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val text = getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
                        ?: throw IllegalStateException("读不到所选文件")
                    DataMigrator.importJson(text)
                }
            }
            result.onSuccess { (settings, workspaces) ->
                settings?.let { imported -> settingsStore.update { imported } }
                if (workspaces.isNotEmpty()) workspaceStore.replaceAll(workspaces)
                _state.update { it.copy(recents = workspaceStore.list()) }
                showMessage(
                    if (settings == null) "没有识别到配置，已跳过"
                    else "已导入配置${if (workspaces.isEmpty()) "" else "与 ${workspaces.size} 个仓库记录"}"
                )
            }.onFailure { _state.update { s -> s.copy(error = it.message ?: "导入失败") } }
        }
    }

    fun togglePin(path: String) {
        val pinned = workspaceStore.togglePin(path)
        _state.update { it.copy(recents = workspaceStore.list()) }
        showMessage(if (pinned) "已置顶 ${File(path).name}" else "已取消置顶")
    }

    // ------------------------------------------------------------------
    // 项目内搜索
    // ------------------------------------------------------------------

    fun searchRepo(query: String, onResult: (List<SearchHit>) -> Unit) {
        val q = query.trim()
        val root = repo()
        if (root.isEmpty() || q.length < 1) {
            onResult(emptyList())
            return
        }
        viewModelScope.launch {
            val hits = withContext(Dispatchers.IO) {
                val base = File(root)
                val out = mutableListOf<SearchHit>()
                runCatching {
                    base.walkTopDown()
                        .onEnter { it.name != ".git" && it.name != "build" && it.name != ".gradle" && it.name != "node_modules" }
                        .filter { it.isFile && it.length() in 1..(512 * 1024) }
                        .take(3000)
                        .forEach { file ->
                            if (out.size >= 80) return@forEach
                            val rel = file.relativeTo(base).path
                            if (rel.contains(q, ignoreCase = true)) {
                                out += SearchHit(rel, 0, rel)
                                return@forEach
                            }
                            runCatching {
                                file.useLines { lines ->
                                    var no = 0
                                    for (line in lines) {
                                        no++
                                        if (line.contains(q, ignoreCase = true)) {
                                            out += SearchHit(rel, no, line.trim().take(140))
                                            if (out.size >= 80) return@useLines
                                        }
                                    }
                                }
                            }
                        }
                }
                out.sortedWith(compareBy({ it.line != 0 }, { it.path }))
            }
            onResult(hits)
        }
    }

    // ------------------------------------------------------------------
    // 忽略规则与批量还原
    // ------------------------------------------------------------------

    fun appendIgnore(preset: String) {
        if (repo().isEmpty()) {
            showMessage("先打开一个仓库")
            return
        }
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val body = IgnorePresets.body(preset)
                if (body.isNotBlank()) {
                    val file = File(repo(), ".gitignore")
                    val existing = if (file.exists()) file.readText() else ""
                    file.writeText(
                        buildString {
                            append(existing.trimEnd())
                            if (existing.isNotBlank()) append("\n\n")
                            append("# ").append(preset).append('\n')
                            append(body.trimEnd()).append('\n')
                        }
                    )
                }
            }
            showMessage("已写入「$preset」忽略规则")
            refresh()
        }
    }

    /** 读取 .gitignore 现有行（保留注释与空行，方便用户直接看） */
    fun readIgnoreLines(): List<String> {
        if (repo().isEmpty()) return emptyList()
        return runCatching {
            val file = File(repo(), ".gitignore")
            if (file.exists()) file.readLines() else emptyList()
        }.getOrDefault(emptyList())
    }

    /** 整体覆盖写入 .gitignore，写完立即重新扫描更改 */
    fun saveIgnoreLines(lines: List<String>) {
        if (repo().isEmpty()) return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val file = File(repo(), ".gitignore")
                    val text = lines.joinToString("\n").trimEnd()
                    if (text.isEmpty()) file.delete() else file.writeText(text + "\n")
                }
            }
            result.onSuccess {
                showMessage("拦截规则已保存")
                refresh()
            }.onFailure { e ->
                _state.update { it.copy(error = "保存失败：${e.message}") }
            }
        }
    }

    fun discardAll() {
        if (repo().isEmpty()) return
        viewModelScope.launch {
            val paths = _state.value.changes.filter { !it.isStaged }.map { it.path }
            if (paths.isEmpty()) {
                showMessage("没有未暂存的改动")
                return@launch
            }
            val result = withContext(Dispatchers.IO) {
                runCatching { paths.forEach { engine.discard(repo(), it) } }
            }
            result.onSuccess {
                showMessage("已还原 ${paths.size} 个文件")
                refresh()
            }.onFailure { e ->
                _state.update { it.copy(error = e.message ?: "还原失败") }
            }
        }
    }

    // ------------------------------------------------------------------
    // 工具
    // ------------------------------------------------------------------

    private fun stamp(): String =
        java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.US).format(java.util.Date())

    private fun repo(): String = _state.value.repoPath

    private fun simpleAction(success: String, block: () -> Unit) {
        if (repo().isEmpty()) return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { block() } }
            result.onSuccess {
                showMessage(success)
                refresh()
            }.onFailure { e ->
                _state.update { it.copy(error = e.message ?: "操作失败") }
            }
        }
    }

    fun showMessage(text: String) {
        _state.update { it.copy(message = text) }
    }

    fun consumeMessage() {
        _state.update { it.copy(message = null) }
    }

    fun consumeError() {
        _state.update { it.copy(error = null) }
    }

    private fun diffKey(path: String, staged: Boolean) = "$path|$staged"

    private data class Loaded(
        val path: String,
        val changes: List<FileChange>,
        val commits: List<CommitInfo>,
        val branches: List<BranchInfo>,
        val branch: String,
        val files: List<FileNode>,
        val count: Int,
        val head: String
    )
}