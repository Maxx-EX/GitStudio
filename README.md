# GitStudio

一个 **Kotlin + C（NDK）** 写的 Android Git 编辑器：浅色低饱和 UI、内置代码编辑器、可配置 GitHub 推送，以及整套工作区快照备份/恢复。

- 界面：Kotlin + Jetpack Compose（Material 3）
- 内核：C11 从零实现，不依赖 libgit2 / JGit
- 网络：OkHttp 负责 TLS/HTTPS，C 负责 smart-http 报文与 pack

> 目标不是复刻桌面 Git 客户端，而是在手机上把「改代码 → 暂存 → 提交 → 推送 → 备份」这条链路做完整，并且好看、不刺眼。

---

## 一、它能做什么（40 项功能）

| # | 功能 | 落点 |
|---|------|------|
| 1 | 新建本地仓库（自动建 `.git`、HEAD、config） | `gc_repo_init` |
| 2 | 克隆 GitHub 仓库（HTTPS + PAT） | `GitEngine.clone` |
| 3 | 多仓库工作区与最近打开列表 | `WorkspaceStore` |
| 4 | 分支列表 / 切换 / 新建 / 删除 | `BranchesScreen`、`gc_repo_branches` |
| 5 | 提交历史（最多 200 条，时间线展示） | `HistoryScreen` |
| 6 | 提交详情：哈希、作者、时间、复制、检出 | `HistoryScreen` |
| 7 | 文件状态双列解析（暂存区 / 工作区） | `gc_repo_status` |
| 8 | 文件级暂存 / 取消暂存 | `gc_repo_stage`、`gc_repo_unstage` |
| 9 | 一键全部暂存 | `MainViewModel.stageAll` |
| 10 | 提交，支持 `amend` 修正上一次 | `gc_repo_commit` |
| 11 | 提交信息非空校验 | `MainViewModel.commit` |
| 12 | 单文件还原（丢弃工作区改动） | `gc_repo_discard` |
| 13 | 统一 diff：已暂存 / 未暂存 | `gc_diff_text` |
| 14 | Stash 收起与恢复 | `gc_repo_stash`、`gc_repo_stash_pop` |
| 15 | 轻量 / 附注标签 | `gc_repo_tag` |
| 16 | 远端地址、Token、分支配置（AES-256-GCM 加密） | `SettingsStore` |
| 17 | 一键推送（解析 `report-status` 回执） | `GitEngine.push` |
| 18 | 拉取更新（pack 解包、delta 还原、快进检出） | `GitEngine.fetch`、`gc_pack_unpack` |
| 19 | 连接测试（读取远端引用广告） | `GitEngine.testConnection` |
| 20 | 多标签代码编辑器 | `EditorScreen` |
| 21 | 57 种语言的语法高亮（注册表驱动） | `LanguageRegistry`、`SyntaxHighlighter` |
| 22 | 行号、字号、自动换行设置 | `SettingsScreen` |
| 23 | 防抖自动保存 | `EditorScreen` + `SettingsStore` |
| 24 | 新建文件 | `MainViewModel.saveNewFile` |
| 25 | 文件浏览与关键词搜索 | `EditorScreen` 文件页 |
| 26 | 单文件历史 | `gc_repo_file_history` |
| 27 | 工作区快照（zip + SHA-256 校验） | `SnapshotStore` |
| 28 | 快照恢复（恢复前自动再备份一次） | `MainViewModel.restoreSnapshot` |
| 29 | 快照删除 / 导出 / 导入 / 按数量清理 | `SnapshotsScreen` |
| 30 | 提交后自动备份快照 | `MainViewModel.autoSnapshot` |
| 31 | 统计面板：14 天提交节奏、贡献者 | `StatsScreen` |
| 32 | 主题：浅色 / 护眼 / 深色 / 跟随系统 | `Theme.kt` |
| 33 | 低饱和配色系统（雾蓝 + 苔绿 + 暖沙） | `Color.kt` |
| 34 | 编辑器状态栏显示识别到的语言 | `LanguageRegistry.displayName` |
| 35 | 全局忙碌态遮罩 + 进度文案 | `BusyOverlay` |
| 36 | 统一 Snackbar 消息与错误提示 | `AppRoot` |
| 37 | 深色模式全量适配 | `InkDark` |
| 38 | 加密偏好存储 | `EncryptedSharedPreferences` |
| 39 | 自适应启动图标与窗口主题 | `mipmap-anydpi-v26`、`themes.xml` |
| 40 | 纯 C11 Git 内核（对象 / 索引 / 引用 / pack / 协议） | `app/src/main/cpp` |
| 41 | 起草提交信息（可回填到提交框） | `AiAssistant.commitMessage` |
| 42 | 解读当前文件 | `AiAssistant.explain` |
| 43 | 检查暂存改动 | `AiAssistant.review` |
| 44 | 起草 README | `AiAssistant.readme` |
| 45 | 对话（带上下文） | `AiScreen` |
| 46 | 无密钥时的本地启发式分析 | `AiAssistant` 本地分支 |

