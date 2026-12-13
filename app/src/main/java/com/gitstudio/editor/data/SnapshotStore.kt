package com.gitstudio.editor.data

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * 工作区快照：把整个仓库（含 .git）打成 zip，附带元信息与 SHA-256。
 *
 * 备份策略分三层：
 * 1. 手动快照：用户点「立即备份」
 * 2. 自动快照：提交后、以及按间隔定时（见 MainViewModel）
 * 3. 恢复前快照：每次恢复前强制再存一份，防止误恢复
 *
 * 清理不只看份数，还看总占用与保护期：最近 N 天的快照永远不会被自动删掉。
 */
class SnapshotStore(context: Context) {

    private val root = File(context.filesDir, "snapshots").also { it.mkdirs() }
    private val metaDir = File(root, "meta").also { it.mkdirs() }

    data class BackupStats(
        val count: Int,
        val totalBytes: Long,
        val latestAt: Long,
        val oldestAt: Long
    )

    fun list(): List<SnapshotMeta> {
        val files = metaDir.listFiles { f -> f.name.endsWith(".json") } ?: return emptyList()
        return files.mapNotNull { file ->
            runCatching {
                val o = JSONObject(file.readText())
                SnapshotMeta(
                    id = o.getString("id"),
                    label = o.optString("label", "快照"),
                    createdAt = o.optLong("createdAt"),
                    sizeBytes = o.optLong("size"),
                    fileCount = o.optInt("files"),
                    commitCount = o.optInt("commits"),
                    note = o.optString("note", ""),
                    branch = o.optString("branch", ""),
                    headSha = o.optString("head", ""),
                    sha256 = o.optString("sha256", "")
                )
            }.getOrNull()
        }.sortedByDescending { it.createdAt }
    }

    fun stats(): BackupStats {
        val all = list()
        return BackupStats(
            count = all.size,
            totalBytes = all.sumOf { it.sizeBytes },
            latestAt = all.maxOfOrNull { it.createdAt } ?: 0L,
            oldestAt = all.minOfOrNull { it.createdAt } ?: 0L
        )
    }

