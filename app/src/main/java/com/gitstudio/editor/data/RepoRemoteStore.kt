package com.gitstudio.editor.data

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * 每个仓库自己的远程地址。
 *
 * 以前 remote 只有一份、存在全局设置里：换一个项目打开，推的还是上一个项目的仓库，
 * 于是「推送成功」但自己的账号里始终没有对应的新仓库。这里按仓库绝对路径分开存，
 * Token 仍然全局一份，只有地址和分支跟项目走。
 */
class RepoRemoteStore(context: Context) {

    private val file = File(context.filesDir, "repo_remotes.json")

    private fun read(): JSONObject = runCatching {
        if (file.exists()) JSONObject(file.readText()) else JSONObject()
    }.getOrDefault(JSONObject())

    /** 返回 url 和 branch */
    fun get(repoPath: String): Pair<String, String>? {
        if (repoPath.isBlank()) return null
        val obj = read().optJSONObject(key(repoPath)) ?: return null
        val url = obj.optString("url")
        if (url.isBlank()) return null
        return url to obj.optString("branch")
    }

    fun put(repoPath: String, url: String, branch: String = "") {
        if (repoPath.isBlank() || url.isBlank()) return
        val obj = read()
        obj.put(
            key(repoPath),
            JSONObject().put("url", url).put("branch", branch)
        )
        write(obj)
    }

    fun clear(repoPath: String) {
        val obj = read()
        obj.remove(key(repoPath))
        write(obj)
    }

    private fun write(obj: JSONObject) {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(obj.toString())
        }
    }

    private fun key(path: String): String = path.trimEnd('/')
}