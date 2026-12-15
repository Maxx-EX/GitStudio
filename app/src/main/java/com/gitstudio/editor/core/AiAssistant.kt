package com.gitstudio.editor.core

import com.gitstudio.editor.data.AiBubble
import com.gitstudio.editor.data.AiConfig
import java.io.File

/**
 * AI 业务封装。
 *
 * 设计原则：
 * 1. 配了密钥走远端模型；没配密钥走本地启发式，功能不会变成死按钮。
 * 2. 远端失败不静默降级，直接把错误抛给 UI，避免「看起来成功了其实是假结果」。
 * 3. 送进去的上下文做长度裁剪，避免一次贴整个仓库把 token 烧穿。
 */
class AiAssistant(private val client: AiClient = AiClient()) {

    // ------------------------------------------------------------------
    // 四个固定动作
    // ------------------------------------------------------------------

    fun commitMessage(cfg: AiConfig, diff: String, files: List<String>, branch: String): String {
        val clipped = clip(diff, 6000)
        if (!cfg.ready) return localCommitMessage(files, clipped)

        val prompt = buildString {
            appendLine("你是资深工程师，正在为一次 Git 提交写说明。")
            appendLine("当前分支：$branch")
            appendLine("改动文件：${files.joinToString("、").ifBlank { "无" }}")
            appendLine("以下是 diff：")
            appendLine(clipped.ifBlank { "（无 diff 文本）" })
        }

        return client.chat(
            cfg,
            listOf(
                "system" to "你只输出提交说明本身，不要解释、不要代码块围栏。" +
                    "格式：第一行是不超过 50 字的摘要（可用 feat/fix/refactor/docs/chore 前缀），" +
                    "空一行后最多三条要点，每条以 - 开头。全部使用中文。",
                "user" to prompt
            )
        ).trim()
    }

    fun explain(cfg: AiConfig, code: String, path: String, language: String): String {
        if (code.isBlank()) return "这个文件还是空的，先写点内容再让我看。"
        val clipped = clip(code, 7000)
        if (!cfg.ready) return localExplain(code, path, language)

        return client.chat(
            cfg,
            listOf(
                "system" to "你是代码讲解员。只根据用户给出的代码回答，不要臆测没出现的实现。" +
                    "用中文，先一句话说这个文件干什么，再分 3-5 条讲关键结构（类型、函数、数据流），" +
                    "最后指出一个值得注意的细节。总长度不超过 320 字。",
                "user" to "文件：$path（$language）\n\n$clipped"
            )
        ).trim()
    }

    fun review(cfg: AiConfig, diff: String, files: List<String>): String {
        if (diff.isBlank()) return "暂存区没有内容，先暂存改动我再审查。"
        val clipped = clip(diff, 7000)
        if (!cfg.ready) return localReview(diff, files)

        return client.chat(
            cfg,
            listOf(
                "system" to "你是严格的代码审查者。基于 diff 找真实问题：逻辑错误、边界条件、" +
                    "资源泄漏、并发风险、安全与隐私、可读性。每条给出「问题 - 位置 - 建议」。" +
                    "没有明显问题时直接说没有，不要为了凑数编造。中文，最多 5 条，总长不超过 400 字。",
                "user" to "改动文件：${files.joinToString("、")}\n\n$clipped"
            )
        ).trim()
    }

    fun readme(cfg: AiConfig, repoName: String, files: List<String>): String {
        val list = files.take(120)
        if (!cfg.ready) {
            return buildString {
                appendLine("# $repoName")
                appendLine()
                appendLine("一个用 GitStudio 管理的项目。")
                appendLine()
                appendLine("## 文件结构")
                appendLine()
                list.forEach { appendLine("- `$it`") }
                appendLine()
                appendLine("## 开始使用")
                appendLine()
                appendLine("```bash")
                appendLine("git clone <仓库地址>")
                appendLine("```")
            }
        }

        return client.chat(
            cfg,
            listOf(
                "system" to "你是技术写作者。根据仓库文件名推断项目类型，写一份简洁 README：" +
                    "标题、一句话简介、目录说明、运行方式、许可证占位。不要编造不存在的脚本或依赖，" +
                    "不确定的地方写成「待补充」。用中文，Markdown 输出。",
                "user" to "仓库名：$repoName\n文件列表：\n${list.joinToString("\n")}"
            )
        ).trim()
    }

