package com.gitstudio.editor.core

import com.gitstudio.editor.data.AiConfig
import com.gitstudio.editor.data.GitException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * OpenAI 兼容的 Chat Completions 客户端。
 * 只依赖 HTTPS + JSON，不绑定具体厂商，换 baseUrl 即可接 DeepSeek / Moonshot / Ollama。
 */
class AiClient {

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    fun chat(cfg: AiConfig, messages: List<Pair<String, String>>): String {
        if (cfg.key.isBlank()) throw GitException("还没有配置密钥")

        val payload = JSONObject().apply {
            put("model", cfg.model)
            put("messages", JSONArray().apply {
                messages.forEach {
                    put(JSONObject().put("role", it.first).put("content", it.second))
                }
            })
            put("temperature", 0.2)
            put("stream", false)
        }

        val request = Request.Builder()
            .url(cfg.baseUrl.trimEnd('/') + "/chat/completions")
            .addHeader("Authorization", "Bearer ${cfg.key}")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        http.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw GitException("AI 请求失败（${response.code}）：${body.take(200)}")
            }
            val content = runCatching {
                JSONObject(body).getJSONArray("choices")
                    .getJSONObject(0).getJSONObject("message")
                    .getString("content")
            }.getOrNull()
            if (content.isNullOrBlank()) throw GitException("AI 没有返回内容，检查模型名是否正确")
            return content.trim()
        }
    }

    /** 连通性测试：返回模型自报的一句话 */
    fun ping(cfg: AiConfig): String = chat(
        cfg,
        listOf("system" to "你是连通性检测助手。", "user" to "只回复两个字：可用")
    )
}