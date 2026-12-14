package com.gitstudio.editor.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * 跨版本数据保留。
 *
 * 升级安装时 Android 会保留 filesDir 与加密偏好，但字段结构可能变化。
 * 这里用 data_version 做一次性迁移，迁移前先把旧文件另存一份 .bak，
 * 出了问题还能人工找回。
 */
object DataMigrator {

    private const val PREFS = "gitstudio_meta"
    private const val KEY_VERSION = "data_version"
    const val CURRENT = 2

    fun run(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val from = prefs.getInt(KEY_VERSION, 0)
        if (from >= CURRENT) return

        if (from < 1) migrateWorkspaces(context)
        if (from < 2) ensureSnapshotIndex(context)

        prefs.edit()
            .putInt(KEY_VERSION, CURRENT)
            .putLong("migrated_at", System.currentTimeMillis())
            .apply()
    }

    /** v1：补齐工作区字段，顺带清掉空路径与重复项。 */
    private fun migrateWorkspaces(context: Context) {
        val file = File(context.filesDir, "workspaces.json")
        if (!file.exists()) return
        val raw = runCatching { file.readText() }.getOrNull() ?: return
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return

        runCatching { File(context.filesDir, "workspaces.v1.bak").writeText(raw) }

        val seen = mutableSetOf<String>()
        val out = JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val path = o.optString("path").ifBlank { o.optString("dir") }
            if (path.isBlank() || !seen.add(path)) continue
            out.put(
                JSONObject().apply {
                    put("path", path)
                    put("name", o.optString("name").ifBlank { File(path).name })
                    put("branch", o.optString("branch").ifBlank { "main" })
                    put("commits", o.optInt("commits", o.optInt("commitCount", 0)))
                    put("lastOpened", o.optLong("lastOpened", o.optLong("openedAt", 0L)))
                    put("pinned", o.optBoolean("pinned", false))
                }
            )
        }
        writeAtomic(file, out.toString())
    }

    /** v2：快照目录若只有 meta 没有索引，补一份 index.json，列表仍按目录扫描。 */
    private fun ensureSnapshotIndex(context: Context) {
        val root = File(context.filesDir, "snapshots")
        if (!root.isDirectory) return
        val dirs = root.listFiles()?.filter { it.isDirectory } ?: return
        if (dirs.isEmpty()) return
        val index = JSONArray()
        dirs.forEach { dir ->
            val meta = File(dir, "meta.json")
            if (!meta.exists()) return@forEach
            val obj = runCatching { JSONObject(meta.readText()) }.getOrNull() ?: return@forEach
            index.put(JSONObject().apply {
                put("id", obj.optString("id", dir.name))
                put("createdAt", obj.optLong("createdAt", dir.lastModified()))
            })
        }
        writeAtomic(File(root, "index.json"), index.toString())
    }

    private fun writeAtomic(file: File, text: String) {
        runCatching {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(text)
            if (file.exists()) file.delete()
            tmp.renameTo(file)
        }
    }

    // ------------------------------------------------------------------
    // 配置导出 / 导入
    // ------------------------------------------------------------------

    fun exportJson(settings: AppSettings, workspaces: List<RepoSummary>): String {
        val root = JSONObject()
        root.put("schema", CURRENT)
        root.put("exportedAt", System.currentTimeMillis())
        root.put("settings", JSONObject().apply {
            put("themeMode", settings.themeMode)
            put("fontSize", settings.fontSize)
            put("showLineNumbers", settings.showLineNumbers)
            put("wordWrap", settings.wordWrap)
            put("autoSave", settings.autoSave)
            put("autoSaveDelayMs", settings.autoSaveDelayMs)
            put("backupRetention", settings.backupRetention)
            put("autoBackup", settings.autoBackup)
            put("autoBackupMinutes", settings.autoBackupMinutes)
            put("backupKeepDays", settings.backupKeepDays)
            put("author", settings.author)
            put("email", settings.email)
            put("remote", JSONObject().apply {
                put("url", settings.remote.url)
                put("token", settings.remote.token)
                put("author", settings.remote.author)
                put("email", settings.remote.email)
                put("branch", settings.remote.branch)
            })
            put("ai", JSONObject().apply {
                put("baseUrl", settings.ai.baseUrl)
                put("model", settings.ai.model)
                put("key", settings.ai.key)
            })
        })
        root.put("workspaces", JSONArray().apply {
            workspaces.forEach {
                put(JSONObject().apply {
                    put("path", it.path)
                    put("name", it.name)
                    put("branch", it.branch)
                    put("commits", it.commitCount)
                    put("lastOpened", it.lastOpened)
                    put("pinned", it.pinned)
                })
            }
        })
        return root.toString(2)
    }

    fun importJson(text: String): Pair<AppSettings?, List<RepoSummary>> {
        val obj = runCatching { JSONObject(text) }.getOrNull() ?: return null to emptyList()
        val s = obj.optJSONObject("settings")
        val settings = s?.let {
            val remote = it.optJSONObject("remote")
            val ai = it.optJSONObject("ai")
            AppSettings(
                themeMode = it.optString("themeMode", "LIGHT"),
                fontSize = it.optInt("fontSize", 14),
                showLineNumbers = it.optBoolean("showLineNumbers", true),
                wordWrap = it.optBoolean("wordWrap", false),
                autoSave = it.optBoolean("autoSave", true),
                autoSaveDelayMs = it.optInt("autoSaveDelayMs", 1200),
                backupRetention = it.optInt("backupRetention", 50),
                autoBackup = it.optBoolean("autoBackup", true),
                autoBackupMinutes = it.optInt("autoBackupMinutes", 15),
                backupKeepDays = it.optInt("backupKeepDays", 7),
                author = it.optString("author", ""),
                email = it.optString("email", ""),
                remote = RemoteConfig(
                    url = remote?.optString("url").orEmpty(),
                    token = remote?.optString("token").orEmpty(),
                    author = remote?.optString("author").orEmpty(),
                    email = remote?.optString("email").orEmpty(),
                    branch = remote?.optString("branch").orEmpty().ifBlank { "main" }
                ),
                ai = AiConfig(
                    baseUrl = ai?.optString("baseUrl").orEmpty().ifBlank { "https://api.openai.com/v1" },
                    model = ai?.optString("model").orEmpty().ifBlank { "gpt-4o-mini" },
                    key = ai?.optString("key").orEmpty()
                )
            )
        }
        val list = mutableListOf<RepoSummary>()
        val arr = obj.optJSONArray("workspaces")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                list += RepoSummary(
                    path = o.optString("path"),
                    name = o.optString("name"),
                    branch = o.optString("branch", "main"),
                    commitCount = o.optInt("commits"),
                    lastOpened = o.optLong("lastOpened"),
                    pinned = o.optBoolean("pinned", false)
                )
            }
        }
        return settings to list
    }
}
