package com.gitstudio.editor.data

/** 常用 .gitignore 片段，按构建系统与语言分类。 */
object IgnorePresets {

    val names = listOf("Android", "Node", "Python", "C/C++", "Java", "编辑器")

    fun body(name: String): String = when (name) {
        "Android" -> """
            *.iml
            .gradle/
            local.properties
            .idea/
            build/
            captures/
            .externalNativeBuild/
            .cxx/
            *.apk
            *.aab
        """.trimIndent()
        "Node" -> """
            node_modules/
            dist/
            .next/
            npm-debug.log*
            yarn-error.log*
            .env.local
        """.trimIndent()
        "Python" -> """
            __pycache__/
            *.py[cod]
            .venv/
            venv/
            .pytest_cache/
            .mypy_cache/
        """.trimIndent()
        "C/C++" -> """
            build/
            cmake-build-*/
            *.o
            *.obj
            *.so
            *.a
            *.exe
        """.trimIndent()
        "Java" -> """
            target/
            *.class
            *.jar
            .classpath
            .project
            .settings/
        """.trimIndent()
        "编辑器" -> """
            .DS_Store
            Thumbs.db
            *.swp
            .vscode/
            .idea/
        """.trimIndent()
        else -> ""
    }
}
