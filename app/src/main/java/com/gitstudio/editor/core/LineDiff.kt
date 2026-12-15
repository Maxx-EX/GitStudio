package com.gitstudio.editor.core

/**
 * 极简行级差异：只做「公共前后缀剥离 + 中间整段替换」，
 * 够用来在写入前给人看清会新增/删除哪些行，不追求逐行对齐的最优解。
 */
object LineDiff {

    data class Change(val added: Int, val removed: Int, val lines: List<Pair<Char, String>>)

    fun diff(old: String, new: String, maxLines: Int = 160): Change {
        val a = old.split('\n')
        val b = new.split('\n')

        var start = 0
        while (start < a.size && start < b.size && a[start] == b[start]) start++

        var endA = a.size - 1
        var endB = b.size - 1
        while (endA >= start && endB >= start && a[endA] == b[endB]) {
            endA--
            endB--
        }

        val removedLines = if (endA >= start) a.subList(start, endA + 1) else emptyList()
        val addedLines = if (endB >= start) b.subList(start, endB + 1) else emptyList()

        val out = mutableListOf<Pair<Char, String>>()
        removedLines.take(maxLines).forEach { out += '-' to it }
        addedLines.take(maxLines).forEach { out += '+' to it }
        if (removedLines.size + addedLines.size > maxLines) {
            out += ' ' to "… 共 ${removedLines.size} 删 / ${addedLines.size} 增，仅显示前 $maxLines 行"
        }
        return Change(addedLines.size, removedLines.size, out)
    }
}
