package com.gitstudio.editor.data

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * 终端命令别名。手机上敲 `git status` 太多，直接 `alias st git status` 之后就只打 `st`。
 * 存在 files/command_aliases.json，跨进程保留。
 */
class AliasStore(context: Context) {

    private val file = File(context.filesDir, "command_aliases.json")

    private fun read(): JSONObject = runCatching {
        if (file.exists()) JSONObject(file.readText()) else JSONObject()
    }.getOrDefault(JSONObject())

    fun all(): Map<String, String> {
        val obj = read()
        val out = linkedMapOf<String, String>()
        obj.keys().forEach { k -> out[k] = obj.optString(k) }
        return out
    }

    fun get(name: String): String? = read().optString(name).takeIf { it.isNotBlank() }

    fun put(name: String, value: String) {
        if (name.isBlank() || value.isBlank()) return
        val obj = read()
        obj.put(name.trim(), value.trim())
        runCatching { file.writeText(obj.toString(2)) }
    }

    fun remove(name: String) {
        val obj = read()
        if (!obj.has(name)) return
        obj.remove(name)
        runCatching { file.writeText(obj.toString(2)) }
    }
}