    /**
     * 按指令改写整个文件：模型只回完整文件内容，外面用 ``` 包一层。
     * 返回原样文本，交给上层解析出代码块后写回文件。
     */
    /** 改代码用的消息；VM 拿去走流式，边生成边显示 */
    fun modifyMessages(code: String, path: String, language: String, instruction: String): List<Pair<String, String>> {
        val clipped = clip(code, 9000)
        val ask = instruction.ifBlank { "在保持行为不变的前提下，整理结构、补齐必要注释、修掉明显的坏味道" }
        return listOf(
            "system" to "你是重构执行器。收到文件与要求后，直接输出改写后的完整文件内容，" +
                "用单个 ``` 代码块包住，不要解释、不要省略号、不要 diff。保持原有风格与缩进。",
            "user" to "文件：$path（$language）\n要求：$ask\n\n原内容：\n$clipped"
        )
    }

    fun chatMessages(history: List<AiBubble>, input: String): List<Pair<String, String>> {
        val messages = mutableListOf(
            "system" to ("你是 GitStudio 内置的编程助手，服务于手机上的 Git 仓库编辑场景。" +
                "回答简洁、具体，优先给可执行的下一步。涉及代码时用短代码块。默认中文。")
        )
        history.takeLast(6).forEach { messages += it.role to clip(it.text, 2000) }
        messages += "user" to input
        return messages
    }

    /** 统一的流式出口 */
    fun stream(
        cfg: AiConfig,
        messages: List<Pair<String, String>>,
        budgetChars: Int = 600_000,
        onDelta: (String) -> Unit
    ): String = client.chatStream(cfg, messages, budgetChars, onDelta)

    fun modify(cfg: AiConfig, code: String, path: String, language: String, instruction: String): String {
        if (code.isBlank()) return "这个文件还是空的，先写点内容再改。"
        if (!cfg.ready) {
            return "还没配置密钥，没法真的改代码。可以先用本地动作看看结构，配好密钥再回来。"
        }
        val clipped = clip(code, 9000)
        val ask = instruction.ifBlank { "在保持行为不变的前提下，整理结构、补齐必要注释、修掉明显的坏味道" }
        return client.chat(
            cfg,
            listOf(
                "system" to "你是重构执行器。收到文件与要求后，直接输出改写后的完整文件内容，" +
                    "用单个 ``` 代码块包住，不要解释、不要省略号、不要 diff。保持原有风格与缩进。",
                "user" to "文件：$path（$language）\n要求：$ask\n\n原内容：\n$clipped"
            )
        ).trim()
    }

    /**
     * 整项目体检：给一份仓库画像（结构、提交、未提交改动、依赖清单），
     * 让模型按「架构 / 风险 / 下一步」三段给出结论。
     */
    fun project(cfg: AiConfig, brief: String): String {
        if (!cfg.ready) return "还没配置密钥。先在设置里填接口地址和密钥，我再读整个项目。"
        return client.chat(
            cfg,
            listOf(
                "system" to "你是资深 Android 与 Git 工具链工程师。根据给出的仓库画像做体检，" +
                    "输出三段小标题：架构判断、主要风险、下一步建议。每段不超过 4 条，直接说结论，" +
                    "不要复述我给的清单，不要客套。",
                "user" to brief
            )
        ).trim()
    }

