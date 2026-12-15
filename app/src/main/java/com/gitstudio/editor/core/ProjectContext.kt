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

    // 文件清单缓存：同一个仓库 30 秒内重复提问不重新遍历磁盘
    private var cacheRoot: String = ""
    private var cacheAt: Long = 0L
    private val cacheFiles = mutableListOf<File>()

    private fun scan(root: File): List<File> {
        val key = root.absolutePath
        val now = System.currentTimeMillis()
        synchronized(cacheFiles) {
            if (key == cacheRoot && now - cacheAt < 30_000 && cacheFiles.isNotEmpty()) {
                return cacheFiles.toList()
            }
        }
        val fresh = mutableListOf<File>()
        runCatching {
            root.walkTopDown()
                .onEnter { it.name !in skipDirs }
                .filter { it.isFile }
                .take(4_000)
                .forEach { fresh += it }
        }
        synchronized(cacheFiles) {
            cacheRoot = key
            cacheAt = now
            cacheFiles.clear()
            cacheFiles += fresh
        }
        return fresh
    }

    /** 读文件开头一段；不用 readNBytes，那个方法在 Android 上要 API 33 */
    private fun readHead(file: File, limit: Int): String {
        val buf = ByteArray(limit)
        val read = runCatching {
            file.inputStream().use { input -> input.read(buf) }
        }.getOrDefault(-1)
        if (read <= 0) return ""
        return String(buf, 0, read, Charsets.UTF_8)
    }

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

    private data class CacheEntry(val at: Long, val files: List<File>)
    private var cache: CacheEntry? = null

    /** 文件枚举加 30 秒缓存，避免每次提问都重新遍历几千个文件 */
    @Synchronized
    private fun files(root: File): List<File> {
        val now = System.currentTimeMillis()
        cache?.let { if (it.at > now - 30_000) return it.files }
        val list = mutableListOf<File>()
        runCatching {
            root.walkTopDown()
                .onEnter { it.name !in skipDirs }
                .filter { it.isFile }
                .take(4_000)
                .forEach { list += it }
        }
        cache = CacheEntry(now, list)
        return list
    }

    /** 只给「文件树 + 几个关键文件」，很小，作为 agent 的初始视野 */
    fun seed(root: File, budget: Int = 9_000): String {
        if (!root.exists()) return ""
        val files = files(root)
        if (files.isEmpty()) return ""
        val rel = files.mapNotNull { runCatching { it.relativeTo(root).path }.getOrNull() }
        val sb = StringBuilder()
        sb.append("仓库文件树（共 ").append(rel.size).append(" 个文件）：\n")
        rel.take(500).forEach { sb.append("- ").append(it).append('\n') }
        if (rel.size > 500) sb.append("- …另有 ").append(rel.size - 500).append(" 个文件\n")
        sb.append('\n')

        val keyFiles = rel.filter { isKeyFile(it) }.take(8)
        for (path in keyFiles) {
            if (sb.length >= budget) break
            val f = File(root, path)
            val text = runCatching { f.readText() }.getOrNull() ?: continue
            val remain = budget - sb.length
            if (remain < 300) break
            sb.append("\n===== 文件：").append(path).append(" =====\n")
            sb.append(if (text.length > remain) text.take(remain) + "\n…（已截断）" else text)
            sb.append('\n')
        }
        return sb.toString()
    }

    /** 按模型点名的路径读文件，做路径逃逸校验 */
    fun readFiles(root: File, paths: List<String>, budget: Int = 20_000): String {
        if (paths.isEmpty()) return "（没有指定文件）"
        val rootPath = runCatching { root.canonicalPath }.getOrDefault(root.absolutePath)
        val sb = StringBuilder()
        for (raw in paths.take(8)) {
            if (sb.length >= budget) break
            val clean = raw.trim().trim('`', '"', '\'', ' ').removePrefix("./")
            val f = File(root, clean)
            val canonical = runCatching { f.canonicalPath }.getOrNull() ?: continue
            if (!canonical.startsWith(rootPath)) {
                sb.append("\n[跳过] ").append(clean).append("：不在仓库内\n")
                continue
            }
            if (!f.exists() || !f.isFile) {
                sb.append("\n[缺失] ").append(clean).append("：文件不存在\n")
                continue
            }
            val text = runCatching { f.readText() }.getOrNull()
            if (text == null) {
                sb.append("\n[跳过] ").append(clean).append("：不是文本文件\n")
                continue
            }
            val remain = budget - sb.length
            val body = if (text.length > remain) text.take(remain) + "\n…（已截断）" else text
            sb.append("\n===== 文件：").append(clean).append("（").append(text.lines().size)
                .append(" 行）=====\n").append(body).append('\n')
        }
        return sb.toString().ifBlank { "（没有读到内容）" }
    }

    /** 全仓关键字搜索，返回 路径:行号: 内容 */
    fun search(root: File, keyword: String, maxHits: Int = 60): String {
        val kw = keyword.trim()
        if (kw.isBlank()) return "（没有关键字）"
        val hits = StringBuilder()
        var count = 0
        for (f in files(root)) {
            if (count >= maxHits) break
            val ext = f.name.substringAfterLast('.', "").lowercase()
            if (ext in binaryExt || f.length() > 200_000) continue
            val rel = runCatching { f.relativeTo(root).path }.getOrNull() ?: continue
            runCatching {
                f.useLines { lines ->
                    lines.forEachIndexed { index, line ->
                        if (count < maxHits && line.contains(kw, ignoreCase = true)) {
                            hits.append(rel).append(':').append(index + 1).append(": ")
                                .append(line.trim().take(160)).append('\n')
                            count++
                        }
                    }
                }
            }
        }
        return if (hits.isEmpty()) "没有找到包含「$kw」的代码" else hits.toString()
    }

    data class Batch(val index: Int, val text: String, val fileCount: Int)

    data class BatchSet(
        val batches: List<Batch>,
        val totalFiles: Int,
        val coveredFiles: Int,
        val chars: Int,
        val skipped: Int
    )

    /**
     * 把仓库切成若干批，每批不超过 batchChars 字符，用于「全量读完」。
     * 二进制、超大文件、空文件会被跳过并计数。
     */
    fun batches(
        root: File,
        batchChars: Int = 34_000,
        maxBatches: Int = 10,
        maxFiles: Int = 600
    ): BatchSet {
        if (!root.exists()) return BatchSet(emptyList(), 0, 0, 0, 0)
        val all = files(root)
        if (all.isEmpty()) return BatchSet(emptyList(), 0, 0, 0, 0)

        val readable = all.mapNotNull { file ->
            val rel = runCatching { file.relativeTo(root).path }.getOrNull() ?: return@mapNotNull null
            val ext = rel.substringAfterLast('.', "").lowercase()
            if (ext in binaryExt) return@mapNotNull null
            if (file.length() == 0L || file.length() > 300_000) return@mapNotNull null
            rel to file
        }.sortedBy { it.first }

        val picked = readable.take(maxFiles)
        val skipped = all.size - picked.size

        val result = mutableListOf<Batch>()
        var sb = StringBuilder()
        var count = 0
        var covered = 0
        var chars = 0

        fun flush() {
            if (sb.isNotEmpty() && result.size < maxBatches) {
                result += Batch(result.size + 1, sb.toString(), count)
                chars += sb.length
            }
            sb = StringBuilder()
            count = 0
        }

        for ((rel, file) in picked) {
            if (result.size >= maxBatches) break
            val raw = runCatching { file.readText() }.getOrNull() ?: continue
            if (raw.isBlank()) continue
            val lang = runCatching { LanguageRegistry.displayName(rel) }.getOrDefault("")
            val head = "\n===== 文件：$rel（$lang，${raw.lines().size} 行）=====\n"
            val body = if (raw.length > 120_000) raw.take(120_000) + "\n…（文件过长，本批只读前 120000 字符）" else raw
            if (sb.length + head.length + body.length > batchChars && sb.isNotEmpty()) flush()
            if (result.size >= maxBatches) break
            sb.append(head).append(body).append("\n")
            count++
            covered++
        }
        flush()
        return BatchSet(result, all.size, covered, chars, skipped)
    }

    /**
     * @param root 仓库根目录
     * @param query 用户的问题，用来算相关度；为空则按「关键文件 + 覆盖面」挑
     * @param budget 上下文字符预算
     */
    fun pack(root: File, query: String, budget: Int = 60_000): Pack {
        if (!root.exists()) return Pack("", 0, 0, false)
        val all = files(root)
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
                val head = runCatching { readHead(file, 4096) }.getOrNull().orEmpty().lowercase()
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