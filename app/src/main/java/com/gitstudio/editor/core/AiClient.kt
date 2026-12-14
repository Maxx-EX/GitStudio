package com.gitstudio.editor.core

import com.gitstudio.editor.data.AiConfig
import com.gitstudio.editor.data.GitException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * OpenAI 兼容的 Chat Completions 客户端。
 * 只依赖 HTTPS + JSON，不绑定具体厂商，换 baseUrl 即可接 DeepSeek / Moonshot / Ollama。
 *
 * 稳定性处理：
 * 1. 429 / 5xx / 网络抖动自动重试两次，退避 0.6s、1.2s；
 * 2. 4xx（密钥、地址、模型名错误）不重试，直接把可读原因抛给界面；
 * 3. 送入上下文按字符预算裁剪，避免超长请求被服务端拒绝。
 */
class AiClient {

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private class HttpError(val code: Int, val body: String) : Exception("HTTP $code")

    fun chat(cfg: AiConfig, messages: List<Pair<String, String>>): String {
        if (cfg.key.isBlank()) throw GitException("还没有配置密钥")
        if (cfg.baseUrl.isBlank()) throw GitException("还没有填写接口地址")

        val endpoint = cfg.baseUrl.trimEnd('/').let {
            if (it.endsWith("/chat/completions")) it else "$it/chat/completions"
        }
        val payload = buildPayload(cfg, messages)

        var last: Exception? = null
        for (attempt in 0..2) {
            if (attempt > 0) runCatching { Thread.sleep(600L * attempt) }
            try {
                return requestOnce(endpoint, cfg, payload)
            } catch (e: HttpError) {
                last = e
                if (e.code !in retryableCodes) throw GitException(friendly(e.code, e.body))
            } catch (e: IOException) {
                last = e
                val timeout = e is java.net.SocketTimeoutException
                if (timeout && attempt == 2) throw GitException("请求超时，检查网络，或换一个响应更快的模型")
            }
        }
        val reason = last?.message ?: "未知错误"
        throw GitException("请求失败：$reason")
    }

    private fun buildPayload(cfg: AiConfig, messages: List<Pair<String, String>>): String {
        var budget = 24000
        val trimmed = messages.map { (role, content) ->
            val room = (budget * if (role == "system") 1 else 3) / 4
            val text = content.take(room.coerceAtLeast(1200))
            budget -= text.length
            role to text
        }
        return JSONObject().apply {
            put("model", cfg.model.ifBlank { "gpt-4o-mini" })
            put("messages", JSONArray().apply {
                trimmed.forEach {
                    put(JSONObject().put("role", it.first).put("content", it.second))
                }
            })
            put("temperature", 0.2)
            put("stream", false)
        }.toString()
    }

    private fun requestOnce(endpoint: String, cfg: AiConfig, payload: String): String {
        val request = Request.Builder()
            .url(endpoint)
            .addHeader("Authorization", "Bearer ${cfg.key}")
            .addHeader("User-Agent", "GitStudio/Android")
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()

        http.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw HttpError(response.code, body)
            val content = runCatching {
                JSONObject(body).getJSONArray("choices")
                    .getJSONObject(0).getJSONObject("message")
                    .getString("content")
            }.getOrNull()
            if (content.isNullOrBlank()) {
                val apiError = runCatching {
                    JSONObject(body).getJSONObject("error").optString("message")
                }.getOrNull()
                throw GitException(apiError?.takeIf { it.isNotBlank() }?.let { "模型返回为空：${it.take(120)}" }
                    ?: "模型没有返回内容，检查模型名是否正确")
            }
            return content.trim()
        }
    }

    private fun friendly(code: Int, body: String): String {
        val detail = runCatching {
            JSONObject(body).getJSONObject("error").optString("message")
        }.getOrNull().orEmpty().take(120)
        val base = when (code) {
            400 -> "请求被拒绝（400），可能是模型名或参数不对"
            401, 403 -> "密钥无效或没有权限（$code）"
            404 -> "接口地址或模型不存在（404），确认地址以 /v1 结尾"
            429 -> "请求太频繁或额度用尽（429）"
            in 500..599 -> "服务端暂时不可用（$code）"
            else -> "请求失败（$code）"
        }
        return if (detail.isBlank()) base else "$base：$detail"
    }

    /** 连通性测试：返回模型自报的一句话 */
    fun ping(cfg: AiConfig): String = chat(
        cfg,
        listOf("system" to "你是连通性检测助手。", "user" to "只回复两个字：可用")
    )

    private companion object {
        val retryableCodes = setOf(408, 429, 500, 502, 503, 504)
    }
}
