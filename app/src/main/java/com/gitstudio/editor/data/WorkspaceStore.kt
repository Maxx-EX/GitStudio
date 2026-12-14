package com.gitstudio.editor.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** 多仓库工作区：记录最近打开的仓库与其状态。 */
class WorkspaceStore(context: Context) {

    private val file = File(context.filesDir, "workspaces.json")
    private val maxEntries = 20

    fun list(): List<RepoSummary> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText())
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                RepoSummary(
                    path = o.optString("path"),
                    name = o.optString("name"),
                    branch = o.optString("branch", "main"),
                    commitCount = o.optInt("commits"),
                    lastOpened = o.optLong("lastOpened"),
                    pinned = o.optBoolean("pinned", false)
                )
            }
        }.getOrDefault(emptyList())
            .sortedWith(compareByDescending<RepoSummary> { it.pinned }.thenByDescending { it.lastOpened })
    }

    fun touch(path: String, branch: String, commitCount: Int) {
        val dir = File(path)
        val pinned = list().firstOrNull { it.path == path }?.pinned ?: false
        val entry = RepoSummary(
            path = path,
            name = dir.name,
            branch = branch,
            commitCount = commitCount,
            lastOpened = System.currentTimeMillis(),
            pinned = pinned
        )
        val updated = (list().filter { it.path != path } + entry).take(maxEntries)
        save(updated)
    }

    fun remove(path: String) {
        save(list().filter { it.path != path })
    }

    fun replaceAll(items: List<RepoSummary>) {
        save(items.sortedWith(compareByDescending<RepoSummary> { it.pinned }.thenByDescending { it.lastOpened }))
    }

    fun togglePin(path: String): Boolean {
        val items = list()
        val target = items.firstOrNull { it.path == path } ?: return false
        val next = !target.pinned
        save(items.map { if (it.path == path) it.copy(pinned = next) else it })
        return next
    }

    private fun save(items: List<RepoSummary>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(JSONObject().apply {
                put("path", item.path)
                put("name", item.name)
                put("branch", item.branch)
                put("commits", item.commitCount)
                put("lastOpened", item.lastOpened)
                put("pinned", item.pinned)
            })
        }
        file.writeText(arr.toString())
    }
}