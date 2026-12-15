package com.gitstudio.editor.data

data class FileChange(
    val path: String,
    val staged: Char,
    val worktree: Char
) {
    val isStaged: Boolean get() = staged != ' ' && staged != '?'
    val isUntracked: Boolean get() = staged == '?' && worktree == '?'
    val hasWorktreeChange: Boolean get() = worktree != ' ' && worktree != '?'

    val label: String
        get() = when {
            isUntracked -> "未跟踪"
            staged == 'A' -> "新增"
            staged == 'D' || worktree == 'D' -> "删除"
            staged == 'M' && worktree == 'M' -> "修改·已暂存"
            staged == 'M' -> "已暂存"
            else -> "已修改"
        }

    /** 文件图标用的简短标记 */
    val badge: String
        get() = when {
            isUntracked -> "U"
            staged == 'A' -> "A"
            staged == 'D' || worktree == 'D' -> "D"
            staged == 'M' -> "M"
            else -> "M"
        }
}

data class CommitInfo(
    val sha: String,
    val summary: String,
    val author: String,
    val email: String,
    val timeSeconds: Long
) {
    val shortSha: String get() = sha.take(7)
}

data class BranchInfo(
    val name: String,
    val sha: String,
    val isHead: Boolean
)

data class FileNode(
    val path: String,
    val name: String,
    val size: Long
)

data class RemoteConfig(
    val url: String = "",
    val token: String = "",
    val author: String = "",
    val email: String = "",
    val branch: String = "main"
)

/** 新建仓库请求：可以顺手在 GitHub 上建一个同名远程仓库并推上去 */
data class NewRepoRequest(
    val name: String,
    val template: ProjectTemplate = ProjectTemplate.EMPTY,
    val createRemote: Boolean = false,
    val remoteName: String = "",
    val private: Boolean = true,
    val token: String = ""
)

data class SnapshotMeta(
    val id: String,
    val label: String,
    val createdAt: Long,
    val sizeBytes: Long,
    val fileCount: Int,
    val commitCount: Int,
    val note: String = "",
    val branch: String = "",
    val headSha: String = "",
    val sha256: String = ""
) {
    val shortHead: String get() = headSha.take(7)
}

data class RepoSummary(
    val path: String,
    val name: String,
    val branch: String,
    val commitCount: Int,
    val lastOpened: Long,
    val pinned: Boolean = false
)

/** 项目内搜索命中：文件名命中 line = 0，内容命中带行号与片段。 */
data class SearchHit(
    val path: String,
    val line: Int,
    val snippet: String
) {
    val nameOnly: Boolean get() = line == 0
}

data class FetchResult(
    val sha: String,
    val objectCount: Int,
    val upToDate: Boolean
)

data class EditorTab(
    val path: String,
    val text: String,
    val original: String
) {
    val dirty: Boolean get() = text != original
    val name: String get() = path.substringAfterLast('/')
}

class GitException(message: String) : Exception(message)