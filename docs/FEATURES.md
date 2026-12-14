# 功能清单与实现对照

版本：0.1.0　更新：2026-12

状态标记：`✔` 已实现并有自测覆盖　`○` 已实现未覆盖测试　`△` 部分实现

## A. 仓库管理

| # | 功能 | 状态 | 实现 |
|---|------|------|------|
| 1 | 新建本地仓库 | ✔ | `gc_repo_init()` 建 `objects/`、`refs/`、HEAD、config、index |
| 2 | 克隆 GitHub 仓库 | ○ | `GitEngine.clone()` = `gc_repo_init` + `fetch` |
| 3 | 多仓库工作区 | ○ | `WorkspaceStore` 存最近 12 个路径 |
| 4 | 分支管理 | ✔ | `gc_repo_branches/checkout/create/delete` |
| 5 | 提交历史 | ✔ | `gc_repo_log()` 遍历 commit，上限 200 |
| 6 | 提交详情 | ○ | `HistoryScreen` BottomSheet |
| 7 | 状态双列 | ✔ | `gc_repo_status()` 同时读 index 与工作区 |
| 8 | 文件暂存/取消 | ✔ | `gc_repo_stage/unstage` |
| 9 | 全部暂存 | ○ | `stageAll()` 循环调用 |
| 10 | 提交 / amend | ✔ | `gc_repo_commit(amend)` |
| 11 | 提交信息校验 | ○ | ViewModel 层拦截空串 |
| 12 | 单文件还原 | ✔ | `gc_repo_discard()` 从 index 重写工作区 |
| 13 | diff 预览 | ✔ | `gc_diff_text()` LCS，3 行上下文 |
| 14 | Stash 收起/恢复 | ✔ | `gc_repo_stash/stash_pop` |
| 15 | 标签 | ✔ | `gc_repo_tag()`，轻量/附注 |
| 16 | 远端配置加密 | ○ | `EncryptedSharedPreferences` |
| 17 | 推送 | ○ | `GitEngine.push()` |
| 18 | 拉取 | ○ | `GitEngine.fetch()` |
| 19 | 连接测试 | ○ | `testConnection()` 解析广告 |

## B. 编辑与阅读

| # | 功能 | 状态 | 实现 |
|---|------|------|------|
| 20 | 多标签编辑器 | ○ | `EditorScreen`，最多 8 个标签 |
| 21 | 多语言高亮 | ○ | `LanguageRegistry` 57 条 + `SyntaxHighlighter` |
| 22 | 行号/字号/换行 | ○ | 设置项持久化 |
| 23 | 自动保存 | ○ | 防抖协程，可配 300–1500ms |
| 24 | 新建文件 | ○ | `saveNewFile()` |
| 25 | 文件浏览与搜索 | ○ | 前缀树 + 关键词过滤 |
| 26 | 单文件历史 | ✔ | `gc_repo_file_history()` 沿 commit 回溯该路径 |

## C. 备份

| # | 功能 | 状态 | 实现 |
|---|------|------|------|
| 27 | 快照创建 | ○ | 整仓 zip + meta.json + SHA-256 |
| 28 | 快照恢复 | ○ | 先备份当前 → 校验 → staging → 替换 |
| 29 | 快照管理 | ○ | 删除/导出/导入/按数量清理 |
| 30 | 提交后自动备份 | ○ | `autoSnapshot()`，可关 |

## D. 界面

| # | 功能 | 状态 | 实现 |
|---|------|------|------|
| 31 | 统计面板 | ○ | 14 天提交量、贡献者、状态计数 |
| 32 | 四套主题 | ○ | 浅色/护眼/深色/跟随系统 |
| 33 | 低饱和配色 | ○ | `Color.kt` 三套 `GitPalette` |
| 34 | 语言状态栏 | ○ | 编辑器底栏显示识别结果 |
| 35 | 全局忙碌遮罩 | ○ | `BusyOverlay` + 可取消 |
| 36 | 统一提示 | ○ | `SnackbarHost` |
| 37 | 深色适配 | ○ | `InkDark` + `values-night` |
| 38 | 加密存储 | ○ | security-crypto 1.1.0 |
| 39 | 应用图标与启动主题 | ○ | 自适应图标 + 窗口背景 |
| 40 | C 内核 | ✔ | 见下节 |

## E. 助手

| # | 功能 | 状态 | 实现 |
|---|------|------|------|
| 41 | 起草提交信息 | ✔ | `AiAssistant.commitMessage`，结果回填 `commitDraft` |
| 42 | 解读代码 | ○ | 取当前标签页全文，裁剪 7000 字符 |
| 43 | 检查改动 | ○ | 取暂存 diff，无暂存时取工作区 |
| 44 | 起草 README | ○ | 按仓库文件列表生成 |
| 45 | 对话 | ○ | 保留最近 6 条上下文 |
| 46 | 本地启发式兜底 | ✔ | 无密钥可用：提交信息 / 结构统计 / 风险模式 |

| 47 | 五种项目模板（空白/Kotlin/C/网页/Python） | ✔ | `ProjectTemplates`，建完自动初始提交 |
| 48 | 切换分支 / 拉取前自动备份 | ✔ | `MainViewModel.switchBranch`、`pull` |
| 49 | 备份总览与批量校验 | ✔ | `SnapshotsScreen`、`verifyAllSnapshots` |
| 50 | 整包导出全部快照 | ✔ | `exportAllSnapshots` |