    fun create(
        repoDir: File,
        label: String,
        note: String = "",
        commitCount: Int = 0,
        branch: String = "",
        headSha: String = ""
    ): SnapshotMeta {
        require(repoDir.exists()) { "仓库目录不存在" }
        val id = "snap-${System.currentTimeMillis()}-${(1000..9999).random()}"
        val zipFile = File(root, "$id.zip")

        var fileCount = 0
        ZipOutputStream(zipFile.outputStream().buffered()).use { zos ->
            repoDir.walkTopDown()
                .filter { it.isFile }
                .forEach { file ->
                    val rel = file.relativeTo(repoDir).path.replace(File.separatorChar, '/')
                    zos.putNextEntry(ZipEntry(rel))
                    file.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                    fileCount++
                }
        }

        val sha = sha256(zipFile)

        val meta = SnapshotMeta(
            id = id,
            label = label.ifBlank {
                "快照 " + java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault())
                    .format(java.util.Date())
            },
            createdAt = System.currentTimeMillis(),
            sizeBytes = zipFile.length(),
            fileCount = fileCount,
            commitCount = commitCount,
            note = note,
            branch = branch,
            headSha = headSha,
            sha256 = sha
        )
        writeMeta(meta)
        return meta
    }

    private fun writeMeta(meta: SnapshotMeta) {
        val json = JSONObject().apply {
            put("id", meta.id)
            put("label", meta.label)
            put("createdAt", meta.createdAt)
            put("size", meta.sizeBytes)
            put("files", meta.fileCount)
            put("commits", meta.commitCount)
            put("note", meta.note)
            put("branch", meta.branch)
            put("head", meta.headSha)
            put("sha256", meta.sha256)
        }
        File(metaDir, "${meta.id}.json").writeText(json.toString())
    }

    /** 重新计算哈希，确认 zip 没被截断或篡改 */
    fun verify(meta: SnapshotMeta): Boolean {
        val zip = File(root, "${meta.id}.zip")
        if (!zip.exists()) return false
        val expected = meta.sha256.ifBlank { readSha(meta.id) }
        if (expected.isBlank()) return true
        return runCatching { sha256(zip) == expected }.getOrDefault(false)
    }

    fun restore(meta: SnapshotMeta, repoDir: File) {
        val zipFile = File(root, "${meta.id}.zip")
        if (!zipFile.exists()) throw GitException("快照文件已丢失")

        val expected = meta.sha256.ifBlank { readSha(meta.id) }
        if (expected.isNotEmpty() && sha256(zipFile) != expected) {
            throw GitException("快照校验失败，文件可能已损坏")
        }

        val staging = File(repoDir.parentFile, "${repoDir.name}.restore-${System.currentTimeMillis()}")
        if (staging.exists()) staging.deleteRecursively()
        staging.mkdirs()

        ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            while (entry != null) {
                val name = entry.name
                // 防目录穿越：拒绝绝对路径与 ..
                if (name.startsWith("/") || name.contains("..")) {
                    throw GitException("快照内容异常：$name")
                }
                val target = File(staging, name)
                if (entry.isDirectory) {
                    target.mkdirs()
                } else {
                    target.parentFile?.mkdirs()
                    target.outputStream().use { out -> zis.copyTo(out) }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        if (repoDir.exists()) repoDir.deleteRecursively()
        if (!staging.renameTo(repoDir)) {
            staging.copyRecursively(repoDir, overwrite = true)
            staging.deleteRecursively()
        }
    }

    fun delete(id: String) {
        File(root, "$id.zip").delete()
        File(metaDir, "$id.json").delete()
    }

    /**
     * 智能清理：份数、总占用、保护期三者同时生效。
     * 保护期内（keepDays 天）的快照不会被删，避免"刚备份就被清掉"。
     */
    fun prune(
        retention: Int,
        maxTotalBytes: Long = 2048L * 1024 * 1024,
        keepDays: Int = 30
    ) {
        val all = list().sortedByDescending { it.createdAt }
        val protectAfter = System.currentTimeMillis() - keepDays * 24L * 3600 * 1000
        var total = all.sumOf { it.sizeBytes }

        all.forEachIndexed { index, meta ->
            val tooMany = index >= retention
            val tooLarge = total > maxTotalBytes
            val protected = meta.createdAt >= protectAfter && keepDays > 0
            if ((tooMany || tooLarge) && !protected) {
                delete(meta.id)
                total -= meta.sizeBytes
            }
        }
    }

    fun exportZip(meta: SnapshotMeta, dest: File) {
        val src = File(root, "${meta.id}.zip")
        if (!src.exists()) throw GitException("快照不存在")
        dest.parentFile?.mkdirs()
        src.copyTo(dest, overwrite = true)
    }

    /** 把全部快照打成一个包，便于整体迁移到新设备 */
    fun exportAll(dest: File) {
        val all = list()
        if (all.isEmpty()) throw GitException("还没有快照可导出")
        dest.parentFile?.mkdirs()
        ZipOutputStream(dest.outputStream().buffered()).use { zos ->
            all.forEach { meta ->
                val zip = File(root, "${meta.id}.zip")
                if (zip.exists()) {
                    zos.putNextEntry(ZipEntry("${meta.id}.zip"))
                    zip.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                }
                val metaFile = File(metaDir, "${meta.id}.json")
                if (metaFile.exists()) {
                    zos.putNextEntry(ZipEntry("meta/${meta.id}.json"))
                    metaFile.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
        }
    }

    fun importZip(src: File, repoDir: File): SnapshotMeta {
        val id = "snap-${System.currentTimeMillis()}-${(1000..9999).random()}"
        val target = File(root, "$id.zip")
        src.copyTo(target, overwrite = true)

        var files = 0
        ZipInputStream(target.inputStream()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) files++
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val meta = SnapshotMeta(
            id = id,
            label = "导入的备份",
            createdAt = System.currentTimeMillis(),
            sizeBytes = target.length(),
            fileCount = files,
            commitCount = 0,
            note = src.name,
            sha256 = sha256(target)
        )
        writeMeta(meta)
        return meta
    }

    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun readSha(id: String): String {
        val metaFile = File(metaDir, "$id.json")
        if (!metaFile.exists()) return ""
        return runCatching { JSONObject(metaFile.readText()).optString("sha256") }.getOrDefault("")
    }
}