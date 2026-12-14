package com.gitstudio.editor.core

/**
 * AI 给出的文件级改动计划。
 *
 * 约定一种模型一定能写对的格式：每个改动一个带类型的围栏
 *
 * ```file:create app/src/main/java/.../Foo.kt
 * 文件内容
 * ```
 *
 * 动作只有 create / modify / delete 三种，路径相对仓库根。
 */
data class FileOp(
    val action: OpAction,
    val path: String,
    val content: String = ""
) {
    val isDelete: Boolean get() = action == OpAction.DELETE
    val lineCount: Int get() = if (content.isBlank()) 0 else content.lines().size
}

enum class OpAction(val label: String) {
    CREATE("新增"),
    MODIFY("修改"),
    DELETE("删除")
}

object PatchParser {

    private val header = Regex("""^```+\s*file\s*:\s*(create|modify|update|delete|new)\s+(.+?)\s*$""", RegexOption.IGNORE_CASE)

    fun parse(raw: String): List<FileOp> {
        val ops = mutableListOf<FileOp>()
        val lines = raw.lines()
        var i = 0
        while (i < lines.size) {
            val m = header.find(lines[i].trim())
            if (m == null) {
                i++
                continue
            }
            val action = when (m.groupValues[1].lowercase()) {
                "create", "new" -> OpAction.CREATE
                "delete" -> OpAction.DELETE
                else -> OpAction.MODIFY
            }
            val path = m.groupValues[2].trim().trim('`', '"', '\'')
            i++
            val body = StringBuilder()
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                body.appendLine(lines[i])
                i++
            }
            i++ // 跳过收尾的 ```
            if (path.isBlank()) continue
            ops += FileOp(
                action = action,
                path = path.trimStart('/'),
                content = if (action == OpAction.DELETE) "" else body.toString().trimEnd('\n') + "\n"
            )
        }
        return ops
    }

    /** 模型忘了用围栏时，至少把「文件：xxx」这种行提示出来，避免界面空白 */
    fun peekPaths(raw: String, limit: Int = 8): List<String> =
        Regex("""(?:文件|路径|path)\s*[:：]\s*([\w./\-]+)""", RegexOption.IGNORE_CASE)
            .findAll(raw)
            .map { it.groupValues[1] }
            .distinct()
            .take(limit)
            .toList()
}