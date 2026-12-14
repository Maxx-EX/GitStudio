package com.gitstudio.editor.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight

/**
 * 通用词法高亮引擎。
 *
 * 设计要点：
 * · 规则全部来自 [LanguageRegistry]，新增语言不改引擎
 * · 单次线性扫描，不做正则回溯，长文件也不会卡输入
 * · 注释 / 字符串 / 数字 / 关键字 / 类型 / 注解 / 预处理 / 标签 分层着色
 */
object SyntaxHighlighter {

    private class Palette(dark: Boolean) {
        val keyword = if (dark) Color(0xFFA9B6E8) else Color(0xFF3D5391)
        val type = if (dark) Color(0xFF9CCBD0) else Color(0xFF2C666D)
        val string = if (dark) Color(0xFFB2CDA2) else Color(0xFF476B3F)
        val comment = if (dark) Color(0xFF7C8894) else Color(0xFF8A939D)
        val number = if (dark) Color(0xFFE0BC88) else Color(0xFF8A5A1E)
        val annotation = if (dark) Color(0xFFD0AED6) else Color(0xFF77568C)
        val function = if (dark) Color(0xFFB4CDE6) else Color(0xFF2B5E8F)
        val tag = if (dark) Color(0xFF9CC0E0) else Color(0xFF31547A)
        val attr = if (dark) Color(0xFFD6B697) else Color(0xFF7A5426)
        val preproc = if (dark) Color(0xFFD2AF98) else Color(0xFF7B5233)
        val punct = if (dark) Color(0xFF8E98A4) else Color(0xFF9AA3AD)
        val op = if (dark) Color(0xFFC9A9B8) else Color(0xFF8C5C74)
        val todo = if (dark) Color(0xFFE4B072) else Color(0xFFB0651C)
    }

    fun highlight(text: String, path: String, dark: Boolean): AnnotatedString {
        if (text.isEmpty()) return AnnotatedString("")
        if (text.length > 300_000) return AnnotatedString(text)

        val spec = LanguageRegistry.detect(path, text)
        val palette = Palette(dark)

        return buildAnnotatedString {
            append(text)
            when {
                spec.id == "markdown" -> highlightMarkdown(text, palette)
                spec.markup -> highlightMarkup(text, spec, palette)
                spec.css -> highlightCss(text, palette)
                else -> highlightCode(text, spec, palette)
            }
        }
    }

    // ------------------------------------------------------------------
    // 通用代码
    // ------------------------------------------------------------------

    private fun AnnotatedString.Builder.highlightCode(
        text: String,
        spec: LanguageSpec,
        palette: Palette
    ) {
        val n = text.length
        var i = 0

        while (i < n) {
            val c = text[i]

            // 行注释
            val lineToken = spec.lineComments.firstOrNull { token ->
                token.isNotEmpty() && text.startsWith(token, i)
            }
            if (lineToken != null) {
                val end = text.indexOf('\n', i).let { if (it < 0) n else it }
                addStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic), i, end)
                markTodos(text, i, end, palette)
                i = end
                continue
            }