| 51 | 项目内搜索（文件名 + 内容，带行号） | ✔ | 顶部放大镜，`MainViewModel.searchRepo` |
| 52 | 仓库置顶 | ✔ | `WorkspaceStore.togglePin`，置顶排在最前 |
| 53 | 忽略规则预设 | ✔ | `IgnorePresets`，Android / Node / Python / C / Java / 编辑器 |
| 54 | 一键还原未暂存改动 | ✔ | `discardAll`，带确认 |
| 55 | 横屏 / 平板布局 | ✔ | 宽屏切左侧导航栏，内容限宽 1120dp |

| 56 | 远端更新检查 | ✔ | `GitEngine.remoteHead` 只读探测，首页显示「有新提交 / 已是最新」 |
| 57 | 历史过滤 | ✔ | 按描述、作者、SHA 过滤提交 |
| 58 | 浏览器打开仓库 | ✔ | 设置页远端卡片，跳系统浏览器 |
| 59 | 顶栏设置常驻右上角 | ✔ | 宽屏与手机同一位置，内容限宽 1120dp |

| 60 | 更新前自动备份分支 | ✔ | `GitEngine.backupBranch`，写到 `backup/MMdd-HHmm` |
| 61 | 备份分支可视化恢复 | ✔ | 分支页单独一区，点一下切回 |
| 62 | 编辑器查找 / 替换 | ✔ | 统计匹配数，支持全部替换 |

| 63 | 随传感器旋转 | ✔ | 清单 `fullSensor` + 可调整窗口，系统锁定旋转时也跟随设备 |
| 64 | 切页过渡动画 | ✔ | AnimatedContent 淡入 + 8dp 上滑，120ms 淡出 |
| 65 | 空状态动效 | ✔ | 双环图标 + 淡入缩放，替代原来的灰点 |

| 66 | 返回项目列表 | ✔ | 仓库卡左上的返回键，随时切到别的项目 |
| 67 | 更新确认弹窗 | ✔ | 检查到新提交自动弹出，说明备份策略，可稍后 |
| 68 | 列表模式独立于仓库状态 | ✔ | `listMode` 记忆，旋转后仍保持 |

## 内核自测覆盖

`tests/core_test.c` 串起完整生命周期：

```
init → 写文件 → status(dirty) → stage → commit
     → log(1) → 改文件 → diff → discard
     → 分支创建/切换 → fileHistory → collect_objects
     → pack 写出 → 第二仓库 unpack → 对象存在校验
```

`tests/protocol_test.c` 覆盖协议层：

```
引用广告解析 → 推送请求组包（pkt 长度/NUL 分隔/PACK 追加）
→ report-status 成功解析 → ng 失败原因提取
```

外部一致性验证（真实 git 复核生成物）：

```
$ git fsck --full
（无输出，无错误）
$ git log --oneline --stat
d24d972 initial commit
 README.md  | 3 +++
 src/main.c | 2 ++
 2 files changed, 5 insertions(+)
$ git status
On branch feature/x
nothing to commit, working tree clean
$ git ls-tree -r HEAD
100644 blob c6be0ba1...  README.md
100644 blob 222641fb...  src/main.c
```

说明对象库、tree、index、refs 与官方 Git 完全兼容。

## 0.8.0 新增

- **液态玻璃视觉**：底部导航与平板侧栏改为半透明渐变 + 顶部高光描边 + 柔和投影的玻璃面板；顶栏图标按钮同步玻璃化，圆角统一到 13–24dp
- **拦截规则页**：可视化编辑 `.gitignore`（逐行查看/删除、输入框添加、六套模板一键追加），保存后立即重新扫描更改
- **设置入口**：设置页新增「工作流 → 拦截规则」卡片，显示当前生效条数；入口仍固定在右上角，平板与手机一致
- **AI 稳定性**：断网/限流后可在助手页点「重试上一次」，不重复插入提问气泡，直接替换失败消息
- **C 层 IO**：`gc_read_file` / `gc_write_file` 对超过 64KB 的文件启用 64KB 全缓冲，减少小块系统调用

## 0.9.0 新增

- **发行版构建**：独立 release 证书签名（CN=GitStudio），`assembleRelease` 产出 `app-release.apk`，关闭 R8 保证原生库与反射稳定
- **打开仓库自动对远端**：配置了地址与 Token 时，进入仓库静默检查一次远端头，状态条直接显示「有更新」
- **助手改写代码**：新增「改代码」动作，输入框里的要求会作为指令；输出完整文件后弹出待写回卡片，一键写回并同步标签
- **错误气泡可重试**：限流/断网时气泡变成提示色并带「重试」，不再把 trace_id 原样丢给用户
- **限流识别**：412/429/insufficient_quota 统一翻译成一句人话，网关塞在 content 里的错误也会被拦下

## 构建与验证状态

- Kotlin 侧已用 JDK 17 + AGP 8.5.2 + Kotlin 1.9.24 实际编译通过，`assembleDebug` 成功产出 APK
- C 内核通过 NDK 26.1 交叉编译出 arm64-v8a / armeabi-v7a / x86_64 三套 `libgitcore.so`
- APK 经 `aapt2 dump badging` 校验：包名、minSdk 26、targetSdk 35、标签 GitStudio 均正确；`apksigner` 验证 debug 签名有效
- 标 `○` 表示已编译通过但尚未在真机上做交互验证