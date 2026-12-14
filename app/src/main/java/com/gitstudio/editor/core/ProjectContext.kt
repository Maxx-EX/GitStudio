package com.gitstudio.editor.core

import com.gitstudio.editor.editor.LanguageRegistry
import java.io.File

/**
 * 项目上下文打包器。
 *
 * 目标：让助手真的能「读到」整个仓库，而不是只看到一份目录清单。
 * 做法是给一个字符预算，按「和问题相关度 + 是不是关键文件」排序挑文件，
 * 挑中的文件带上完整正文（超长文件截断），再拼上完整文件树。
 */
object ProjectContext {

    data class Pack(
        val text: String,
        val fileCount: Int,
        val chars: Int,
        val truncated: Boolean
    )

    private val skipDirs = setOf(
        ".git", ".gradle", "build", "out", "node_modules", ".idea", ".vscode",
        "dist", "target", ".next", ".nuxt", ".dart_tool", "Pods", "venv", ".venv",
        "__pycache__", ".build-logs", ".cxx", "captures", ".gradle-cache"
    )

    private val binaryExt = setOf(
        "png", "jpg", "jpeg", "gif", "webp", "bmp", "ico", "svg", "ttf", "otf", "woff", "woff2",
        "so", "a", "jar", "zip", "gz", "tar", "7z", "apk", "aar", "class", "dex", "o", "obj",
        "mp3", "mp4", "wav", "m4a", "pdf", "db", "sqlite", "bin", "jks", "keystore", "wasm"
    )

    /** 这些文件无论问什么都先放进来：构建脚本、清单、入口、说明 */
    private fun isKeyFile(path: String): Boolean {
        val name = path.substringAfterLast('/').lowercase()
        return name == "readme.md" || name == "readme" || name == "settings.gradle" ||
            name == "settings.gradle.kts" || name == "build.gradle" || name == "build.gradle.kts" ||
            name == "androidmanifest.xml" || name == "package.json" || name == "pubspec.yaml" ||
            name == "cargo.toml" || name == "go.mod" || name == "cmakelists.txt" ||
            name == "dockerfile" || name == "makefile" || name.endsWith(".pro") ||
            path.contains("/cpp/") || name == "mainactivity.kt" || name == "main.kt"
    }

    private fun tokens(query: String): List<String> =
        query.lowercase()
            .split(Regex("[^a-z0-9_\\u4e00-\\u9fa5]+"))
            .filter { it.length >= 2 }
            .distinct()
            .take(24)

    /**
     * @param root 仓库根目录
     * @param query 用户的问题，用来算相关度；为空则按「关键文件 + 覆盖面」挑
     * @param budget 上下文字符预算
     */
    fun pack(root: File, query: String, budget: Int = 60_000): Pack {
        if (!root.exists()) return Pack("", 0, 0, false)
        val all = mutableListOf<File>()
        runCatching {
            root.walkTopDown()
                .onEnter { it.name !in skipDirs }
                .filter { it.isFile }
                .take(4_000)
                .forEach { all += it }
        }
        if (all.isEmpty()) return Pack("", 0, 0, false)

        val q = tokens(query)
        data class Candidate(val rel: String, val file: File, val score: Int)

        val candidates = all.mapNotNull { file ->
            val rel = runCatching { file.relativeTo(root).path }.getOrNull() ?: return@mapNotNull null
            val ext = rel.substringAfterLast('.', "").lowercase()
            if (ext in binaryExt) return@mapNotNull null
            if (file.length() > 400_000) return@mapNotNull null

            val lower = rel.lowercase()
            var score = 0
            if (isKeyFile(rel)) score += 40
            // 浅层文件更像入口
            score += (6 - rel.count { it == '/' }).coerceAtLeast(0) * 3
            q.forEach { t ->
                if (lower.contains(t)) score += 18
            }
            // 内容命中：只读前 6KB 做快速判断
            if (q.isNotEmpty() && file.length() < 200_000) {
                val head = runCatching { file.inputStream().use { it.readNBytes(6144) } }
                    .getOrNull()
                    ?.let { String(it, Charsets.UTF_8) }
                    .orEmpty()
                    .lowercase()
                q.forEach { t ->
                    if (head.contains(t)) score += 10
                    if (head.contains("$t(")) score += 4
                }
            }
            Candidate(rel, file, score)
        }.sortedWith(compareByDescending<Candidate> { it.score }.thenBy { it.rel })

        val tree = buildString {
            append("仓库文件树（共 ").append(candidates.size).append(" 个可读文件）：\n")
            candidates.take(1_500).forEach { append("- ").append(it.rel).append('\n') }
            if (candidates.size > 1_500) append("- …另有 ").append(candidates.size - 1_500).append(" 个文件未列出\n")
        }

        val sb = StringBuilder(tree).append("\n")
        var used = sb.length
        var count = 0
        var truncated = false

        for (c in candidates) {
            if (used >= budget) { truncated = true; break }
            val raw = runCatching { c.file.readText() }.getOrNull() ?: continue
            if (raw.isBlank()) continue
            val lang = runCatching { LanguageRegistry.displayName(c.rel) }.getOrDefault("")
            val header = "\n===== 文件：${c.rel}（$lang，${raw.lines().size} 行）=====\n"
            val remain = budget - used - header.length
            if (remain < 400) { truncated = true; break }
            val body = if (raw.length > remain) {
                truncated = true
                raw.take(remain) + "\n…（文件过长，已截断）"
            } else raw
            sb.append(header).append(body).append("\n")
            used = sb.length
            count++
        }
        return Pack(sb.toString(), count, sb.length, truncated)
    }
}