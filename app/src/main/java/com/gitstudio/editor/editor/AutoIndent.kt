package com.gitstudio.editor.editor

/**
 * 编辑器里最影响手感的两个小动作：回车自动继承缩进（遇到 { ( [ : 再多缩一级）、
 * 打右括号时自动退一级。只在「插入了一个字符」的情况下介入，粘贴/删除完全不碰。
 */
object AutoIndent {

    private const val UNIT = "    "

    fun apply(old: String, new: String, enabled: Boolean): String {
        if (!enabled) return new
        if (new.length != old.length + 1) return new

        // 定位插入点：new 比 old 多一个字符，前缀相同
        var d = 0
        while (d < old.length && old[d] == new.getOrNull(d)) d++
        val inserted = new.getOrNull(d) ?: return new
        if (d > old.length) return new

        return when (inserted) {
            '\n' -> indentOnNewLine(old, new, d)
            '}' -> dedentClose(new, d)
            else -> new
        }
    }

    private fun indentOnNewLine(old: String, new: String, d: Int): String {
        val lineStart = old.lastIndexOf('\n', (d - 1).coerceAtLeast(0)).let { if (it < 0) 0 else it + 1 }
        val prevLine = old.substring(lineStart, d)
        val indent = prevLine.takeWhile { it == ' ' || it == '\t' }
        val trimmed = prevLine.trimEnd()
        val opens = trimmed.endsWith("{") || trimmed.endsWith("(") ||
            trimmed.endsWith("[") || trimmed.endsWith(":")
        val extra = if (opens) UNIT else ""
        val insert = indent + extra
        return new.substring(0, d + 1) + insert + new.substring(d + 1)
    }

    private fun dedentClose(new: String, d: Int): String {
        val lineStart = new.lastIndexOf('\n', (d - 1).coerceAtLeast(0)).let { if (it < 0) 0 else it + 1 }
        val leading = new.substring(lineStart, d)
        if (leading.isEmpty() || leading.any { it != ' ' }) return new
        val remove = minOf(UNIT.length, leading.length)
        if (remove <= 0) return new
        return new.substring(0, lineStart) + new.substring(lineStart + remove)
    }
}