---

## 二、语言高亮

编辑器用一张注册表驱动高亮，覆盖 **57 个语言描述 / 60+ 扩展名**，新增语言只需在 `LanguageRegistry.all` 追加一条：

Kotlin、Java、C、C++、Objective-C、C#、Swift、Go、Rust、Python、JavaScript、TypeScript、Dart、PHP、Ruby、Perl、Lua、Shell、PowerShell、SQL、HTML、XML、CSS/SCSS/Less、JSON、YAML、TOML/INI、Markdown、Gradle、Groovy、Makefile、CMake、Dockerfile、Protobuf/GraphQL、Scala、Haskell、Elixir、Erlang、Clojure、R、Julia、MATLAB、Fortran、COBOL、Pascal、Visual Basic、汇编、Verilog、VHDL、Solidity、Zig、Nim、Crystal、OCaml、F#、LaTeX、纯文本。

`.m` 同时可能是 Objective-C 与 MATLAB，会按文件内容自动嗅探。

---

## 三、内置助手

一个 OpenAI 兼容协议的助手，不绑定厂商：

- 接口地址默认 `https://api.openai.com/v1`，可换成 DeepSeek、Moonshot、通义、本机 Ollama
- 密钥和 GitHub Token 一样走 `EncryptedSharedPreferences`
- 四个固定动作：写提交信息、解释代码、审查改动、生成 README
- **没有密钥也能用**：自动降级到本地启发式——提交信息按改动文件与增删行生成，代码解释给出类型/函数/行数统计，审查会命中明文 http、硬编码密码、超长行、TODO 等模式
- 远端调用失败不会静默返回假结果，错误原文直接抛到界面

「生成」按钮在变更页提交框上方，结果可继续手改；仓库首页和顶栏的星芒按钮进入助手页。

## 四、项目模板

自适应图标全部用 XML 矢量绘制，无位图：

- `ic_launcher_background`：浅冷调对角渐变 + 右上角一层极淡暖光
- `ic_launcher_foreground`：一条分支主干、一条分叉曲线、三个提交节点（雾蓝 / 苔绿 / 暖沙）和一颗星芒
- `ic_launcher_monochrome`：Android 13 主题图标的单色版本

新建项目可选五种骨架，建完自动写文件并做一次初始提交：

- 空白：README + .gitignore
- Kotlin：Gradle 工程 + main 入口
- C：CMake + main.c
- 网页：index.html / style.css / app.js
- Python：main.py + requirements.txt

## 五、远端更新

仓库卡底部有一条远端状态：点「检查」只发一次 ls-refs 请求，不下载对象，几秒内告诉你远端有没有新提交；有更新时状态点变琥珀色，右侧直接变成「更新」按钮。推送成功后状态自动回到「已是最新」。

更新前会做两件事：打一份整包快照，再把当前 HEAD 写成 `backup/MMdd-HHmm` 分支。强制对齐远端后本地提交不会丢，在分支页最下方能直接切回去。

## 六、横屏与平板

应用声明了 `fullSensor`，系统开着旋转锁定也会跟随设备方向；旋转时界面会重建，标签页与当前页面都会恢复。

宽度到 700dp 以上时，底部导航换成左侧竖排导航，内容居中并限制在 1120dp 内，代码行长一点也不会拉到满屏。快捷入口会从三列自动变成五列。

## 七、目录结构

```
GitStudio/
├─ app/src/main/
│  ├─ cpp/                     # C11 Git 内核
│  │  ├─ include/git_core.h    # 全部对外 API
│  │  ├─ src/gc_util.c         # buffer / 文件 / zlib / 错误
│  │  ├─ src/sha1.c            # SHA-1
│  │  ├─ src/gc_object.c       # 松散对象、tree 解析与路径查找
│  │  ├─ src/gc_index.c        # index v2 读写
│  │  ├─ src/gc_refs.c         # HEAD / refs / packed-refs
│  │  ├─ src/gc_diff.c         # LCS 统一 diff
│  │  ├─ src/gc_pack.c         # pack 打包与解包（ofs/ref delta）
│  │  ├─ src/gc_protocol.c     # pkt-line / receive-pack / upload-pack
│  │  ├─ src/gc_repo.c         # 仓库级：status/log/commit/checkout/stash
│  │  ├─ src/jni_bridge.c      # JNI 入口
│  │  └─ tests/                # 可在 PC 上直接跑的内核自测
│  ├─ java/com/gitstudio/editor/
│  │  ├─ core/                 # NativeGit（JNI）、GitEngine（网络 + 业务）
│  │  ├─ data/                 # 模型、设置、快照、工作区
│  │  ├─ editor/               # 语言注册表、高亮引擎
│  │  └─ ui/                   # 主题、组件、各页面
│  └─ res/                     # 主题、图标、FileProvider
├─ build.gradle.kts
└─ settings.gradle.kts
```

