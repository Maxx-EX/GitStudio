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
                    lastOpened = o.optLong("lastOpened")
                )
            }
        }.getOrDefault(emptyList()).sortedByDescending { it.lastOpened }
    }

    fun touch(path: String, branch: String, commitCount: Int) {
        val dir = File(path)
        val entry = RepoSummary(
            path = path,
            name = dir.name,
            branch = branch,
            commitCount = commitCount,
            lastOpened = System.currentTimeMillis()
        )
        val updated = (list().filter { it.path != path } + entry).take(maxEntries)
        save(updated)
    }

    fun remove(path: String) {
        save(list().filter { it.path != path })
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
            })
        }
        file.writeText(arr.toString())
    }
}