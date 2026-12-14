package com.gitstudio.editor.data

/**
 * AI 配置。默认走 OpenAI 兼容协议，换成 DeepSeek / Moonshot / 本地 Ollama
 * 只需要改 baseUrl 与 model，不用改代码。
 */
data class AiConfig(
    val baseUrl: String = "https://api.openai.com/v1",
    val model: String = "gpt-4o-mini",
    val key: String = ""
) {
    val ready: Boolean get() = key.isNotBlank()

    val host: String
        get() = baseUrl.removePrefix("https://").removePrefix("http://").substringBefore('/')
}

data class AiBubble(
    val role: String,          // "user" / "assistant"
    val text: String,
    val tag: String = "",      // 快捷动作来源，比如「提交信息」
    val id: Long = 0L          // 用于原位替换（本地结果 → 模型补充）
)

/** AI 页面里的快捷动作 */
enum class AiAction(val id: String, val title: String, val hint: String) {
    COMMIT("commit", "写提交信息", "根据暂存改动生成一条规范的提交说明"),
    EXPLAIN("explain", "解释代码", "说明当前打开文件的结构与关键逻辑"),
    REVIEW("review", "审查改动", "找出风险点、遗漏和可读性问题"),
    README("readme", "生成 README", "按仓库文件结构起草项目说明"),
    MODIFY("modify", "改代码", "按输入框的要求重写当前文件，可一键写回"),
    PROJECT("project", "项目体检", "把整个仓库的画像交给模型，按架构/风险/建议三段分析"),
    WORKSPACE("workspace", "读整个项目", "把项目文件正文按相关度装进上下文，回答关于全仓代码的问题"),
    REFACTOR("refactor", "改项目", "基于整仓代码生成文件级改动计划，可逐条确认后应用（支持新增/修改/删除）")
}