            // 块注释
            val blockStart = spec.blockCommentStart
            if (blockStart != null && text.startsWith(blockStart, i)) {
                val endToken = spec.blockCommentEnd ?: ""
                val end = if (endToken.isEmpty()) n
                else text.indexOf(endToken, i + blockStart.length)
                    .let { if (it < 0) n else it + endToken.length }
                addStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic), i, end)
                markTodos(text, i, end, palette)
                i = end
                continue
            }

            // 预处理指令（C 家族 #include / #define ...）
            if (spec.preprocessor && c == '#' && atLineStart(text, i)) {
                val end = text.indexOf('\n', i).let { if (it < 0) n else it }
                addStyle(SpanStyle(color = palette.preproc), i, end)
                i = end
                continue
            }

            // 字符串：只认当前语言声明的定界符，反引号仅 JS/TS 放行
            val quoteOk = spec.stringDelimiters.contains(c) ||
                (c == '`' && (spec.id == "js" || spec.id == "ts" || spec.id == "jsx" || spec.id == "tsx"))
            if (quoteOk) {
                val end = scanString(text, i, c)
                addStyle(SpanStyle(color = palette.string), i, end)
                i = end
                continue
            }

            // 数字
            if (c.isDigit() && !isIdentifierPart(text.getOrNull(i - 1))) {
                var j = i
                while (j < n && (text[j].isLetterOrDigit() || text[j] == '.' ||
                            text[j] == '_' || text[j] == 'x' || text[j] == 'X')
                ) {
                    if (text[j] == '.' && j + 1 < n && !text[j + 1].isDigit()) break
                    j++
                }
                addStyle(SpanStyle(color = palette.number), i, j)
                i = j
                continue
            }

            // 注解 / 指令
            val ann = spec.annotationPrefix
            if (ann != null && c == ann && i + 1 < n && (text[i + 1].isLetter() || text[i + 1] == '_')) {
                var j = i + 1
                while (j < n && (text[j].isLetterOrDigit() || text[j] == '_' || text[j] == ':')) j++
                addStyle(SpanStyle(color = palette.annotation), i, j)
                i = j
                continue
            }

            // 标识符
            if (c.isLetter() || c == '_' || c == '$') {
                var j = i
                while (j < n && (text[j].isLetterOrDigit() || text[j] == '_' || text[j] == '$')) j++
                val word = text.substring(i, j)
                val lookup = if (spec.caseInsensitive) word.lowercase() else word

                val style = when {
                    matches(spec.keywords, lookup, spec.caseInsensitive) ->
                        SpanStyle(color = palette.keyword)
                    matches(spec.types, lookup, spec.caseInsensitive) ->
                        SpanStyle(color = palette.type)
                    isCallSite(text, j) -> SpanStyle(color = palette.function)
                    word.first().isUpperCase() -> SpanStyle(color = palette.type)
                    else -> null
                }
                if (style != null) addStyle(style, i, j)
                i = j
                continue
            }

            // 标点与运算符：让代码骨架更清楚
            if (c in "{}()[];,:" || (c == '.' && !text.getOrNull(i - 1)?.isDigit().orFalse())) {
                addStyle(SpanStyle(color = palette.punct), i, i + 1)
                i++
                continue
            }
            if (c in "+-*/%=!<>&|^~?") {
                var j = i
                while (j < n && text[j] in "+-*/%=!<>&|^~?") j++
                addStyle(SpanStyle(color = palette.op), i, j)
                i = j
                continue
            }

            i++
        }
    }

    private fun Boolean?.orFalse(): Boolean = this == true

    private fun AnnotatedString.Builder.markTodos(text: String, from: Int, to: Int, palette: Palette) {
        var i = from
        while (i < to) {
            val hit = when {
                text.startsWith("TODO", i, ignoreCase = true) -> 4
                text.startsWith("FIXME", i, ignoreCase = true) -> 5
                text.startsWith("XXX", i, ignoreCase = true) -> 3
                else -> 0
            }
            if (hit > 0 && !isIdentifierPart(text.getOrNull(i - 1))) {
                addStyle(SpanStyle(color = palette.todo, fontWeight = FontWeight.SemiBold), i, i + hit)
                i += hit
            } else {
                i++
            }
        }
    }

    private fun matches(set: Set<String>, word: String, caseInsensitive: Boolean): Boolean {
        if (set.isEmpty()) return false
        if (!caseInsensitive) return set.contains(word)
        return set.any { it.equals(word, ignoreCase = true) }
    }

    private fun isIdentifierPart(c: Char?): Boolean =
        c != null && (c.isLetterOrDigit() || c == '_')

    private fun atLineStart(text: String, index: Int): Boolean {
        var i = index - 1
        while (i >= 0) {
            val c = text[i]
            if (c == '\n') return true
            if (c != ' ' && c != '\t') return false
            i--
        }
        return true
    }

    private fun isCallSite(text: String, index: Int): Boolean {
        var i = index
        while (i < text.length && (text[i] == ' ' || text[i] == '\t')) i++
        return i < text.length && text[i] == '('
    }

    private fun scanString(text: String, start: Int, quote: Char): Int {
        val n = text.length
        var i = start + 1

        // Kotlin/Python 三引号
        if (quote == '"' && start + 2 < n && text[start + 1] == '"' && text[start + 2] == '"') {
            i = start + 3
            while (i + 2 < n) {
                if (text[i] == '"' && text[i + 1] == '"' && text[i + 2] == '"') return i + 3
                i++
            }
            return n
        }

        while (i < n) {
            val c = text[i]
            if (c == '\\') {
                i += 2
                continue
            }
            if (c == quote) return i + 1
            if (c == '\n' && quote != '`') return i
            i++
        }
        return n
    }

    // ------------------------------------------------------------------
    // CSS / SCSS / Less
    // ------------------------------------------------------------------

    private fun AnnotatedString.Builder.highlightCss(text: String, palette: Palette) {
        val n = text.length
        var i = 0
        while (i < n) {
            val c = text[i]

            if (text.startsWith("/*", i)) {
                val end = text.indexOf("*/", i + 2).let { if (it < 0) n else it + 2 }
                addStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic), i, end)
                i = end
                continue
            }
            // SCSS / Less 的行注释
            if (text.startsWith("//", i)) {
                val end = text.indexOf('\n', i).let { if (it < 0) n else it }
                addStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic), i, end)
                i = end
                continue
            }
            if (c == '"' || c == '\'') {
                val end = scanString(text, i, c)
                addStyle(SpanStyle(color = palette.string), i, end)
                i = end
                continue
            }
            // 十六进制颜色
            if (c == '#' && i + 1 < n && (text[i + 1].isLetterOrDigit())) {
                var j = i + 1
                while (j < n && text[j].isLetterOrDigit()) j++
                val len = j - i - 1
                if (len == 3 || len == 4 || len == 6 || len == 8) {
                    addStyle(SpanStyle(color = palette.number, fontWeight = FontWeight.Medium), i, j)
                    i = j
                    continue
                }
            }
            // @media / @import / 变量
            if (c == '@' || c == '$') {
                var j = i + 1
                while (j < n && (text[j].isLetterOrDigit() || text[j] == '-' || text[j] == '_')) j++
                addStyle(SpanStyle(color = palette.annotation), i, j)
                i = j
                continue
            }
            if (c.isDigit()) {
                var j = i
                while (j < n && (text[j].isDigit() || text[j] == '.' || text[j].isLetter())) j++
                addStyle(SpanStyle(color = palette.number), i, j)
                i = j
                continue
            }
            if (c.isLetter() || c == '-' || c == '_' || c == '&' || c == '.' || c == '#') {
                var j = i
                while (j < n && (text[j].isLetterOrDigit() || text[j] == '-' || text[j] == '_' ||
                            text[j] == '&' || text[j] == '.' || text[j] == '#' || text[j] == '%')) j++
                // 判断是属性名（后面跟冒号）还是选择器
                var k = j
                while (k < n && (text[k] == ' ' || text[k] == '\t')) k++
                val isProperty = k < n && text[k] == ':' && !text.startsWith("::", k)
                val style = if (isProperty) SpanStyle(color = palette.attr)
                else SpanStyle(color = palette.tag)
                addStyle(style, i, j)
                i = j
                continue
            }
            if (c in "{}()[];:,") {
                addStyle(SpanStyle(color = palette.punct), i, i + 1)
            }
            i++
        }
    }

    // ------------------------------------------------------------------
    // 标记语言（HTML / XML / Vue / SVG）
    // ------------------------------------------------------------------

    private fun AnnotatedString.Builder.highlightMarkup(
        text: String,
        spec: LanguageSpec,
        palette: Palette
    ) {
        val n = text.length
        var i = 0

        while (i < n) {
            // 注释
            if (text.startsWith("<!--", i)) {
                val end = text.indexOf("-->", i).let { if (it < 0) n else it + 3 }
                addStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic), i, end)
                i = end
                continue
            }

            if (text[i] == '<') {
                val end = text.indexOf('>', i).let { if (it < 0) n else it }
                var j = i + 1
                if (j < n && text[j] == '/') j++
                val nameStart = j
                while (j < n && (text[j].isLetterOrDigit() || text[j] == '-' || text[j] == ':' ||
                            text[j] == '_' || text[j] == '.')
                ) j++
                if (j > nameStart) {
                    addStyle(SpanStyle(color = palette.tag, fontWeight = FontWeight.Medium), nameStart, j)
                }

                // 属性名与属性值
                var k = j
                while (k < end) {
                    val c = text[k]
                    if (c == '"' || c == '\'') {
                        val qEnd = text.indexOf(c, k + 1).let { if (it < 0) end else it + 1 }
                        addStyle(SpanStyle(color = palette.string), k, qEnd)
                        k = qEnd
                        continue
                    }
                    if (c.isLetter() || c == '_' || c == ':' || c == '@') {
                        var a = k
                        while (a < end && (text[a].isLetterOrDigit() || text[a] == '-' ||
                                    text[a] == '_' || text[a] == ':' || text[a] == '@')
                        ) a++
                        addStyle(SpanStyle(color = palette.attr), k, a)
                        k = a
                        continue
                    }
                    k++
                }
                i = end + 1
                continue
            }

            i++
        }
    }

    // ------------------------------------------------------------------
    // Markdown
    // ------------------------------------------------------------------

    private fun AnnotatedString.Builder.highlightMarkdown(text: String, palette: Palette) {
        var offset = 0
        for (line in text.split('\n')) {
            val end = offset + line.length
            when {
                line.startsWith("#") -> addStyle(
                    SpanStyle(color = palette.keyword, fontWeight = FontWeight.SemiBold), offset, end
                )
                line.startsWith("```") -> addStyle(
                    SpanStyle(color = palette.comment), offset, end
                )
                line.startsWith(">") -> addStyle(
                    SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic), offset, end
                )
                line.startsWith("- ") || line.startsWith("* ") || line.startsWith("+ ") ->
                    addStyle(SpanStyle(color = palette.tag), offset, end)
                else -> {
                    // 行内代码
                    var i = offset
                    while (i < end) {
                        if (text[i] == '`') {
                            val close = text.indexOf('`', i + 1)
                            if (close in (i + 1) until end) {
                                addStyle(SpanStyle(color = palette.string), i, close + 1)
                                i = close + 1
                                continue
                            }
                        }
                        i++
                    }
                }
            }
            offset = end + 1
        }
    }
}