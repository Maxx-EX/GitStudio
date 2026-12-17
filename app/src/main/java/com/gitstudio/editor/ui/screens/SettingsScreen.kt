package com.gitstudio.editor.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gitstudio.editor.MainViewModel
import com.gitstudio.editor.data.AppSettings
import com.gitstudio.editor.data.IgnorePresets
import com.gitstudio.editor.data.RemoteConfig
import com.gitstudio.editor.editor.LanguageRegistry
import com.gitstudio.editor.ui.components.Pill
import com.gitstudio.editor.ui.components.SectionCard
import com.gitstudio.editor.ui.theme.GitTheme
import com.gitstudio.editor.ui.theme.Ink
import com.gitstudio.editor.ui.theme.InkDark
import com.gitstudio.editor.ui.theme.InkEye

private const val VERSION_NAME = "0.52.0"

@Composable
fun SettingsScreen(vm: MainViewModel, settings: AppSettings, onOpenRules: () -> Unit = {}) {
    val palette = GitTheme.palette
    val context = androidx.compose.ui.platform.LocalContext.current
    val exportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")
    ) { uri: android.net.Uri? -> uri?.let { vm.exportAppData(it) } }
    val importLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri: android.net.Uri? -> uri?.let { vm.importAppData(it) } }

    var author by remember(settings.author) { mutableStateOf(settings.author) }
    var email by remember(settings.email) { mutableStateOf(settings.email) }
    var url by remember(settings.remote.url) { mutableStateOf(settings.remote.url) }
    var token by remember(settings.remote.token) { mutableStateOf(settings.remote.token) }
    var branch by remember(settings.remote.branch) { mutableStateOf(settings.remote.branch) }
    var tokenVisible by remember { mutableStateOf(false) }
    var aiBase by remember(settings.ai.baseUrl) { mutableStateOf(settings.ai.baseUrl) }
    var aiModel by remember(settings.ai.model) { mutableStateOf(settings.ai.model) }
    var aiKey by remember(settings.ai.key) { mutableStateOf(settings.ai.key) }
    var aiVisible by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ProfileCard(
                author = author.ifBlank { "GitStudio" },
                email = email.ifBlank { "还没有填写提交邮箱" }
            )
        }

        item { GroupLabel("外观") }
        item {
            SectionCard(title = "主题与字号", subtitle = "四套配色都按低饱和调过，长时间看不累") {
                Column {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeTile("浅色", "LIGHT", settings.themeMode, Ink.Background, Ink.Surface, Ink.Primary, Modifier.weight(1f)) {
                                vm.updateSettings { it.copy(themeMode = "LIGHT") }
                            }
                            ThemeTile("护眼", "EYE", settings.themeMode, InkEye.Background, InkEye.Surface, InkEye.Primary, Modifier.weight(1f)) {
                                vm.updateSettings { it.copy(themeMode = "EYE") }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeTile("深色", "DARK", settings.themeMode, InkDark.Background, InkDark.Surface, InkDark.Primary, Modifier.weight(1f)) {
                                vm.updateSettings { it.copy(themeMode = "DARK") }
                            }
                            ThemeTile("跟随系统", "SYSTEM", settings.themeMode, Ink.Background, InkDark.Background, Ink.Primary, Modifier.weight(1f)) {
                                vm.updateSettings { it.copy(themeMode = "SYSTEM") }
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("编辑器字号", style = MaterialTheme.typography.bodyMedium, color = palette.text)
                        Spacer(Modifier.weight(1f))
                        Pill("${settings.fontSize} sp", palette.primaryDeep, palette.primarySoft)
                    }
                    Slider(
                        value = settings.fontSize.toFloat(),
                        onValueChange = { v -> vm.updateSettings { it.copy(fontSize = v.toInt()) } },
                        valueRange = 11f..22f,
                        steps = 10,
                        colors = SliderDefaults.colors(
                            thumbColor = palette.primary,
                            activeTrackColor = palette.primary.copy(alpha = 0.7f),
                            inactiveTrackColor = palette.divider
                        )
                    )
                    Spacer(Modifier.height(4.dp))
                    ToggleRow("回车自动缩进", settings.autoIndent) { checked ->
                        vm.updateSettings { it.copy(autoIndent = checked) }
                    }
                    ToggleRow("保存时去掉行尾空格", settings.trimOnSave) { checked ->
                        vm.updateSettings { it.copy(trimOnSave = checked) }
                    }
                    ToggleRow("显示行号", settings.showLineNumbers) { checked ->
                        vm.updateSettings { it.copy(showLineNumbers = checked) }
                    }
                    ToggleRow("自动换行", settings.wordWrap) { checked ->
                        vm.updateSettings { it.copy(wordWrap = checked) }
                    }
                }
            }
        }

        item { GroupLabel("屏幕") }
        item {
            SectionCard(title = "旋转策略", subtitle = "平板建议锁横屏，键盘和代码列更宽") {
                Column {
                    ToggleRow("平板强制横屏", settings.tabletLandscape) { checked ->
                        vm.updateSettings { it.copy(tabletLandscape = checked) }
                    }
                    Spacer(Modifier.height(6.dp))
                    ToggleRow("手机锁竖屏", settings.lockPortraitPhone) { checked ->
                        vm.updateSettings { it.copy(lockPortraitPhone = checked) }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "判定标准：最短边 ≥ 600dp 视为平板。关闭后跟随系统旋转。",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textTertiary
                    )
                }
            }
        }

        item { GroupLabel("编辑") }
        item {
            SectionCard(title = "自动保存", subtitle = "只写本地文件，不会替你提交") {
                Column {
                    ToggleRow("停止输入后自动保存", settings.autoSave) { checked ->
                        vm.updateSettings { it.copy(autoSave = checked) }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("保存延迟", style = MaterialTheme.typography.bodyLarge, color = palette.textSecondary)
                        Spacer(Modifier.weight(1f))
                        Pill("${settings.autoSaveDelayMs} ms", palette.secondary, palette.secondarySoft)
                    }
                    Slider(
                        value = settings.autoSaveDelayMs.toFloat(),
                        onValueChange = { v ->
                            vm.updateSettings { it.copy(autoSaveDelayMs = (v / 100).toInt() * 100) }
                        },
                        valueRange = 400f..3000f,
                        steps = 25,
                        enabled = settings.autoSave,
                        colors = SliderDefaults.colors(
                            thumbColor = palette.secondary,
                            activeTrackColor = palette.secondary.copy(alpha = 0.7f),
                            inactiveTrackColor = palette.divider
                        )
                    )
                }
            }
        }

        item { GroupLabel("备份") }
        item {
            SectionCard(title = "快照策略", subtitle = "提交、切分支、拉取、恢复前都会自动留一份") {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("保留份数", style = MaterialTheme.typography.bodyLarge, color = palette.text)
                            Text(
                                "超出后自动清理最旧的，最近 30 天受保护",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textTertiary
                            )
                        }
                        StepButton("-") {
                            val next = (settings.backupRetention - 5).coerceAtLeast(5)
                            vm.updateSettings { it.copy(backupRetention = next) }
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "${settings.backupRetention}",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.text
                        )
                        Spacer(Modifier.width(10.dp))
                        StepButton("+") {
                            val next = (settings.backupRetention + 5).coerceAtMost(100)
                            vm.updateSettings { it.copy(backupRetention = next) }
                        }
                    }
                }
            }
        }

        item {
            SectionCard(title = "忽略规则", subtitle = "把常用片段追加进当前仓库的 .gitignore") {
                Column {
                    IgnorePresets.names.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { name ->
                                Row(
                                    Modifier
                                        .weight(1f)
                                        .background(palette.surfaceSunken, RoundedCornerShape(10.dp))
                                        .border(1.dp, palette.divider.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                        .clickable { vm.appendIgnore(name) }
                                        .padding(horizontal = 4.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Text(name, fontSize = 11.5.sp, color = palette.textSecondary, maxLines = 1)
                                }
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }

        item { GroupLabel("数据") }
        item {
            SectionCard(
                title = "配置导出与恢复",
                subtitle = "升级、重装或换设备后，用这份文件把偏好、远端和助手配置带回来"
            ) {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { exportLauncher.launch("gitstudio-config.json") },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.primary)
                        ) { Text("导出配置") }
                        OutlinedButton(
                            onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("导入配置") }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "文件包含 Token 与 API Key 明文，请只存在自己的设备上。仓库本身与历史快照仍在应用私有目录，不会被覆盖。",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textTertiary
                    )
                }
            }
        }

        item { GroupLabel("身份") }
        item {
            SectionCard(title = "提交身份", subtitle = "写进每次提交的 author / committer") {
                Column {
                    OutlinedTextField(
                        value = author,
                        onValueChange = { author = it },
                        label = { Text("用户名") },
                        leadingIcon = { Icon(Icons.Outlined.Person, null, Modifier.size(18.dp)) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("邮箱") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            vm.updateSettings { it.copy(author = author.trim(), email = email.trim()) }
                            vm.showMessage("身份已保存")
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.primary)
                    ) {
                        Icon(Icons.Outlined.Save, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("保存身份")
                    }
                }
            }
        }

        item { GroupLabel("远端") }
        item {
            SectionCard(title = "GitHub 远端", subtitle = "Token 用 AES-256 加密，只存在本机") {
                Column {
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("仓库地址") },
                        placeholder = { Text("https://github.com/owner/repo.git") },
                        leadingIcon = { Icon(Icons.Outlined.Link, null, Modifier.size(18.dp)) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = token,
                        onValueChange = { token = it },
                        label = { Text("Personal Access Token") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        visualTransformation = if (tokenVisible) VisualTransformation.None
                        else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { tokenVisible = !tokenVisible }) {
                                Icon(
                                    if (tokenVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    null,
                                    Modifier.size(18.dp)
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = branch,
                        onValueChange = { branch = it },
                        label = { Text("默认分支") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { vm.saveRemote(RemoteConfig(url.trim(), token.trim(), author.trim(), email.trim(), branch.trim())) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.primary)
                        ) { Text("保存配置") }
                        OutlinedButton(
                            onClick = {
                                vm.saveRemote(RemoteConfig(url.trim(), token.trim(), author.trim(), email.trim(), branch.trim()))
                                vm.testConnection()
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("测试连接") }
                    }
                    Spacer(Modifier.height(4.dp))
                    ToggleRow(
                        label = "新建仓库默认私有",
                        checked = settings.newRepoPrivate,
                        onChange = { vm.setNewRepoPrivate(it) }
                    )
                    Text(
                        if (settings.newRepoPrivate) "私有仓库：只有登录该账号能看到，别人打开链接是 404"
                        else "公开仓库：建完任何人打开链接都能看到（推荐，免得以为没建成）",
                        fontSize = 9.5.sp,
                        color = palette.textTertiary,
                        modifier = Modifier.padding(start = 2.dp, bottom = 6.dp)
                    )

                    // 本项目绑定的仓库：跟全局设置分开，避免 A 项目串到 B
                    val st = vm.state.collectAsState().value
                    if (st.remoteUrl.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "本项目已绑定",
                                fontSize = 10.sp,
                                color = palette.textTertiary
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                st.remoteUrl.removePrefix("https://github.com/").removeSuffix(".git"),
                                fontSize = 11.sp,
                                color = palette.primaryDeep,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "解绑",
                                fontSize = 10.sp,
                                color = palette.danger,
                                modifier = Modifier
                                    .clickable { vm.clearRepoRemote() }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                    }

                    if (url.startsWith("http")) {
                        Spacer(Modifier.height(8.dp))
                        TextButton(
                            onClick = {
                                runCatching {
                                    val intent = android.content.Intent(
                                        android.content.Intent.ACTION_VIEW,
                                        android.net.Uri.parse(url.removeSuffix(".git"))
                                    )
                                    context.startActivity(intent)
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 4.dp)
                        ) {
                            Icon(Icons.Outlined.Link, null, Modifier.size(15.dp), tint = palette.primaryDeep)
                            Spacer(Modifier.width(4.dp))
                            Text("在浏览器打开", fontSize = 12.sp, color = palette.primaryDeep)
                        }
                    }
                }
            }
        }

        item { GroupLabel("助手") }
        item {
            SectionCard(
                title = "接口配置",
                subtitle = if (settings.ai.ready) "已连接 ${settings.ai.model}" else "不填也能用本地分析"
            ) {
                Column {
                    OutlinedTextField(
                        value = aiBase,
                        onValueChange = { aiBase = it },
                        label = { Text("接口地址") },
                        placeholder = { Text("https://api.openai.com/v1") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = aiModel,
                        onValueChange = { aiModel = it },
                        label = { Text("模型") },
                        placeholder = { Text("gpt-4o-mini / deepseek-chat") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = aiKey,
                        onValueChange = { aiKey = it },
                        label = { Text("API Key") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        visualTransformation = if (aiVisible) VisualTransformation.None
                        else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { aiVisible = !aiVisible }) {
                                Icon(
                                    if (aiVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    null,
                                    Modifier.size(18.dp)
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "兼容 OpenAI 协议的服务都能接：DeepSeek、Moonshot、通义、本机 Ollama。",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textTertiary
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                vm.updateSettings {
                                    it.copy(ai = it.ai.copy(baseUrl = aiBase.trim(), model = aiModel.trim(), key = aiKey.trim()))
                                }
                                vm.showMessage("配置已保存")
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.primary)
                        ) { Text("保存") }
                        OutlinedButton(
                            onClick = {
                                vm.updateSettings {
                                    it.copy(ai = it.ai.copy(baseUrl = aiBase.trim(), model = aiModel.trim(), key = aiKey.trim()))
                                }
                                vm.testAi()
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("测试连接") }
                    }
                }
            }
        }

        item { GroupLabel("工作流") }
        item {
            SectionCard(
                title = "拦截规则",
                subtitle = "管理 .gitignore，命中的文件不进「更改」页",
                trailing = {
                    Icon(Icons.Outlined.ChevronRight, null, tint = palette.textTertiary, modifier = Modifier.size(18.dp))
                }
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onOpenRules() }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Block, null, tint = palette.primary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("打开规则编辑器", style = MaterialTheme.typography.bodyMedium, color = palette.text)
                    Spacer(Modifier.weight(1f))
                    Text("${vm.readIgnoreLines().count { it.isNotBlank() && !it.trimStart().startsWith("#") }} 条", style = MaterialTheme.typography.bodySmall, color = palette.textTertiary)
                }
            }
        }

        item { GroupLabel("关于") }
        item {
            SectionCard(title = "GitStudio $VERSION_NAME", subtitle = "本地优先的移动端 Git 工作台") {
                Column {
                    InfoLine("界面", "Kotlin + Jetpack Compose")
                    InfoLine("内核", "C11 + NDK（对象库 / 索引 / pack / smart-http）")
                    InfoLine("语言", "已注册 ${LanguageRegistry.all.size} 种，共 ${LanguageRegistry.supportedExtensions.size} 个扩展名")
                    InfoLine("备份", "整包快照 + SHA-256 校验")
                    InfoLine("数据版本", "v${com.gitstudio.editor.data.DataMigrator.CURRENT}（升级自动迁移）")
                }
            }
        }

        item { Spacer(Modifier.height(28.dp)) }
    }
}

@Composable
private fun ProfileCard(author: String, email: String) {
    val palette = GitTheme.palette
    Row(
        Modifier
            .fillMaxWidth()
            .background(
                Brush.linearGradient(listOf(palette.primarySoft, palette.surface, palette.accentSoft.copy(alpha = 0.5f))),
                RoundedCornerShape(20.dp)
            )
            .border(1.dp, palette.divider.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(44.dp)
                .background(palette.primary, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                author.take(1).uppercase(),
                color = Color.White,
                style = MaterialTheme.typography.titleMedium
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(author, style = MaterialTheme.typography.titleMedium, color = palette.text)
            Text(
                email,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
                maxLines = 1
            )
        }
        Pill(VERSION_NAME, palette.primaryDeep, palette.surface.copy(alpha = 0.9f))
    }
}

@Composable
private fun GroupLabel(text: String) {
    val palette = GitTheme.palette
    Text(
        text,
        fontSize = 12.sp,
        color = palette.textTertiary,
        modifier = Modifier.padding(start = 4.dp, top = 6.dp)
    )
}

@Composable
private fun ThemeTile(
    label: String,
    value: String,
    current: String,
    bg: Color,
    surface: Color,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = GitTheme.palette
    val active = value == current
    Column(
        modifier
            .background(if (active) palette.primarySoft.copy(alpha = 0.55f) else palette.surfaceSunken, RoundedCornerShape(14.dp))
            .border(
                if (active) 1.5.dp else 1.dp,
                if (active) palette.primary.copy(alpha = 0.6f) else palette.divider.copy(alpha = 0.7f),
                RoundedCornerShape(14.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = if (active) palette.primaryDeep else palette.text
            )
            Spacer(Modifier.weight(1f))
            if (active) {
                Icon(Icons.Outlined.Check, null, tint = palette.primary, modifier = Modifier.size(14.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.size(14.dp).background(bg, CircleShape).border(1.dp, palette.divider, CircleShape))
            Box(Modifier.size(14.dp).background(surface, CircleShape).border(1.dp, palette.divider, CircleShape))
            Box(Modifier.size(14.dp).background(accent, CircleShape))
        }
    }
}

@Composable
private fun StepButton(text: String, onClick: () -> Unit) {
    val palette = GitTheme.palette
    Box(
        Modifier
            .size(32.dp)
            .background(palette.surfaceSunken, RoundedCornerShape(10.dp))
            .border(1.dp, palette.divider.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = MaterialTheme.typography.titleSmall, color = palette.textSecondary)
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val palette = GitTheme.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = palette.text)
        Spacer(Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = palette.primary,
                uncheckedThumbColor = palette.surface,
                uncheckedTrackColor = palette.surfaceSunken
            )
        )
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    val palette = GitTheme.palette
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textTertiary,
            modifier = Modifier.width(52.dp)
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary,
            modifier = Modifier.weight(1f)
        )
    }
}