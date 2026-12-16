package com.gitstudio.editor.core

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import com.gitstudio.editor.data.GitException
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipInputStream
import java.util.concurrent.TimeUnit

/**
 * 和 GitHub 打交道的几个动作：查最新发行版、建远程仓库、Fork 别人的仓库。
 * 只走公开 API，Token 由调用方传入，不落盘。
 */
class GitHubApi(private val defaultRepo: String = "Maxx-EX/GitStudio") {

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val json = "application/json".toMediaType()

    data class Release(
        val tag: String,
        val name: String,
        val notes: String,
        val apkUrl: String,
        val pageUrl: String
    )

    /** 最新发行版；没有发行版或网络失败返回 null */
    fun latestRelease(repo: String = defaultRepo): Release? {
        val request = Request.Builder()
            .url("https://api.github.com/repos/$repo/releases/latest")
            .addHeader("Accept", "application/vnd.github+json")
            .addHeader("User-Agent", "GitStudio/Android")
            .get()
            .build()
        return runCatching {
            http.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = JSONObject(resp.body?.string().orEmpty())
                val assets = body.optJSONArray("assets")
                var apk = ""
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val a = assets.optJSONObject(i) ?: continue
                        val name = a.optString("name")
                        if (name.endsWith(".apk", true)) {
                            apk = a.optString("browser_download_url")
                            break
                        }
                    }
                }
                Release(
                    tag = body.optString("tag_name").removePrefix("v"),
                    name = body.optString("name").ifBlank { body.optString("tag_name") },
                    notes = body.optString("body").take(600),
                    apkUrl = apk,
                    pageUrl = body.optString("html_url")
                )
            }
        }.getOrNull()
    }

    /** 这个仓库在不在（推送后用来确认「是真的建成功了」） */
    fun repoExists(token: String, owner: String, repo: String): Boolean = runCatching {
        val request = Request.Builder()
            .url("https://api.github.com/repos/$owner/$repo")
            .addHeader("Authorization", "Bearer $token")
            .addHeader("Accept", "application/vnd.github+json")
            .addHeader("User-Agent", "GitStudio/Android")
            .get()
            .build()
        http.newCall(request).execute().use { it.code == 200 }
    }.getOrDefault(false)

    /** GitHub 仓库名只认 ASCII 字母数字和 . _ -，别的字符一律换成 - */
    fun sanitizeRepoName(name: String): String = name.trim()
        .replace(Regex("[^A-Za-z0-9._-]"), "-")
        .trim('-', '.', '_')
        .ifBlank { "gitstudio-project" }
        .take(90)

    /** 这个 Token 属于谁，用来拼 owner/name 地址 */
    fun currentLogin(token: String): String = runCatching {
        val request = Request.Builder()
            .url("https://api.github.com/user")
            .addHeader("Authorization", "Bearer $token")
            .addHeader("Accept", "application/vnd.github+json")
            .addHeader("User-Agent", "GitStudio/Android")
            .get()
            .build()
        http.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) return ""
            JSONObject(resp.body?.string().orEmpty()).optString("login")
        }
    }.getOrDefault("")


    /** 账号诊断：这个 Token 是谁的、有哪些权限、能不能建仓 */
    data class Account(val login: String, val scopes: String) {
        /** classic token 才带 scope；fine-grained token 这里是空串 */
        val classic: Boolean get() = scopes.isNotBlank()
        val canCreateRepo: Boolean
            get() = scopes.isBlank() || scopes.split(',').map { it.trim() }.contains("repo")
    }

    fun account(token: String): Account {
        val request = Request.Builder()
            .url("https://api.github.com/user")
            .addHeader("Authorization", "Bearer $token")
            .addHeader("Accept", "application/vnd.github+json")
            .addHeader("User-Agent", "GitStudio/Android")
            .get()
            .build()
        http.newCall(request).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (resp.code == 401) throw GitException("Token 无效（401），重新生成一个")
            if (!resp.isSuccessful) throw GitException("读账号失败（HTTP ${resp.code}）")
            val obj = JSONObject(body)
            return Account(
                login = obj.optString("login"),
                scopes = resp.header("x-oauth-scopes").orEmpty()
            )
        }
    }

    /** 在我的账号下建一个空仓库，返回 clone 地址（https） */
    fun createRepo(token: String, name: String, isPrivate: Boolean = true, description: String = ""): String {
        // GitHub 的仓库名只认 ASCII 字母数字和 . _ -，中文/空格/斜杠会让接口 422，
        // 所以先洗一遍；洗完是空的（比如纯中文）就用固定前缀兜底
        val safeName = sanitizeRepoName(name)
        val payload = JSONObject()
            .put("name", safeName)
            .put("private", isPrivate)
            .put("auto_init", false)
            .put("description", description.ifBlank { "由 GitStudio 创建" })
            .toString()
        val request = Request.Builder()
            .url("https://api.github.com/user/repos")
            .addHeader("Authorization", "Bearer $token")
            .addHeader("Accept", "application/vnd.github+json")
            .addHeader("User-Agent", "GitStudio/Android")
            .post(payload.toRequestBody(json))
            .build()
        http.newCall(request).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            when {
                resp.code == 401 -> throw GitException("Token 无效，去设置里重新填一下")
                resp.code == 403 -> throw GitException(
                    "Token 没有建仓权限（403）：classic token 要勾 repo；" +
                        "fine-grained token 要给 Administration 的 Read and write"
                )
                resp.code == 404 -> throw GitException(
                    "这个 Token 建不了仓库（404）：fine-grained token 需要 Administration 权限，" +
                        "或者换成 classic token"
                )
                resp.code == 422 -> throw GitException("仓库名 $safeName 在 GitHub 上已存在或不合规：换个名字，或直接在设置里填已有仓库地址")
                !resp.isSuccessful -> throw GitException("创建仓库失败（HTTP ${resp.code}）：${body.take(160)}")
            }
            val obj = JSONObject(body)
            return obj.optString("clone_url").ifBlank {
                "https://github.com/${obj.optJSONObject("owner")?.optString("login")}/$safeName.git"
            }
        }
    }

    /** Fork 一个仓库到我的账号，返回 fork 后的 https 地址 */
    fun fork(token: String, owner: String, repo: String): String {
        val ownerRepo = "$owner/$repo"
        val request = Request.Builder()
            .url("https://api.github.com/repos/$ownerRepo/forks")
            .addHeader("Authorization", "Bearer $token")
            .addHeader("Accept", "application/vnd.github+json")
            .addHeader("User-Agent", "GitStudio/Android")
            .post("{}".toRequestBody(json))
            .build()
        http.newCall(request).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (resp.code == 401) throw GitException("Token 无效，无法 Fork")
            if (resp.code == 403) throw GitException("Token 权限不足，需要 repo 权限")
            if (resp.code == 404) throw GitException("仓库不存在，或者你没有访问权限")
            if (!resp.isSuccessful) throw GitException("Fork 失败（HTTP ${resp.code}）")
            val obj = JSONObject(body)
            return obj.optString("clone_url").ifBlank {
                "https://github.com/${obj.optJSONObject("owner")?.optString("login")}/${obj.optString("name")}.git"
            }
        }
    }

    // ------------------------------------------------------------------
    // Actions：远程构建
    // ------------------------------------------------------------------

    /** 一次 Actions 运行。status=running/queued/completed，conclusion 只有跑完才有 */
    data class CiRun(
        val id: Long,
        val name: String,
        val number: Int,
        val status: String,
        val conclusion: String?,
        val branch: String,
        val event: String,
        val url: String,
        val createdAt: String
    )

    data class RepoProbe(
        val code: Int,
        val body: String,
        val privateRepo: Boolean,
        val defaultBranch: String
    )

    /** 原样请求一条 API 路径，把状态码和正文都交回来（终端里用） */
    fun rawGet(token: String, path: String): Pair<Int, String> {
        val url = if (path.startsWith("http")) path else "https://api.github.com" + if (path.startsWith("/")) path else "/$path"
        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $token")
            .addHeader("Accept", "application/vnd.github+json")
            .addHeader("User-Agent", "GitStudio/Android")
            .get()
            .build()
        return http.newCall(request).execute().use { resp -> resp.code to resp.body?.string().orEmpty() }
    }

    /** 语义化的仓库探针：不抛异常，把 200/404/403 都交回来 */
    fun repoProbe(token: String, owner: String, repo: String): RepoProbe {
        val (code, body) = rawGet(token, "/repos/$owner/$repo")
        val obj = runCatching { JSONObject(body) }.getOrNull()
        return RepoProbe(
            code = code,
            body = if (code == 200) "" else body,
            privateRepo = obj?.optBoolean("private", false) ?: false,
            defaultBranch = obj?.optString("default_branch").orEmpty()
        )
    }

    /** 任意方法 + 可选 JSON 体，终端 gh api 用 */
    fun rawCall(token: String, method: String, path: String, jsonBody: String? = null): Pair<Int, String> {
        val url = if (path.startsWith("http")) path else "https://api.github.com" + if (path.startsWith("/")) path else "/$path"
        val builder = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $token")
            .addHeader("Accept", "application/vnd.github+json")
            .addHeader("User-Agent", "GitStudio/Android")
        val body = (jsonBody ?: "").toRequestBody("application/json".toMediaType())
        when (method.uppercase()) {
            "POST" -> builder.post(body)
            "PUT" -> builder.put(body)
            "PATCH" -> builder.patch(body)
            "DELETE" -> builder.delete()
            else -> builder.get()
        }
        return http.newCall(builder.build()).execute().use { resp -> resp.code to resp.body?.string().orEmpty() }
    }

    fun rawDelete(token: String, path: String): Pair<Int, String> = rawCall(token, "DELETE", path)

    private fun apiGet(token: String, path: String): JSONObject {
        val request = Request.Builder()
            .url("https://api.github.com$path")
            .addHeader("Authorization", "Bearer $token")
            .addHeader("Accept", "application/vnd.github+json")
            .addHeader("User-Agent", "GitStudio/Android")
            .get()
            .build()
        http.newCall(request).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            when {
                resp.code == 401 -> throw GitException("Token 无效，去设置里重新填一下")
                resp.code == 403 -> throw GitException("没有权限（403）：Token 可能缺少 workflow 或 repo 权限")
                resp.code == 404 -> throw GitException("仓库或 Actions 不存在（404）")
                !resp.isSuccessful -> throw GitException("请求失败（HTTP ${resp.code}）")
            }
            return JSONObject(body)
        }
    }

    /** 最近的构建记录，最多 8 条 */
    fun ciRuns(token: String, owner: String, repo: String): List<CiRun> {
        val obj = apiGet(token, "/repos/$owner/$repo/actions/runs?per_page=8")
        val arr = obj.optJSONArray("workflow_runs") ?: return emptyList()
        val list = ArrayList<CiRun>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            list += CiRun(
                id = o.optLong("id"),
                name = o.optString("name").ifBlank { o.optString("display_title") },
                number = o.optInt("run_number"),
                status = o.optString("status"),
                conclusion = o.optString("conclusion").takeIf { it.isNotBlank() && it != "null" },
                branch = o.optString("head_branch"),
                event = o.optString("event"),
                url = o.optString("html_url"),
                createdAt = o.optString("created_at")
            )
        }
        return list
    }

    /** 手动触发一次构建：先找到 android.yml 的 workflow id，再 dispatch */
    fun ciDispatch(token: String, owner: String, repo: String, ref: String): String {
        val wf = apiGet(token, "/repos/$owner/$repo/actions/workflows")
        val arr = wf.optJSONArray("workflows") ?: throw GitException("这个仓库还没有配置 Actions")
        var id = 0L
        var name = ""
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val path = o.optString("path")
            if (path.endsWith("android.yml") || path.endsWith("android.yaml")) {
                id = o.optLong("id")
                name = o.optString("name")
                break
            }
        }
        if (id == 0L) throw GitException("没找到 .github/workflows/android.yml，先把工作流推上去")
        val request = Request.Builder()
            .url("https://api.github.com/repos/$owner/$repo/actions/workflows/$id/dispatches")
            .addHeader("Authorization", "Bearer $token")
            .addHeader("Accept", "application/vnd.github+json")
            .addHeader("User-Agent", "GitStudio/Android")
            .post(JSONObject().put("ref", ref).toString().toRequestBody(json))
            .build()
        http.newCall(request).execute().use { resp ->
            when {
                resp.code == 401 -> throw GitException("Token 无效，重新登录一下")
                resp.code == 403 -> throw GitException("没有触发构建的权限（403）：Token 需要 workflow 权限")
                resp.code == 404 -> throw GitException("分支 $ref 上还没有这个工作流")
                resp.code == 422 -> throw GitException("分支或参数不对，GitHub 拒绝了这次触发（422）")
                !resp.isSuccessful -> throw GitException("触发失败（HTTP ${resp.code}）")
            }
            return name.ifBlank { "构建" }
        }
    }

    /** 最近一次未过期构建产物的下载地址 */
    fun ciArtifacts(token: String, owner: String, repo: String): String {
        val obj = apiGet(token, "/repos/$owner/$repo/actions/artifacts?per_page=5")
        val arr = obj.optJSONArray("artifacts") ?: return ""
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (!o.optBoolean("expired")) return o.optString("archive_download_url")
        }
        return ""
    }


    fun ciLogTail(token: String, owner: String, repo: String, runId: Long, maxLines: Int = 90): String {
        val request = Request.Builder()
            .url("https://api.github.com/repos/$owner/$repo/actions/runs/$runId/logs")
            .addHeader("Authorization", "Bearer $token")
            .addHeader("Accept", "application/vnd.github+json")
            .addHeader("User-Agent", "GitStudio/Android")
            .get()
            .build()
        http.newCall(request).execute().use { resp ->
            if (resp.code == 404) throw GitException("还没有日志：这次运行可能还在排队，或者已过期")
            if (resp.code == 410) throw GitException("日志已过期，GitHub 只保留 90 天")
            if (!resp.isSuccessful) throw GitException("拉日志失败（HTTP ${resp.code}）")
            val bytes = resp.body?.bytes() ?: throw GitException("日志是空的")
            val lines = ArrayList<String>(400)
            runCatching {
                ZipInputStream(bytes.inputStream()).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory && entry.name.endsWith(".txt", true)) {
                            lines += "── ${entry.name} ──"
                            val sb = StringBuilder()
                            val buf = ByteArray(8192)
                            while (true) {
                                val n = zip.read(buf)
                                if (n <= 0) break
                                sb.append(String(buf, 0, n, Charsets.UTF_8))
                            }
                            sb.toString().lineSequence().forEach { lines += it }
                        }
                        entry = zip.nextEntry
                    }
                }
            }
            if (lines.isEmpty()) throw GitException("日志解不开，去网页看完整版吧")
            return lines.takeLast(maxLines).joinToString("\n")
        }
    }

    /** 下载最近一次未过期构建的产物（zip，里面就是 APK），返回落盘文件 */
    fun ciDownloadArtifact(token: String, owner: String, repo: String, destDir: File): File {
        val obj = apiGet(token, "/repos/$owner/$repo/actions/artifacts?per_page=10")
        val arr = obj.optJSONArray("artifacts") ?: throw GitException("这个仓库还没有构建产物")
        var url = ""
        var name = ""
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optBoolean("expired")) continue
            url = o.optString("archive_download_url")
            name = o.optString("name").ifBlank { "artifact" }
            break
        }
        if (url.isBlank()) throw GitException("产物都过期了，重新构建一次")
        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $token")
            .addHeader("User-Agent", "GitStudio/Android")
            .get()
            .build()
        http.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) throw GitException("下载产物失败（HTTP ${resp.code}）")
            destDir.mkdirs()
            val safe = name.replace(Regex("[^A-Za-z0-9._-]"), "-").ifBlank { "artifact" }
            val file = File(destDir, "$safe.zip")
            resp.body?.byteStream()?.use { input ->
                file.outputStream().use { out -> input.copyTo(out) }
            } ?: throw GitException("产物是空的")
            if (file.length() <= 0) throw GitException("产物下载为空，稍后再试")
            return file
        }
    }

}

fun parseGitHubSlug(url: String): Pair<String, String>? {
    val cleaned = url.trim().trimEnd('/').removeSuffix(".git")
    val marker = "github.com/"
    val idx = cleaned.indexOf(marker)
    if (idx < 0) return null
    val parts = cleaned.substring(idx + marker.length).split("/").filter { it.isNotBlank() }
    if (parts.size < 2) return null
    return parts[0] to parts[1]
}
