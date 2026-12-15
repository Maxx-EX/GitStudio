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
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private class HttpError(
        val code: Int,
        val body: String,
        val retryAfterMs: Long = 0L
    ) : Exception("HTTP $code")

    fun chat(
        cfg: AiConfig,
        messages: List<Pair<String, String>>,
        budgetChars: Int = 600_000
    ): String {
        if (cfg.key.isBlank()) throw GitException("还没有配置密钥")
        if (cfg.baseUrl.isBlank()) throw GitException("还没有填写接口地址")

        val endpoint = cfg.baseUrl.trimEnd('/').let {
            if (it.endsWith("/chat/completions")) it else "$it/chat/completions"
        }
        val payload = buildPayload(cfg, messages, budgetChars)

        var last: Exception? = null
        val maxAttempts = 4
        for (attempt in 0 until maxAttempts) {
            if (attempt > 0) {
                val wait = if (last is HttpError && last.retryAfterMs > 0) {
                    last.retryAfterMs
                } else {
                    700L * (1L shl (attempt - 1))
                }
                runCatching { Thread.sleep(wait.coerceAtMost(15_000L)) }
            }
            try {
                return requestOnce(endpoint, cfg, payload)
            } catch (e: HttpError) {
                last = e
                if (e.code !in retryableCodes) throw GitException(friendly(e.code, e.body))
            } catch (e: IOException) {
                last = e
                if (attempt == maxAttempts - 1) {
                    val reason = if (e is java.net.SocketTimeoutException)
                        "请求超时（已重试 $maxAttempts 次），检查网络，或换一个响应更快的模型"
                    else "网络异常（已重试 $maxAttempts 次）：${e.message ?: "连接失败"}"
                    throw GitException(reason)
                }
            }
        }
        val reason = last?.message ?: "未知错误"
        throw GitException("请求失败：$reason")
    }

    /**
     * 组装请求体。以前这里把内容硬裁到 2.4 万字符，导致「读整个项目」塞进去的正文
     * 全被截掉，模型其实一个字都没看到。现在按 [budgetChars] 顺序分配，只裁尾部。
     */
    /**
     * 流式请求：边收边回调 [onDelta]，最后返回完整文本。
     * 网关不支持 SSE 时（返回整段 JSON），自动退回一次性解析，不会失败。
     */
    fun chatStream(
        cfg: AiConfig,
        messages: List<Pair<String, String>>,
        budgetChars: Int = 600_000,
        onDelta: (String) -> Unit
    ): String {
        if (cfg.key.isBlank()) throw GitException("还没有配置密钥")
        if (cfg.baseUrl.isBlank()) throw GitException("还没有填写接口地址")

        val endpoint = cfg.baseUrl.trimEnd('/').let {
            if (it.endsWith("/chat/completions")) it else "$it/chat/completions"
        }
        val payload = buildPayload(cfg, messages, budgetChars, stream = true)
        val request = Request.Builder()
            .url(endpoint)
            .addHeader("Authorization", "Bearer ${cfg.key}")
            .addHeader("Accept", "text/event-stream")
            .addHeader("User-Agent", "GitStudio/Android")
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()

        try {
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val body = response.body?.string().orEmpty()
                    throw GitException(friendly(response.code, body))
                }
                val source = response.body?.source() ?: throw GitException("服务端没有返回内容")
                val out = StringBuilder()
                val raw = StringBuilder()
                var sawSse = false
                while (true) {
                    val line = source.readUtf8Line() ?: break
                    if (line.isBlank()) continue
                    if (!line.startsWith("data:")) {
                        raw.append(line).append('\n')
                        continue
                    }
                    sawSse = true
                    val data = line.removePrefix("data:").trim()
                    if (data == "[DONE]") break
                    val delta = runCatching {
                        JSONObject(data).getJSONArray("choices")
                            .getJSONObject(0).optJSONObject("delta")
                            ?.optString("content").orEmpty()
                    }.getOrDefault("")
                    if (delta.isNotEmpty()) {
                        out.append(delta)
                        onDelta(delta)
                    }
                }
                if (out.isNotEmpty()) return sanitize(out.toString().trim())
                // 不支持 SSE：整段 JSON 兜底
                val body = raw.toString()
                val content = runCatching {
                    JSONObject(body).getJSONArray("choices")
                        .getJSONObject(0).getJSONObject("message")
                        .getString("content")
                }.getOrNull()
                if (!content.isNullOrBlank()) {
                    onDelta(content)
                    return sanitize(content.trim())
                }
                throw GitException(
                    if (sawSse) "模型没有返回内容，换个模型试试" else "服务端返回格式不认识，检查接口地址"
                )
            }
        } catch (e: HttpError) {
            throw GitException(friendly(e.code, e.body))
        } catch (e: IOException) {
            throw GitException("流式连接断了：${e.message ?: "网络异常"}，重试一次试试")
        }
    }

    private fun buildPayload(
        cfg: AiConfig,
        messages: List<Pair<String, String>>,
        budgetChars: Int,
        stream: Boolean = false
    ): String {
        // 上下文「不限制」的实际做法：不再从第一条开始硬裁（那样最先丢掉的恰好是
        // 用户刚提的需求）。改成从最新一条往前装，超长时只丢最早的历史，
        // 最近一轮永远完整保留。
        val hardCap = budgetChars.coerceIn(8_000, 900_000)
        val kept = ArrayList<Pair<String, String>>(messages.size)
        var used = 0
        var dropped = 0
        var index = messages.lastIndex
        while (index >= 0) {
            val (role, content) = messages[index]
            val newest = kept.isEmpty()
            val remain = hardCap - used
            if (!newest && remain <= 240) {
                dropped = index + 1
                break
            }
            val text = if (newest || content.length <= remain) content
            else content.take(remain) + "\n…（这条较早的消息被截短，最新的内容完整保留）"
            kept.add(role to text)
            used += text.length
            index--
        }
        val trimmed = kept.asReversed().toMutableList()
        if (dropped > 0) {
            trimmed.add(0, "system" to "（更早的 $dropped 条对话已省略，本次请求仍需基于最新需求回答）")
        }
        return JSONObject().apply {
            put("model", cfg.model.ifBlank { "gpt-4o-mini" })
            put("messages", JSONArray().apply {
                trimmed.forEach {
                    put(JSONObject().put("role", it.first).put("content", it.second))
                }
            })
            put("temperature", 0.2)
            put("stream", stream)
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
            if (!response.isSuccessful) {
                // 服务端给了 Retry-After 就按它的时间来，别硬退避
                val retryAfter = response.header("Retry-After")
                    ?.trim()
                    ?.toLongOrNull()
                    ?.times(1000L)
                    ?.coerceAtMost(20_000L)
                throw HttpError(response.code, body, retryAfter ?: 0L)
            }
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
            return sanitize(content.trim())
        }
    }

    /**
     * 有些网关会把错误塞进 content 里返回（HTTP 200 + 错误文本），
     * 直接显示就是一坨 trace_id。这里统一拦掉，换成能看懂的一句话。
     */
    private fun sanitize(raw: String): String {
        val lowered = raw.lowercase()
        val suspicious = raw.startsWith("{") && raw.contains("\"error\"") ||
            lowered.contains("rate_limit_exceeded") ||
            lowered.contains("insufficient_quota") ||
            lowered.contains("invalid_api_key")
        if (!suspicious) return raw

        val rate = lowered.contains("rate_limit") || lowered.contains("insufficient_quota")
        if (rate) throw GitException(
            "这个模型现在限流了。等十几秒再点「重试上一次」，或者在设置里换一个模型、降低提问频率。"
        )
        if (lowered.contains("invalid_api_key")) throw GitException("密钥无效，去设置里重新填一下。")
        throw GitException("服务端返回了错误，稍后重试；一直这样就换模型或检查接口地址。")
    }

    private fun friendly(code: Int, body: String): String {
        val json = runCatching { JSONObject(body) }.getOrNull()
        val err = json?.optJSONObject("error")
        val type = err?.optString("type").orEmpty() + err?.optString("code").orEmpty()
        val rawDetail = err?.optString("message").orEmpty()
        // 服务端有时把 trace_id、内部域名塞进 message，原样显示对用户没有意义
        val detail = rawDetail
            .takeIf { it.isNotBlank() && !it.contains("trace_id") && !it.contains("type:") && it.length <= 120 }
            .orEmpty()

        val rateLimited = type.contains("rate_limit", true) ||
            code == 429 || code == 412 || code == 503
        if (rateLimited) {
            return "这个模型现在限流了（$code）。等十几秒再点「重试上一次」，" +
                "或者在设置里换一个模型/降低提问频率。"
        }

        val base = when (code) {
            400 -> "请求被拒绝（400），检查模型名和参数"
            401 -> "密钥无效（401）。到设置里重新粘贴一次 API Key，注意不要带空格。"
            403 -> "密钥有效但被拒绝（403）。可能是额度用完或该模型未开通，换个模型试试。"
            404 -> "接口地址或模型不存在（404），确认地址以 /v1 结尾"
            413 -> "内容太长被拒绝（413），换个更小的文件试试"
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
        val retryableCodes = setOf(408, 412, 429, 500, 502, 503, 504)
    }
}
