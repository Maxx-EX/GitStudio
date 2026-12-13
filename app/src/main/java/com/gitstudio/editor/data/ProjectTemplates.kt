package com.gitstudio.editor.data

/**
 * 新建仓库时可选的项目骨架。
 * 每个模板都自带 README 与 .gitignore，建完立刻做一次初始提交，
 * 保证「新建 → 能跑 → 有历史」这条链路是通的。
 */
enum class ProjectTemplate(val id: String, val title: String, val desc: String) {
    EMPTY("empty", "空白", "只有 README 和 .gitignore"),
    KOTLIN("kotlin", "Kotlin", "Gradle 工程 + main 入口"),
    C("c", "C", "CMake + main.c"),
    WEB("web", "网页", "HTML / CSS / JS 三件套"),
    PYTHON("python", "Python", "main.py + requirements");

    fun files(project: String): Map<String, String> = when (this) {
        EMPTY -> mapOf(
            "README.md" to "# $project\n\n新建于 GitStudio。\n",
            ".gitignore" to COMMON_IGNORE
        )

        KOTLIN -> mapOf(
            "settings.gradle.kts" to "rootProject.name = \"$project\"\n",
            "build.gradle.kts" to KOTLIN_BUILD,
            "src/main/kotlin/Main.kt" to KOTLIN_MAIN,
            "README.md" to "# $project\n\nKotlin 工程骨架，用 Gradle 构建。\n\n```bash\ngradle run\n```\n",
            ".gitignore" to COMMON_IGNORE + "\n.gradle/\nbuild/\n"
        )

        C -> mapOf(
            "CMakeLists.txt" to C_CMAKE,
            "src/main.c" to C_MAIN,
            "README.md" to "# $project\n\nC 命令行工程，用 CMake 构建。\n\n```bash\ncmake -B build && cmake --build build\n./build/$project\n```\n",
            ".gitignore" to COMMON_IGNORE + "\nbuild/\n"
        )

        WEB -> mapOf(
            "index.html" to WEB_HTML,
            "style.css" to WEB_CSS,
            "app.js" to WEB_JS,
            "README.md" to "# $project\n\n静态网页，直接双击 index.html 打开。\n",
            ".gitignore" to COMMON_IGNORE
        )

        PYTHON -> mapOf(
            "main.py" to "def main():\n    print(\"Hello from $project\")\n\n\nif __name__ == \"__main__\":\n    main()\n",
            "requirements.txt" to "# 依赖写在这里，例如 requests==2.32.3\n",
            "README.md" to "# $project\n\n```bash\npip install -r requirements.txt\npython main.py\n```\n",
            ".gitignore" to COMMON_IGNORE + "\n__pycache__/\n*.pyc\n.venv/\n"
        )
    }

    companion object {
        private const val COMMON_IGNORE = """# 系统与编辑器
.DS_Store
Thumbs.db
.idea/
.vscode/
*.iml

# 构建产物
build/
dist/
out/
"""

        private const val KOTLIN_BUILD = """plugins {
    kotlin("jvm") version "1.9.24"
    application
}

repositories {
    mavenCentral()
}

application {
    mainClass.set("MainKt")
}
"""

        private const val KOTLIN_MAIN = """fun main() {
    println("Hello, world")
}
"""

        private const val C_CMAKE = """cmake_minimum_required(VERSION 3.16)
project(app C)

set(CMAKE_C_STANDARD 11)

add_executable(app src/main.c)
"""

        private const val C_MAIN = """#include <stdio.h>

int main(void) {
    printf("Hello, world\\n");
    return 0;
}
"""

        private const val WEB_HTML = """<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="utf-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Hello</title>
    <link rel="stylesheet" href="style.css">
</head>
<body>
    <main>
        <h1>Hello, world</h1>
        <p id="time"></p>
    </main>
    <script src="app.js"></script>
</body>
</html>
"""

        private const val WEB_CSS = """body {
    margin: 0;
    min-height: 100vh;
    display: grid;
    place-items: center;
    background: #f5f7f9;
    color: #2b3037;
    font-family: system-ui, -apple-system, "Segoe UI", sans-serif;
}

h1 {
    font-weight: 600;
    letter-spacing: 0.02em;
}

#time {
    color: #68717c;
}
"""

        private const val WEB_JS = """const el = document.getElementById("time");
el.textContent = new Date().toLocaleString();
"""
    }
}