    /**
     * 工作区 Agent：先给模型一份文件树 + 关键文件，它可以主动点名要读哪些文件、
     * 或按关键字搜索，最多来回 3 轮，最后给答案。
     * 好处是不用每次把整仓库硬塞进去，token 少、响应快、还能问到具体行。
     */
    fun agent(
        cfg: AiConfig,
        root: File?,
        question: String,
        history: List<AiBubble> = emptyList(),
        onStage: (String) -> Unit = {},
        fullRead: Boolean = false
    ): String {
        if (!cfg.ready) return "还没配置密钥。去设置里填接口地址和密钥，我才能真正读代码。"
        val ask = question.ifBlank { "先梳理这个项目的结构、模块职责和三个最该改的地方。" }

        val messages = mutableListOf<Pair<String, String>>()
        messages += "system" to AGENT_SYSTEM
        history.takeLast(6).forEach { bubble ->
            messages += (if (bubble.role == "user") "user" else "assistant") to clip(bubble.text, 1500)
        }

        // 全量模式：把仓库按批切分，逐批让模型读完并留摘要，最后统一作答
        if (fullRead && root != null) {
            return readEverything(cfg, root, ask, history, onStage)
        }

        // 先把仓库正文打包进上下文，模型哪怕不主动 READ 也能真正看到代码
        var packNote = ""
        val seed = if (root != null) {
            onStage("扫描仓库文件…")
            val pack = ProjectContext.pack(root, ask, budget = 160_000)
            packNote = "已读入 ${pack.fileCount} 个文件 / ${pack.chars} 字符" +
                if (pack.truncated) "（超出预算部分已截断）" else ""
            onStage(packNote)
            pack.text
        } else ""
        messages += "user" to buildString {
            appendLine(ask)
            if (seed.isNotBlank()) {
                appendLine()
                appendLine("仓库内容（文件树 + 已读入的文件正文）：")
                appendLine(seed)
                appendLine()
                appendLine("以上内容已经读到，不要再用 READ 重复申请这些文件。")
            }
        }

        var rounds = 0
        var lastReply = ""
        while (rounds < 3) {
            onStage(if (rounds == 0) "思考并定位相关文件…" else "整理第 ${rounds + 1} 轮线索…")
            val reply = client.chat(cfg, messages).trim()
            lastReply = reply
            if (root == null) return reply

            val reads = parseReads(reply)
            val search = parseSearch(reply)
            if (reads.isEmpty() && search == null) return reply

            messages += "assistant" to reply
            if (search != null) onStage("搜索「$search」")
            if (reads.isNotEmpty()) onStage("读取 ${reads.joinToString("、") { it.substringAfterLast('/') }}")
            val payload = buildString {
                if (search != null) {
                    appendLine("搜索「$search」的结果：")
                    appendLine(ProjectContext.search(root, search))
                    appendLine()
                }
                if (reads.isNotEmpty()) {
                    appendLine("你要的文件内容：")
                    appendLine(ProjectContext.readFiles(root, reads))
                }
            }
            messages += "user" to (payload + "\n基于以上内容继续。如果还需要别的文件，再输出 READ / SEARCH；否则直接给出最终回答。")
            rounds++
        }
        // 轮次用完就直接收尾，避免死循环
        onStage("整理最终回答…")
        val finalReply = client.chat(
            cfg,
            messages + ("user" to "不要再读文件了，基于已有信息给出最终回答。")
        ).trim()
        return finalReply.ifBlank { lastReply }
    }

    private fun parseReads(reply: String): List<String> {
        val out = mutableListOf<String>()
        Regex("(?im)^\\s*READ:\\s*(.+)$").findAll(reply).forEach { m ->
            m.groupValues[1].split(',', '，')
                .map { it.trim().trim('`', '"', '\'') }
                .filter { it.isNotEmpty() }
                .forEach { out += it }
        }
        return out.distinct().take(8)
    }

    private fun parseSearch(reply: String): String? =
        Regex("(?im)^\\s*SEARCH:\\s*(.+)$").find(reply)?.groupValues?.get(1)
            ?.trim()?.trim('`', '"', '\'')?.takeIf { it.isNotEmpty() }

    /**
     * 带项目全文的问答：上下文是一份「文件树 + 若干文件正文」的打包结果。
     * 模型被要求引用具体文件路径，答不出来就说不知道，不许瞎编。
     */
    fun workspace(
        cfg: AiConfig,
        context: String,
        question: String,
        fileCount: Int
    ): String {
        if (!cfg.ready) return "还没配置密钥。去设置里填接口地址和密钥，我才能真正读代码。"
        if (context.isBlank()) return "仓库里没读到可读的文本文件，确认一下是不是还没打开仓库。"

        val ask = question.ifBlank {
            "先给一份完整的项目地图：模块划分、每个模块的职责、关键文件、数据流向，最后指出三个最该改的地方。"
        }
        val system = systemPrompt() +
            "回答必须落在真实存在的文件上：引用时写 路径:行号 或 路径（函数名）。" +
            "上下文里没有的东西不要猜，找不到就直说没看到。" +
            "中文回答，先给结论，再给依据；涉及改法时给出可直接粘贴的代码片段。"

        fun ask1(body: String): String = client.chat(
            cfg,
            workspaceMessages(body, ask, fileCount),
            budgetChars = 600_000
        ).trim()

        return try {
            ask1(context)
        } catch (e: com.gitstudio.editor.data.GitException) {
            // 上下文太大被服务端拒掉时，退一半再试一次，别让用户只看到一串报错
            val msg = e.message.orEmpty()
            val retryable = !(msg.contains("密钥") || msg.contains("限流") ||
                msg.contains("超时") || msg.contains("网络") || msg.contains("接口地址"))
            if (retryable && context.length > 40_000) {
                ask1(context.take(40_000) + "\n…（上下文已压缩到 4 万字符）")
            } else {
                throw e
            }
        }
    }

