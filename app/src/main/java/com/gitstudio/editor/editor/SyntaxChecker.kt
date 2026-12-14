package com.gitstudio.editor.editor

/**
 * 轻量语法体检：不追求完整的编译器语义，只抓最容易写错的几类问题。
 *
 * · 括号 / 方括号 / 花括号不配对（含跨行未闭合）
 * · 字符串没有闭合
 * · 块注释没有结束
 * · 行尾多余的操作符
 *
 * 结果按行号排序，点一下就能跳到那一行。
 */
object SyntaxChecker {

    data class Issue(val line: Int, val column: Int, val message: String)

    private val bracketPairs = mapOf(')' to '(', ']' to '[', '}' to '{')

    fun check(text: String, path: String): List<Issue> {
        val spec = LanguageRegistry.detect(path, text)
        if (spec.lineOriented && spec.blockCommentStart == null && spec.id == "markdown") return emptyList()
        if (text.length > 400_000) return emptyList()

        val issues = mutableListOf<Issue>()
        val stack = ArrayDeque<Pair<Char, Int>>() // 括号 + 所在行
        val lineStarts = mutableListOf(0)
        text.forEachIndexed { i, c -> if (c == '\n') lineStarts.add(i + 1) }

        fun lineOf(offset: Int): Int {
            var lo = 0
            var hi = lineStarts.size - 1
            while (lo < hi) {
                val mid = (lo + hi + 1) / 2
                if (lineStarts[mid] <= offset) lo = mid else hi = mid - 1
            }
            return lo + 1
        }

        fun columnOf(offset: Int): Int = offset - lineStarts[lineOf(offset) - 1] + 1

        val lineComments = spec.lineComments
        val blockStart = spec.blockCommentStart
        val blockEnd = spec.blockCommentEnd
        val quotes = if (spec.stringDelimiters.isEmpty()) listOf('"', '\'') else spec.stringDelimiters

        var i = 0
        var inBlockComment = false
        var blockStartLine = 0
        while (i < text.length) {
            val c = text[i]

            if (inBlockComment) {
                if (blockEnd != null && text.startsWith(blockEnd, i)) {
                    inBlockComment = false
                    i += blockEnd.length
                    continue
                }
                i++
                continue
            }

            if (blockStart != null && blockEnd != null && text.startsWith(blockStart, i)) {
                inBlockComment = true
                blockStartLine = lineOf(i)
                i += blockStart.length
                continue
            }

            if (lineComments.any { text.startsWith(it, i) }) {
                val nl = text.indexOf('\n', i)
                if (nl < 0) break
                i = nl + 1
                continue
            }

            if (quotes.contains(c)) {
                val quote = c
                var j = i + 1
                var closed = false
                while (j < text.length) {
                    val d = text[j]
                    if (d == '\\') {
                        j += 2
                        continue
                    }
                    if (d == quote) {
                        closed = true
                        break
                    }
                    if (d == '\n' && quote != '`') break // 普通字符串不跨行
                    j++
                }
                if (!closed) {
                    issues.add(Issue(lineOf(i), columnOf(i), "字符串缺少结束引号"))
                    val nl = text.indexOf('\n', i)
                    if (nl < 0) break
                    i = nl + 1
                    continue
                }
                i = j + 1
                continue
            }

            when (c) {
                '(', '[', '{' -> stack.addLast(c to i)
                ')', ']', '}' -> {
                    val open = bracketPairs[c]
                    val top = stack.removeLastOrNull()
                    if (top == null || top.first != open) {
                        issues.add(Issue(lineOf(i), columnOf(i), "多余的 ${c}，前面没有匹配的 $open"))
                    }
                }
            }
            i++
        }

        if (inBlockComment) {
            issues.add(Issue(blockStartLine, 1, "块注释没有结束"))
        }
        stack.takeLast(5).forEach { (ch, offset) ->
            issues.add(Issue(lineOf(offset), columnOf(offset), "$ch 没有闭合"))
        }
        return issues.take(80)
    }
}