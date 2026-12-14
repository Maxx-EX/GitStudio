package com.gitstudio.editor.core

import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * 应用自更新检查：读 GitHub Releases 的最新发行版，和本地 versionName 比较。
 * 只做「发现 + 跳转下载」，不在应用内静默装包，避免被系统拦下。
 */
data class AppUpdate(
    val version: String,
    val notes: String,
    val pageUrl: String,
    val apkUrl: String?
)

class UpdateChecker(private val repo: String = "Maxx-EX/GitStudio") {

    private val http = okhttp3.OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    fun latest(currentVersion: String, token: String = ""): AppUpdate? {
        val request = okhttp3.Request.Builder()
            .url("https://api.github.com/repos/$repo/releases/latest")
            .addHeader("Accept", "application/vnd.github+json")
            .addHeader("User-Agent", "GitStudio-Android")
            .apply { if (token.isNotBlank()) addHeader("Authorization", "Bearer $token") }
            .get()
            .build()

        val body = try {
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    if (response.code == 404) return null // 还没有发布过，不提示
                    throw IOException("检查更新失败（HTTP ${response.code}）")
                }
                response.body?.string().orEmpty()
            }
        } catch (e: IOException) {
            throw e
        }

        val json = JSONObject(body)
        val tag = json.optString("tag_name").removePrefix("v").removePrefix("V")
        if (tag.isBlank()) return null
        if (compare(tag, currentVersion) <= 0) return null

        val apk = json.optJSONArray("assets")?.let { arr ->
            (0 until arr.length())
                .map { arr.getJSONObject(it) }
                .firstOrNull { it.optString("name").endsWith(".apk", true) }
                ?.optString("browser_download_url")
        }
        return AppUpdate(
            version = tag,
            notes = json.optString("body").take(600),
            pageUrl = json.optString("html_url"),
            apkUrl = apk
        )
    }

    private fun compare(a: String, b: String): Int {
        val pa = a.split(".", "-").mapNotNull { it.toIntOrNull() }
        val pb = b.split(".", "-").mapNotNull { it.toIntOrNull() }
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return 0
    }
}