    fun systemPrompt(): String = "你是这个仓库的开发者，能直接读到下面所有文件的内容。" +
        "回答必须落在真实存在的文件上：引用时写 路径:行号 或 路径（函数名）。" +
        "上下文里没有的东西不要猜，找不到就直说没看到。" +
        "中文回答，先给结论，再给依据；涉及改法时给出可直接粘贴的代码片段。"

    fun workspaceMessages(context: String, question: String, fileCount: Int): List<Pair<String, String>> {
        val ask = question.ifBlank {
            "先给一份完整的项目地图：模块划分、每个模块的职责、关键文件、数据流向，最后指出三个最该改的地方。"
        }
        return listOf(
            "system" to systemPrompt(),
            "user" to buildString {
                appendLine("下面是仓库 $fileCount 个文件的正文（超长文件已截断）：")
                appendLine(context)
                appendLine()
                appendLine("用户的问题：")
                appendLine(ask)
            }
        )
    }

    /**
     * 项目级改造：让模型基于整仓代码输出「文件级改动计划」。
     * 要求它严格按 file:create / file:modify / file:delete 的围栏格式写，
     * 这样应用层能解析成可逐条确认的操作，而不是一段没法执行的说明。
     */
    fun refactor(cfg: AiConfig, context: String, instruction: String, fileCount: Int): String {
        if (!cfg.ready) return "还没配置密钥，先到设置里填接口地址和密钥。"
        if (context.isBlank()) return "仓库里没读到文件，确认是不是还没打开仓库。"

        val task = instruction.ifBlank {
            "按你的判断做一次整体优化：修掉明显的逻辑问题，补上缺失的健壮性处理，顺手提升可读性。"
        }
        val prompt = buildString {
            appendLine("仓库当前 ${fileCount} 个文件的正文如下：")
            appendLine(context)
            appendLine()
            appendLine("改造要求：$task")
            appendLine()
            appendLine("输出格式（必须严格遵守，否则无法执行）：")
            appendLine("1. 先用不超过 8 行说明你准备怎么改、为什么；")
            appendLine("2. 然后每个要动的文件输出一个围栏块：")
            appendLine("```file:create 相对路径")
            appendLine("（完整文件内容）")
            appendLine("```")
            appendLine("```file:modify 相对路径")
            appendLine("（完整替换后的文件内容，不要用 ... 省略）")
            appendLine("```")
            appendLine("```file:delete 相对路径")
            appendLine("```")
            appendLine("3. 新增文件必须给出可直接编译的完整内容；修改文件必须给出完整文件，不能只给片段；")
            appendLine("4. 不要动二进制文件，不要动 .git 目录；路径用仓库相对路径。")
        }
        val system = "你是这个仓库的开发者，能读到下面所有文件。你输出的每个文件块都会被直接写进工程，" +
            "所以内容必须完整、可编译、与现有代码风格一致（Kotlin 4 空格缩进，Compose 写法保持现状）。"

        fun call(body: String): String = client.chat(
            cfg,
            listOf("system" to system, "user" to body),
            budgetChars = 600_000
        ).trim()

        return try {
            call(prompt)
        } catch (e: com.gitstudio.editor.data.GitException) {
            val msg = e.message.orEmpty()
            val retryable = !(msg.contains("密钥") || msg.contains("限流") ||
                msg.contains("超时") || msg.contains("网络") || msg.contains("接口地址"))
            if (retryable && context.length > 40_000) {
                call(prompt.replace(context, context.take(40_000) + "\n…（上下文已压缩）"))
            } else {
                throw e
            }
        }
    }

    fun chat(cfg: AiConfig, history: List<AiBubble>, input: String): String {
        if (!cfg.ready) {
            return "还没配置密钥，现在只能做本地分析。\n\n" +
                "可以去「设置 → 助手」填入任意兼容服务的密钥，" +
                "比如 OpenAI、DeepSeek、Moonshot，或者本机的 Ollama。\n\n" +
                "在配好之前，上面四个快捷动作仍然可用，结果由本地规则生成。"
        }

        val messages = mutableListOf(
            "system" to ("你是 GitStudio 内置的编程助手，服务于手机上的 Git 仓库编辑场景。" +
                "回答简洁、具体，优先给可执行的下一步。涉及代码时用短代码块。默认中文。")
        )
        history.takeLast(6).forEach { messages += it.role to clip(it.text, 2000) }
        messages += "user" to input
        return client.chat(cfg, messages).trim()
    }

