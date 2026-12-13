package com.gitstudio.editor.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Save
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gitstudio.editor.MainViewModel
import com.gitstudio.editor.data.AppSettings
import com.gitstudio.editor.data.RemoteConfig
import com.gitstudio.editor.editor.LanguageRegistry
import com.gitstudio.editor.ui.components.SectionCard
import com.gitstudio.editor.ui.theme.GitTheme

@Composable
fun SettingsScreen(vm: MainViewModel, settings: AppSettings) {
    val palette = GitTheme.palette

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
        modifier = Modifier.fillMaxSize().background(palette.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("设置", style = MaterialTheme.typography.headlineSmall, color = palette.text)
        }

        // 外观
        item {
            SectionCard(title = "外观", subtitle = "低饱和浅色，长时间看不累") {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeChip("浅色", "LIGHT", settings.themeMode) {
                            vm.updateSettings { it.copy(themeMode = "LIGHT") }
                        }
                        ThemeChip("护眼", "EYE", settings.themeMode) {
                            vm.updateSettings { it.copy(themeMode = "EYE") }
                        }
                        ThemeChip("深色", "DARK", settings.themeMode) {
                            vm.updateSettings { it.copy(themeMode = "DARK") }
                        }
                        ThemeChip("跟随系统", "SYSTEM", settings.themeMode) {
                            vm.updateSettings { it.copy(themeMode = "SYSTEM") }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "字号 ${settings.fontSize}sp",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    Slider(
                        value = settings.fontSize.toFloat(),
                        onValueChange = { v ->
                            vm.updateSettings { it.copy(fontSize = v.toInt()) }
                        },
                        valueRange = 11f..22f,
                        steps = 10
                    )
                    ToggleRow("显示行号", settings.showLineNumbers) { checked ->
                        vm.updateSettings { it.copy(showLineNumbers = checked) }
                    }
                    ToggleRow("自动换行", settings.wordWrap) { checked ->
                        vm.updateSettings { it.copy(wordWrap = checked) }
                    }
                }
            }
        }

        // 编辑与保存
        item {
            SectionCard(title = "编辑与保存", subtitle = "自动保存只写本地，不会替你提交") {
                Column {
                    ToggleRow("自动保存", settings.autoSave) { checked ->
                        vm.updateSettings { it.copy(autoSave = checked) }
                    }
                    Text(
                        "停止输入 ${settings.autoSaveDelayMs} 毫秒后保存",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textTertiary
                    )
                    Slider(
                        value = settings.autoSaveDelayMs.toFloat(),
                        onValueChange = { v ->
                            vm.updateSettings { it.copy(autoSaveDelayMs = (v / 100).toInt() * 100) }
                        },
                        valueRange = 400f..3000f,
                        steps = 25
                    )
                }
            }
        }

        // 备份
        item {
            SectionCard(title = "备份策略", subtitle = "超出数量的旧快照会自动清理") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "保留 ${settings.backupRetention} 份",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.text,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = {
                            vm.updateSettings { it.copy(backupRetention = (it.backupRetention - 5).coerceAtLeast(5)) }
                            vm.showMessage("已调整为 ${(settings.backupRetention - 5).coerceAtLeast(5)} 份")
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) { Text("-5") }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = {
                            vm.updateSettings { it.copy(backupRetention = (it.backupRetention + 5).coerceAtMost(100)) }
                            vm.showMessage("已调整为 ${(settings.backupRetention + 5).coerceAtMost(100)} 份")
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) { Text("+5") }
                }
            }
        }

        // 身份
        item {
            SectionCard(title = "提交身份", subtitle = "写入 author / committer 行") {
                Column {
                    OutlinedTextField(
                        value = author,
                        onValueChange = { author = it },
                        label = { Text("用户名") },
                        leadingIcon = { Icon(Icons.Outlined.Person, null, Modifier.size(18.dp)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("邮箱") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            vm.updateSettings { it.copy(author = author, email = email) }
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

        // 远端
        item {
            SectionCard(
                title = "GitHub 远端",
                subtitle = "Token 使用 AES-256 加密存储在本机"
            ) {
                Column {
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("仓库地址") },
                        leadingIcon = { Icon(Icons.Outlined.Link, null, Modifier.size(18.dp)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = token,
                        onValueChange = { token = it },
                        label = { Text("Personal Access Token") },
                        singleLine = true,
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
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                vm.saveRemote(
                                    RemoteConfig(url, token, author, email, branch)
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.primary)
                        ) { Text("保存配置") }
                        OutlinedButton(
                            onClick = {
                                vm.saveRemote(RemoteConfig(url, token, author, email, branch))
                                vm.testConnection()
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("测试连接") }
                    }
                }
            }
        }

        // AI
        item {
            SectionCard(
                title = "助手",
                subtitle = if (settings.ai.ready) "已连接 ${settings.ai.model}" else "可选，不填也能用本地分析"
            ) {
                Column {
                    OutlinedTextField(
                        value = aiBase,
                        onValueChange = { aiBase = it },
                        label = { Text("接口地址") },
                        placeholder = { Text("https://api.openai.com/v1") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = aiModel,
                        onValueChange = { aiModel = it },
                        label = { Text("模型") },
                        placeholder = { Text("gpt-4o-mini / deepseek-chat") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = aiKey,
                        onValueChange = { aiKey = it },
                        label = { Text("API Key") },
                        singleLine = true,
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
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "兼容 OpenAI 协议的服务都能接：DeepSeek、Moonshot、通义、本机 Ollama。密钥与 Token 一样加密存储。",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textTertiary
                    )
                    Spacer(Modifier.height(10.dp))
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

        // 关于
        item {
            SectionCard(title = "关于", subtitle = "GitStudio 0.1.0") {
                Column {
                    InfoLine("界面", "Kotlin + Jetpack Compose")
                    InfoLine("内核", "C11 + NDK（对象库 / 索引 / pack / smart-http）")
                    InfoLine("语法高亮", "已注册 ${LanguageRegistry.all.size} 种语言")
                    InfoLine(
                        "扩展名",
                        LanguageRegistry.supportedExtensions.take(24).joinToString(" ") { ".$it" } + " …"
                    )
                }
            }
        }

        item { Spacer(Modifier.height(28.dp)) }
    }
}

@Composable
private fun ThemeChip(label: String, value: String, current: String, onClick: () -> Unit) {
    val palette = GitTheme.palette
    val active = value == current
    Row(
        modifier = Modifier
            .background(
                if (active) palette.primarySoft else palette.surfaceSunken,
                RoundedCornerShape(10.dp)
            )
            .border(
                1.dp,
                if (active) palette.primary.copy(alpha = 0.5f) else palette.divider,
                RoundedCornerShape(10.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            when (value) {
                "DARK" -> Icons.Outlined.DarkMode
                "EYE" -> Icons.Outlined.Palette
                else -> Icons.Outlined.LightMode
            },
            null,
            tint = if (active) palette.primary else palette.textTertiary,
            modifier = Modifier.size(14.dp)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            label,
            fontSize = 11.5.sp,
            color = if (active) palette.primaryDeep else palette.textSecondary
        )
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val palette = GitTheme.palette
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = palette.text)
        Spacer(Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    val palette = GitTheme.palette
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textTertiary,
            modifier = Modifier.width(70.dp)
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary,
            modifier = Modifier.weight(1f)
        )
    }
}