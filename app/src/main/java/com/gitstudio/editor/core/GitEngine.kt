package com.gitstudio.editor.core

import android.content.Context
import com.gitstudio.editor.data.BranchInfo
import com.gitstudio.editor.data.CommitInfo
import com.gitstudio.editor.data.FetchResult
import com.gitstudio.editor.data.FileChange
import com.gitstudio.editor.data.FileNode
import com.gitstudio.editor.data.GitException
import com.gitstudio.editor.data.RemoteConfig
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Git 业务层。本地操作全部走 C 内核，网络部分只负责 HTTP/TLS 与字节流搬运。
 */
class GitEngine(context: Context) {

    private val appContext = context.applicationContext

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(180, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    // ------------------------------------------------------------------
    // 本地操作
    // ------------------------------------------------------------------

    fun lastError(): String = NativeGit.lastError().ifEmpty { "未知错误" }

    fun init(path: String): Boolean {
        val dir = File(path)
        if (!dir.exists()) dir.mkdirs()
        return NativeGit.init(path) == 0
    }

    fun isRepository(path: String): Boolean = File(path, ".git/HEAD").exists()

    fun status(repo: String): List<FileChange> {
        val raw = NativeGit.status(repo) ?: return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            if (line.length < 4) return@mapNotNull null
            val staged = line[0]
            val worktree = line[1]
            val path = line.substring(3)
            FileChange(path, staged, worktree)
        }.toList()
    }

    fun log(repo: String, rev: String = "HEAD", limit: Int = 100): List<CommitInfo> {
        val raw = NativeGit.log(repo, rev, limit) ?: return emptyList()
        return raw.lineSequence().filter { it.isNotBlank() }.mapNotNull { line ->
            runCatching {
                val o = JSONObject(line)
                CommitInfo(
                    sha = o.getString("sha"),
                    summary = o.optString("summary"),
                    author = o.optString("author"),
                    email = o.optString("email"),
                    timeSeconds = o.optLong("time")
                )
            }.getOrNull()
        }.toList()
    }