---

## 六、构建

### Android Studio（推荐）

1. 用 Android Studio Hedgehog 以上打开 `GitStudio/`
2. 首次同步会下载 AGP 8.5.2、Compose BOM、OkHttp
3. 需要 NDK `26.1.10909125`（SDK Manager → NDK）
4. 直接 Run，ABI 默认打 `arm64-v8a / armeabi-v7a / x86_64`

### 命令行

```bash
cd GitStudio
./gradlew :app:assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

本次交付的安装包就是用 JDK 17 + AGP 8.5.2 + NDK 26.1 + build-tools 35 实际构建出来的 debug 包（18 MB，含 arm64-v8a / armeabi-v7a / x86_64 三套 `libgitcore.so`），用 Android 的 debug 证书签名，可直接 `adb install` 侧载。

> 仓库没有附带 `gradlew` 包装器。用 Android Studio 打开一次会自动生成，或执行 `gradle wrapper --gradle-version 8.7`。

### 内核自测（不需要 Android）

```bash
cd app/src/main/cpp
gcc -std=c11 -D_GNU_SOURCE -Iinclude -o core_test \
    tests/core_test.c src/*.c -lz
./core_test

gcc -std=c11 -D_GNU_SOURCE -Iinclude -o protocol_test \
    tests/protocol_test.c src/gc_util.c src/sha1.c src/gc_object.c \
    src/gc_index.c src/gc_refs.c src/gc_diff.c src/gc_pack.c \
    src/gc_protocol.c src/gc_repo.c -lz
./protocol_test
```

自测会建仓、写入、暂存、提交、diff、还原、切分支、打包/解包，并且产物已经用 `git fsck` 验证兼容。

---

## 七、GitHub 推送怎么配

1. GitHub → Settings → Developer settings → Personal access tokens
2. 勾选 `repo`（私有仓库再加 `workflow` 视需要）
3. 应用内「设置 → GitHub 远端」填：
   - 仓库地址：`https://github.com/owner/repo.git`
   - Token：粘贴 PAT
   - 默认分支：`main`
4. 点「测试连接」，看到「发现 N 个引用」即通
5. 回仓库页点「推送」

Token 使用 `EncryptedSharedPreferences`（AES256-SIV + AES256-GCM）存储，不写进 `.git/config`，也不会出现在日志里。

推送实现要点：

- `GET /info/refs?service=git-receive-pack` 拿远端引用与旧 SHA
- C 侧收集 HEAD 可达对象 → 生成 pack（PACK v2 + zlib + SHA-1 尾）→ 组装 pkt-line 命令
- `POST /git-receive-pack`，解析 `unpack ok` / `ng <ref> <reason>`
- 非快进会被服务端拒绝，错误原文直接展示

---

## 八、备份与恢复

两层保护：

1. **Git 提交历史**：代码演进、可检出任意版本
2. **工作区快照**：把整个仓库（含 `.git`）打 zip，带 SHA-256

恢复流程是「先备份当前状态 → 校验快照哈希 → 解压到临时目录 → 整体替换」，避免恢复失败把工作区弄坏。

默认保留 50 份、总占用上限 2 GB、最近 30 天的快照受保护不清理。以下时机自动留档：

- 提交之后
- 切换分支前
- 拉取远端前
- 恢复快照前
- 打开仓库时（距上次备份超过 6 小时）

每个快照带 SHA-256，列表里可单独校验，也能一键「校验全部」；支持整包导出全部快照。

---

## 九、已知边界（v0.1）

- 推送采用「全量对象」策略，不做 have/want 差量协商；仓库特别大时首次推送偏慢
- 合并冲突只做检测提示，没有三方合并编辑器
- 子模块只展示占位，不递归检出
- 不支持 SSH（Android 上密钥管理成本高，当前走 HTTPS + PAT）
- 符号链接按普通文件处理
- pack 解包暂不支持 thin pack（服务端默认不发）

这些都在 `docs/ROADMAP.md` 里排了优先级。

---

## 十、设计说明

浅色主题刻意避开了纯白 `#FFFFFF` 与纯黑文字：

- 背景 `#F5F7F9`，卡片 `#FDFDFE`，分隔线 `#E3E7EC`
- 主色雾蓝 `#4E7093`，辅助苔绿 `#6F9282`，强调暖沙 `#B08A57`
- 正文 `#2B3037`，次级 `#68717C`，弱化 `#98A1AC`
- diff 的新增/删除也用降饱和的苔绿与陶土红

护眼模式进一步把底色拉暖（`#F4F1E9`），适合夜间或长时间阅读。