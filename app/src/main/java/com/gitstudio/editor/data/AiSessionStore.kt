package com.gitstudio.editor.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** 一段独立的助手对话（一条会话 = 一个页面）。 */
data class AiSession(
    val id: String,
    val title: String,
    val updatedAt: Long,
    val messages: List<AiBubble>
) {
    val count: Int get() = messages.count { it.role == "user" }
}

/**
 * 对话持久化：所有会话写在 filesDir/ai_sessions.json。
 * 升级安装时 filesDir 不会被清空，所以跨版本能保留；
 * 数据版本由 DataMigrator 统一兜底，格式变化时做字段补齐。
 */
class AiSessionStore(context: Context) {

    private val file = File(context.filesDir, "ai_sessions.json")
    private val maxSessions = 40
    private val maxMessages = 200

    fun load(): List<AiSession> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText())
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val msgs = o.optJSONArray("messages") ?: JSONArray()
                val list = (0 until msgs.length()).mapNotNull { j ->
                    val m = msgs.optJSONObject(j) ?: return@mapNotNull null
                    AiBubble(
                        role = m.optString("role", "assistant"),
                        text = m.optString("text"),
                        tag = m.optString("tag")
                    )
                }
                AiSession(
                    id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                    title = o.optString("title", "未命名对话"),
                    updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                    messages = list
                )
            }
        }.getOrDefault(emptyList())
            .sortedByDescending { it.updatedAt }
            .take(maxSessions)
    }

    fun save(sessions: List<AiSession>) {
        val arr = JSONArray()
        sessions.sortedByDescending { it.updatedAt }.take(maxSessions).forEach { s ->
            arr.put(JSONObject().apply {
                put("id", s.id)
                put("title", s.title)
                put("updatedAt", s.updatedAt)
                put("messages", JSONArray().apply {
                    s.messages.takeLast(maxMessages).forEach { b ->
                        put(JSONObject().apply {
                            put("role", b.role)
                            put("text", b.text)
                            put("tag", b.tag)
                        })
                    }
                })
            })
        }
        runCatching { file.writeText(arr.toString()) }
    }
}