    fun branches(repo: String): List<BranchInfo> {
        val raw = NativeGit.branches(repo) ?: return emptyList()
        return raw.lineSequence().filter { it.isNotBlank() }.mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size < 3) null
            else BranchInfo(parts[0], parts[1], parts[2] == "1")
        }.toList()
    }

    fun currentBranch(repo: String): String =
        branches(repo).firstOrNull { it.isHead }?.name ?: "main"

    fun files(repo: String, subdir: String? = null): List<FileNode> {
        val raw = NativeGit.listFiles(repo, subdir) ?: return emptyList()
        return raw.lineSequence().filter { it.isNotBlank() }.mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size < 3) null
            else FileNode(
                path = parts[1],
                name = parts[1].substringAfterLast('/'),
                size = parts[2].toLongOrNull() ?: 0L
            )
        }.sortedBy { it.path }.toList()
    }

    fun stage(repo: String, path: String) = ensure(NativeGit.stage(repo, path), "暂存失败")
    fun unstage(repo: String, path: String) = ensure(NativeGit.unstage(repo, path), "取消暂存失败")
    fun discard(repo: String, path: String) = ensure(NativeGit.discard(repo, path), "还原文件失败")

    fun commit(repo: String, message: String, author: String, email: String, amend: Boolean = false): String {
        if (message.isBlank()) throw GitException("提交信息不能为空")
        return NativeGit.commit(repo, message.trim(), author, email, amend)
            ?: throw GitException(lastError())
    }

    fun diff(repo: String, path: String, staged: Boolean): String =
        NativeGit.diff(repo, path, staged) ?: ""

    fun readFile(repo: String, path: String, rev: String = "HEAD"): String =
        NativeGit.readFile(repo, rev, path) ?: ""

    /** 编辑器打开：优先读工作区当前内容，没有则回退到 HEAD 版本 */
    fun readWorkingFile(repo: String, path: String): String {
        val file = File(repo, path)
        if (file.exists() && file.isFile) {
            if (file.length() > 2L * 1024 * 1024) throw GitException("文件超过 2MB，暂不支持内置编辑器")
            return runCatching { file.readText() }.getOrElse { "" }
        }
        return readFile(repo, path)
    }

    /**
     * 写文件：先走 Kotlin 的 File API（会自动建父目录），失败再退回 native。
     * 早期只走 native，在 /storage/emulated/0 这种外部存储上会静默失败，
     * 结果就是「建了模板但文件不存在」，接着提交报 nothing to commit。
     */
    fun writeFile(repo: String, path: String, content: String) {
        val file = File(repo, path)
        val ok = runCatching {
            file.parentFile?.mkdirs()
            file.writeText(content)
            file.exists()
        }.getOrDefault(false)
        if (ok) return
        ensure(NativeGit.writeFile(repo, path, content), "保存失败：${file.absolutePath}")
    }

    fun createBranch(repo: String, name: String, from: String? = null) =
        ensure(NativeGit.createBranch(repo, name, from), "创建分支失败")

    fun deleteBranch(repo: String, name: String) =
        ensure(NativeGit.deleteBranch(repo, name), "删除分支失败")

    fun checkout(repo: String, rev: String) =
        ensure(NativeGit.checkout(repo, rev), "切换失败")

    fun createTag(repo: String, name: String, message: String?): String =
        NativeGit.tag(repo, name, message) ?: throw GitException(lastError())

    fun stash(repo: String, message: String?): String =
        NativeGit.stash(repo, message) ?: throw GitException(lastError())

    fun stashPop(repo: String) {
        NativeGit.stashPop(repo) ?: throw GitException(lastError())
    }

    fun commitCount(repo: String): Int = NativeGit.commitCount(repo)

    /** 当前 HEAD 的完整 SHA，空仓库返回空串 */
    fun headSha(repo: String): String =
        runCatching { NativeGit.head(repo)?.trim().orEmpty() }.getOrDefault("")

    fun fileHistory(repo: String, path: String, limit: Int = 50): List<CommitInfo> {
        val raw = NativeGit.fileHistory(repo, path, limit) ?: return emptyList()
        return raw.lineSequence().filter { it.isNotBlank() }.mapNotNull { line ->
            runCatching {
                val o = JSONObject(line)
                CommitInfo(
                    sha = o.getString("sha"),
                    summary = o.optString("summary"),
                    author = o.optString("author"),
                    email = "",
                    timeSeconds = o.optLong("time")
                )
            }.getOrNull()
        }.toList()
    }

    private fun ensure(rc: Int, fallback: String) {
        if (rc != 0) {
            val detail = lastError()
            throw GitException(if (detail.isBlank()) fallback else "$fallback：$detail")
        }
    }

    // ------------------------------------------------------------------
    // 远端：配置化推送 / 拉取 / 克隆
    // ------------------------------------------------------------------

    fun normalizeBaseUrl(input: String): String {
        var url = input.trim()
        if (url.isEmpty()) throw GitException("请先填写仓库地址")
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            url = "https://$url"
        }
        while (url.endsWith("/")) url = url.dropLast(1)
        if (url.endsWith("/info/refs")) url = url.removeSuffix("/info/refs")
        if (!url.endsWith(".git")) url = "$url.git"
        return url
    }

    private fun authHeader(token: String): String =
        if (token.isBlank()) "" else Credentials.basic("x-access-token", token)

    private fun requestBuilder(url: String, token: String): Request.Builder {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", "GitStudio/0.1")
            .header("Accept", "*/*")
        val auth = authHeader(token)
        if (auth.isNotEmpty()) builder.header("Authorization", auth)
        return builder
    }

    /** 读取远端引用广告，返回 "sha<TAB>ref" 文本 */
    /** 只读探测远端分支头，不下载对象，用于「检查更新」。 */
    fun remoteHead(remote: RemoteConfig, branch: String): String? {
        val base = normalizeBaseUrl(remote.url)
        val refs = discover(base, remote.token, "upload-pack")
        return refs.lineSequence()
            .map { it.split('\t') }
            .firstOrNull { it.size == 2 && it[1] == "refs/heads/$branch" }
            ?.get(0)
    }

    /** 拿 info/refs 的原始字节，交给 C 侧解析（推送要对引用做精确比对） */
    private fun discoverRaw(base: String, token: String, service: String): ByteArray {
        val url = "$base/info/refs?service=git-$service"
        client.newCall(requestBuilder(url, token).get().build()).execute().use { resp ->
            if (resp.code == 401) {
                throw GitException("Token 无效或已过期（401）。私有仓库要用有 repo 权限的 Token")
            }
            if (resp.code == 403) {
                throw GitException("Token 没有这个仓库的权限（403），确认勾了 repo")
            }
            if (resp.code == 404) {
                throw GitException("仓库不存在或没有权限（404）。私有仓库必须带有效 Token")
            }
            if (resp.code == 429) {
                throw GitException("请求太频繁被 GitHub 拦下了（429），等一会儿再试")
            }
            if (!resp.isSuccessful) {
                throw GitException("无法访问仓库（HTTP ${resp.code}）：$base")
            }
            return resp.body?.bytes() ?: throw GitException("远端返回为空")
        }
    }

    private fun discover(base: String, token: String, service: String): String {
        val url = "$base/info/refs?service=git-$service"
        client.newCall(requestBuilder(url, token).get().build()).execute().use { resp ->
            if (resp.code == 401) {
                throw GitException(
                    "Token 无效或已过期（401），也可能是网络代理拦了请求。公开仓库克隆可以留空 Token；" +
                        "私有仓库请去 GitHub → Settings → Developer settings → Personal access tokens " +
                        "重新生成，勾选 repo 权限。"
                )
            }
            if (resp.code == 403) {
                val hint = resp.header("X-RateLimit-Remaining") == "0"
                throw GitException(
                    if (hint) "GitHub 限流了（403，剩余配额为 0），等几分钟再试。"
                    else "Token 没有这个仓库的权限（403）。确认勾了 repo，并且是该仓库的协作者（组织仓库还要额外授权）。"
                )
            }
            if (resp.code == 404) {
                throw GitException("仓库不存在或没有权限（404）。私有仓库必须带有效 Token。")
            }
            if (resp.code == 429) {
                throw GitException("请求太频繁被 GitHub 拦下了（429），等一会儿再试。")
            }
            if (!resp.isSuccessful) {
                throw GitException("无法访问仓库（HTTP ${resp.code}）：$base")
            }
            val body = resp.body?.bytes() ?: throw GitException("远端返回为空")
            return NativeGit.parseRefs(body) ?: ""
        }
    }

    fun testConnection(remote: RemoteConfig): String {
        val base = normalizeBaseUrl(remote.url)
        val refs = discover(base, remote.token, "upload-pack")
        val count = refs.lineSequence().count { it.isNotBlank() }
        return if (count == 0) "连接成功，仓库为空" else "连接成功，发现 $count 个引用"
    }

    /**
     * 推送。四步全部走底层 C 实现：
     *   1) 读 info/refs，精确取这个分支当前的 sha（远端没有 → 新建）
     *   2) 组 receive-pack 请求（校验 ref/pack）
     *   3) 解析 report-status，必须 unpack ok + ok <ref>
     *   4) 推完再读一次 info/refs，确认远端引用真的变成刚推的 sha
     * 任何一步不成立都当失败，不再出现「界面说推到了 main，远端其实没有」。
     */
    fun push(
        repo: String,
        remote: RemoteConfig,
        branch: String,
        onStep: ((String) -> Unit)? = null
    ): String {
        val base = normalizeBaseUrl(remote.url)
        val refName = "refs/heads/$branch"
        onStep?.invoke("远端：$base")
        onStep?.invoke("引用：$refName")

        val localSha = NativeGit.head(repo)?.trim().orEmpty()
        onStep?.invoke("本地 HEAD：${localSha.ifBlank { "(空)" }}")
        if (localSha.length != 40) throw GitException("本地还没有提交，没有东西可推")

        val before = discoverRaw(base, remote.token, "receive-pack")
        onStep?.invoke("info/refs：${before.size} 字节")
        val oldSha = NativeGit.refSha(before, refName)?.trim().orEmpty().ifBlank { null }
        onStep?.invoke("远端 $refName：${oldSha ?: "不存在（将新建）"}")

        val payload = NativeGit.buildPushRequest(repo, branch, oldSha, refName)
            ?: throw GitException("打包失败：${lastError()}")
        onStep?.invoke("请求体：${payload.size} 字节")

        val request = requestBuilder("$base/git-receive-pack", remote.token)
            .header("Content-Type", "application/x-git-receive-pack-request")
            .header("Accept", "application/x-git-receive-pack-result")
            .post(payload.toRequestBody("application/x-git-receive-pack-request".toMediaType()))
            .build()

        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) {
                val hint = when (resp.code) {
                    401 -> "Token 无效或没权限"
                    403 -> "没有写权限（Token 缺 repo 权限，或这个仓库不属于你）"
                    404 -> "远程仓库不存在"
                    411, 413 -> "提交太大，超过了服务端限制"
                    else -> "服务端返回 HTTP ${resp.code}"
                }
                throw GitException("推送失败：$hint（HTTP ${resp.code}）")
            }
            val body = resp.body?.bytes() ?: ByteArray(0)
            if (body.isEmpty()) {
                throw GitException("推送没有生效：服务端返回空响应。检查这个地址是不是你自己的仓库")
            }
            onStep?.invoke("回执：${body.size} 字节")
            val report = NativeGit.parseReport(body, refName).orEmpty().trim()
            if (report.isNotEmpty()) throw GitException("推送没有生效：$report")
            onStep?.invoke("回执校验通过（unpack ok + ok $refName）")
        }

        // 推后确认：远端必须真的指向本地这个提交
        val after = discoverRaw(base, remote.token, "receive-pack")
        val nowSha = NativeGit.refSha(after, refName)?.trim().orEmpty()
        onStep?.invoke("回读远端：${nowSha.ifBlank { "(没有这个引用)" }}")
        val mismatch = NativeGit.confirmPush(after, refName, localSha)?.trim().orEmpty()
        if (mismatch.isNotEmpty()) throw GitException("推送没有生效：$mismatch")

        return if (oldSha == null) {
            "已创建远端分支 $branch（${localSha.take(7)}）"
        } else {
            "已推送到 $branch（${localSha.take(7)}）"
        }
    }

    fun fetch(repo: String, remote: RemoteConfig, branch: String): FetchResult {
        val base = normalizeBaseUrl(remote.url)
        val refName = "refs/heads/$branch"

        val remoteRefs = discover(base, remote.token, "upload-pack")
        val remoteSha = remoteRefs.lineSequence()
            .map { it.split('\t') }
            .firstOrNull { it.size == 2 && it[1] == refName }
            ?.get(0)
            ?: throw GitException("远端不存在分支 $branch")

        val localSha = NativeGit.resolve(repo, refName)
        if (localSha == remoteSha) {
            return FetchResult(remoteSha, 0, upToDate = true)
        }

        val payload = NativeGit.buildFetchRequest(remoteSha, localSha)
            ?: throw GitException("构建拉取请求失败")

        val request = requestBuilder("$base/git-upload-pack", remote.token)
            .header("Content-Type", "application/x-git-upload-pack-request")
            .header("Accept", "application/x-git-upload-pack-result")
            .post(payload.toRequestBody("application/x-git-upload-pack-request".toMediaType()))
            .build()

        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) throw GitException("拉取失败（HTTP ${resp.code}）")
            val body = resp.body?.bytes() ?: throw GitException("远端无数据")

            val packStart = indexOfPack(body)
            if (packStart < 0) throw GitException("响应中没有 pack 数据")
            val pack = body.copyOfRange(packStart, body.size)

            val count = NativeGit.unpackPack(repo, pack)
            if (count < 0) throw GitException("解析 pack 失败：${lastError()}")

            NativeGit.writeRef(repo, refName, remoteSha)
            NativeGit.checkout(repo, branch)
            return FetchResult(remoteSha, count, upToDate = false)
        }
    }

    fun clone(repoDir: String, remote: RemoteConfig, branch: String): FetchResult {
        if (!isRepository(repoDir)) {
            if (!init(repoDir)) throw GitException("初始化仓库失败：${lastError()}")
        }
        return fetch(repoDir, remote, branch)
    }

    private fun indexOfPack(data: ByteArray): Int {
        val magic = byteArrayOf('P'.code.toByte(), 'A'.code.toByte(), 'C'.code.toByte(), 'K'.code.toByte())
        outer@ for (i in 0..data.size - 4) {
            for (j in 0..3) {
                if (data[i + j] != magic[j]) continue@outer
            }
            return i
        }
        return -1
    }

    /** 把当前 HEAD 写到一个 backup/ 前缀的分支上，返回分支名。 */
    fun backupBranch(repo: String): String {
        val head = headSha(repo)
        if (head.isEmpty()) return ""
        val stamp = java.text.SimpleDateFormat("MMdd-HHmm", java.util.Locale.US)
            .format(java.util.Date())
        var name = "backup/$stamp"
        var n = 1
        while (NativeGit.resolve(repo, "refs/heads/$name") != null) {
            name = "backup/$stamp-${n++}"
        }
        return if (NativeGit.writeRef(repo, "refs/heads/$name", head) >= 0) name else ""
    }

    private var workspaceRoot: File? = null

    /**
     * 工作区优先级：/storage/emulated/0/GitStudio（文件管理器能直接看到）
     * → 应用外部目录 → 应用内部目录。逐级探测可写，避免拿到一个写不进去的路径。
     */
    fun defaultWorkspace(): File {
        workspaceRoot?.let { cached ->
            if (cached.isDirectory || cached.mkdirs()) return cached
        }
        val candidates = buildList {
            add(File(android.os.Environment.getExternalStorageDirectory(), "GitStudio"))
            appContext.getExternalFilesDir(null)?.let { add(File(it, "projects")) }
            add(File(appContext.filesDir, "projects"))
        }
        for (dir in candidates) {
            runCatching {
                if (!dir.exists()) dir.mkdirs()
                val probe = File(dir, ".gitstudio-probe")
                probe.writeText("ok")
                probe.delete()
                workspaceRoot = dir
                return dir
            }
        }
        val fallback = File(appContext.filesDir, "projects").also { it.mkdirs() }
        workspaceRoot = fallback
        return fallback
    }

    /** 外部存储不可写时的备用位置：应用私有目录，任何权限下都能写 */
    fun fallbackWorkspace(): File = File(appContext.filesDir, "projects").also { it.mkdirs() }

    /** 直接读磁盘上的真实文件树：空文件、未跟踪文件都会包含在内 */
    fun treeFiles(repo: String, limit: Int = 6000): List<com.gitstudio.editor.data.FileNode> {
        val root = File(repo)
        if (!root.isDirectory) return emptyList()
        val out = mutableListOf<com.gitstudio.editor.data.FileNode>()
        runCatching {
            root.walkTopDown()
                .onEnter { it.name != ".git" && it.name != "build" && it.name != ".gradle" }
                .filter { it.isFile }
                .take(limit)
                .forEach { f ->
                    val rel = runCatching { f.relativeTo(root).path }.getOrNull() ?: return@forEach
                    out += com.gitstudio.editor.data.FileNode(rel, f.name, f.length())
                }
        }
        return out.sortedBy { it.path }
    }
}