    fun test(cfg: AiConfig): String = client.ping(cfg)

    // ------------------------------------------------------------------
    // 本地启发式（无密钥时）
    // ------------------------------------------------------------------

    fun localCommitMessage(files: List<String>, diff: String): String {
        val added = diff.lineSequence().count { it.startsWith("+") && !it.startsWith("+++") }
        val removed = diff.lineSequence().count { it.startsWith("-") && !it.startsWith("---") }

        val head = when {
            files.isEmpty() -> "chore: 更新工作区"
            files.size == 1 -> "chore: 更新 ${files.first().substringAfterLast('/')}"
            else -> "chore: 更新 ${files.size} 个文件"
        }

        val body = files.take(3).joinToString("\n") { "- ${it}" }
        val stat = if (added + removed > 0) "\n\n+$added / -$removed 行" else ""
        return head + "\n\n" + body + stat
    }

    fun localExplain(code: String, path: String, language: String): String {
        val lines = code.lines().size
        val funcs = Regex("""(fun|def|function|void|int|public|private|func)\s+([A-Za-z_]\w*)\s*\(""")
            .findAll(code).map { it.groupValues[2] }.distinct().take(8).toList()
        val types = Regex("""(class|struct|interface|object|enum)\s+([A-Za-z_]\w*)""")
            .findAll(code).map { it.groupValues[2] }.distinct().take(6).toList()
        val todos = Regex("""TODO|FIXME|XXX""").findAll(code).count()

        return buildString {
            appendLine("本地分析（未配置密钥，只做结构化统计）：")
            appendLine()
            appendLine("· 文件：$path")
            appendLine("· 语言：$language，共 $lines 行")
            if (types.isNotEmpty()) appendLine("· 类型定义：${types.joinToString("、")}")
            if (funcs.isNotEmpty()) appendLine("· 函数/方法：${funcs.joinToString("、")}")
            appendLine("· 平均行长：${if (lines > 0) code.length / lines else 0} 字符")
            if (todos > 0) appendLine("· 待办标记：$todos 处")
        }
    }

    fun localReview(diff: String, files: List<String>): String {
        val issues = mutableListOf<String>()
        val addedLines = diff.lines().filter { it.startsWith("+") && !it.startsWith("+++") }

        if (addedLines.any { it.contains("printStackTrace") }) issues += "出现了 printStackTrace，建议改成结构化日志"
        if (addedLines.any { it.contains("http://") }) issues += "新增了明文 http 地址，检查是否应改为 https"
        if (addedLines.any { it.contains("TODO") || it.contains("FIXME") }) issues += "新增了 TODO/FIXME，确认是否要随本次提交进入主干"
        if (addedLines.any { it.length > 140 }) issues += "有超长行（>140 字符），影响手机端阅读"
        if (addedLines.any { it.contains("password", true) && it.contains("=") }) issues += "疑似硬编码密码，务必改为配置项"
        if (diff.lines().any { it.startsWith("-") && !it.startsWith("---") } &&
            addedLines.isEmpty()
        ) issues += "只有删除没有新增，确认不是误删"

        if (issues.isEmpty()) {
            return "本地快检：暂存改动里没有命中常见风险模式（明文 http、硬编码密码、超长行、TODO）。\n" +
                "涉及 ${files.size} 个文件，建议提交前自己再扫一遍边界条件。"
        }
        return buildString {
            appendLine("本地快检发现 ${issues.size} 处值得看的点：")
            issues.forEach { appendLine("· $it") }
            appendLine()
            appendLine("配置密钥后可以得到更细的逻辑级审查。")
        }
    }

    /** 本地生成 README 骨架，不依赖任何网络。 */
    fun localReadme(repoName: String, files: List<String>): String = buildString {
        appendLine("# $repoName")
        appendLine()
        appendLine("一个用 GitStudio 管理的项目。")
        appendLine()
        appendLine("## 文件结构")
        appendLine()
        files.take(120).forEach { appendLine("- `$it`") }
        appendLine()
        appendLine("## 开始使用")
        appendLine()
        appendLine("```bash")
        appendLine("git clone <仓库地址>")
        appendLine("```")
    }

    private companion object {
        const val READER_SYSTEM = """你是代码阅读器。给定若干文件正文，输出简洁摘要，不要客套。
规则：
1. 逐个文件写一行：路径 —— 职责（关键类/函数名）。
2. 再写「对外接口」：这些文件暴露给别人用的函数、类型、常量。
3. 再写「可疑点」：明显 bug、硬编码、重复代码，最多 5 条。
4. 总字数控制在 500 字以内，不要贴大段代码。"""

        const val AGENT_SYSTEM = """你是这个仓库的开发者，可以直接读取仓库里的文件。
规则：
1. 需要看具体文件时，单独输出一行 `READ: 路径1, 路径2`（一次最多 6 个），不要同时给答案。
2. 需要按关键字定位时，单独输出一行 `SEARCH: 关键字`。
3. 上下文/历史里已经有的内容不要重复读，也不要一次把整个仓库都读一遍。
4. 拿到内容后再回答，回答里引用具体位置，写成 路径:行号 或 路径（函数名）。
5. 没看到的东西不要猜，找不到就直说没找到。
6. 最终回答用中文，先结论后依据，涉及改法给出可直接粘贴的代码。
7. 不要再输出 READ / SEARCH 标签，除非你真的还需要更多内容。
8. 需要新建或改写文件时，用围栏块输出，可以一次给多个文件：
```file:create 相对路径```
（文件正文）
```file:modify 相对路径```
（完整新正文）
```file:delete 相对路径```
路径相对仓库根，新建文件会自动创建所在目录。"""
    }

    /**
     * 全量读：把仓库切成多批，逐批总结，最后带着摘要 + 关键文件全文回答。
     * 真正的「把项目代码读完」，而不是只挑相关的看。
     */
    private fun readEverything(
        cfg: AiConfig,
        root: File,
        ask: String,
        history: List<AiBubble>,
        onStage: (String) -> Unit
    ): String {
        onStage("统计仓库文件…")
        val set = com.gitstudio.editor.core.ProjectContext.batches(root, batchChars = 30_000, maxBatches = 10)
        if (set.batches.isEmpty()) return "仓库里没找到可读的代码文件（可能只有二进制或空文件）。"
        onStage("共 ${set.totalFiles} 个文件，跳过 ${set.skipped} 个，分 ${set.batches.size} 批全量读取")

        val digests = mutableListOf<String>()
        var failed = 0
        set.batches.forEachIndexed { index, batch ->
            onStage("第 ${index + 1}/${set.batches.size} 批：${batch.fileCount} 个文件")
            val outcome = runCatching {
                client.chat(
                    cfg,
                    listOf(
                        "system" to READER_SYSTEM,
                        "user" to batch.text + "\n\n请总结这批文件。"
                    )
                )
            }
            outcome.onSuccess { digest ->
                digests += "【第 ${index + 1} 批 · ${batch.fileCount} 个文件】\n${digest.trim().take(1500)}"
                onStage("第 ${index + 1} 批读完，已记下摘要")
            }.onFailure { e ->
                failed++
                onStage("第 ${index + 1} 批失败：${e.message ?: "未知错误"}")
            }
            // 过半批次失败就没必要硬答，直接告诉用户原因
            if (failed * 2 >= set.batches.size) {
                throw com.gitstudio.editor.data.GitException("全量读取中断：${failed}/${set.batches.size} 批请求失败。${outcome.exceptionOrNull()?.message ?: ""}")
            }
        }

        // 关键文件再给一遍全文，保证答案能落到具体实现
        val detail = runCatching { ProjectContext.pack(root, ask, budget = 80_000) }.getOrNull()
        onStage("汇总 ${set.coveredFiles} 个文件，生成回答…")

        val messages = mutableListOf<Pair<String, String>>()
        messages += "system" to AGENT_SYSTEM
        history.takeLast(4).forEach { bubble ->
            messages += (if (bubble.role == "user") "user" else "assistant") to clip(bubble.text, 1200)
        }
        messages += "user" to buildString {
            appendLine(ask)
            appendLine()
            appendLine("我已经把整个仓库读完（共 ${set.totalFiles} 个文件，实际读入 ${set.coveredFiles} 个，约 ${set.chars} 字符）。")
            appendLine("分批摘要如下：")
            appendLine(digests.joinToString("\n\n"))
            if (detail != null && detail.text.isNotBlank()) {
                appendLine()
                appendLine("与问题最相关的文件全文：")
                appendLine(detail.text)
            }
            appendLine()
            appendLine("请基于以上完整内容回答，引用具体文件与函数，不要泛泛而谈。")
        }
        return client.chat(cfg, messages).trim()
    }

    private fun clip(text: String, limit: Int): String =
        if (text.length <= limit) text
        else text.take(limit) + "\n…（已截断 ${text.length - limit} 字符）"
}