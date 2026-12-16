package com.gitstudio.editor.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.gitstudio.editor.core.GitEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

data class AiPending(val prompt: String, val stages: List<String>)

data class AppSettings(
    val themeMode: String = "LIGHT",
    val fontSize: Int = 14,
    val showLineNumbers: Boolean = true,
    val autoIndent: Boolean = true,
    val trimOnSave: Boolean = false,
    val wordWrap: Boolean = false,
    val autoSave: Boolean = true,
    val autoSaveDelayMs: Int = 1200,
    val backupRetention: Int = 50,
    val autoBackup: Boolean = true,
    val autoBackupMinutes: Int = 15,
    val backupKeepDays: Int = 7,
    val tabletLandscape: Boolean = true,
    val lockPortraitPhone: Boolean = false,
    val author: String = "",
    val email: String = "",
    val remote: RemoteConfig = RemoteConfig(),
    /** 新建远程仓库默认私有（false = public，默认公开，免得建完自己都看不见） */
    val newRepoPrivate: Boolean = false,
    val ai: AiConfig = AiConfig(),
    /** 助手每次问答是否把整个项目正文装进上下文 */
    val aiReadProject: Boolean = true,
    /** 是否分批把整个仓库读完再回答 */
    val aiFullRead: Boolean = true
)

/**
 * 设置与凭据。Token 使用 EncryptedSharedPreferences（AES256-GCM）落盘，
 * 明文永远不会出现在普通偏好或日志里。
 */
class SettingsStore(context: Context) {

    private val prefs: SharedPreferences

    init {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        prefs = EncryptedSharedPreferences.create(
            context,
            "gitstudio_secure",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    private val _settings = MutableStateFlow(load())

    val settings: StateFlow<AppSettings> = _settings

    val current: AppSettings get() = _settings.value

    fun load(): AppSettings {
        val remoteJson = prefs.getString("remote", null)
        val remote = remoteJson?.let {
            runCatching {
                val o = JSONObject(it)
                RemoteConfig(
                    url = o.optString("url"),
                    token = o.optString("token"),
                    author = o.optString("author"),
                    email = o.optString("email"),
                    branch = o.optString("branch", "main")
                )
            }.getOrNull()
        } ?: RemoteConfig()

        val ai = prefs.getString("ai", null)?.let {
            runCatching {
                val o = JSONObject(it)
                AiConfig(
                    baseUrl = o.optString("baseUrl", "https://api.openai.com/v1"),
                    model = o.optString("model", "gpt-4o-mini"),
                    key = o.optString("key", "")
                )
            }.getOrNull()
        } ?: AiConfig()

        return AppSettings(
            themeMode = prefs.getString("theme", "LIGHT") ?: "LIGHT",
            fontSize = prefs.getInt("fontSize", 14),
            showLineNumbers = prefs.getBoolean("lineNumbers", true),
            autoIndent = prefs.getBoolean("autoIndent", true),
            trimOnSave = prefs.getBoolean("trimOnSave", false),
            wordWrap = prefs.getBoolean("wordWrap", false),
            autoSave = prefs.getBoolean("autoSave", true),
            autoSaveDelayMs = prefs.getInt("autoSaveDelay", 1200),
            backupRetention = prefs.getInt("retention", 50),
            autoBackup = prefs.getBoolean("autoBackup", true),
            autoBackupMinutes = prefs.getInt("autoBackupMinutes", 15),
            backupKeepDays = prefs.getInt("backupKeepDays", 7),
            tabletLandscape = prefs.getBoolean("tabletLandscape", true),
            lockPortraitPhone = prefs.getBoolean("lockPortraitPhone", false),
            author = prefs.getString("author", "") ?: "",
            email = prefs.getString("email", "") ?: "",
            remote = remote,
            ai = ai,
            newRepoPrivate = prefs.getBoolean("newRepoPrivate", false),
            aiReadProject = prefs.getBoolean("aiReadProject", true),
            aiFullRead = prefs.getBoolean("aiFullRead", true)
        )
    }

    /** 中断现场：上次的提问 + 已经走到哪几步，重启后可以接着来 */
    fun saveAiPending(prompt: String, stages: List<String>) {
        runCatching {
            val obj = JSONObject()
                .put("prompt", prompt)
                .put("stages", JSONArray(stages))
            prefs.edit().putString("ai_pending", obj.toString()).apply()
        }
    }

    fun loadAiPending(): AiPending? = runCatching {
        val raw = prefs.getString("ai_pending", null) ?: return null
        val obj = JSONObject(raw)
        val stages = mutableListOf<String>()
        val arr = obj.optJSONArray("stages") ?: JSONArray()
        for (i in 0 until arr.length()) stages += arr.optString(i)
        AiPending(obj.optString("prompt"), stages)
    }.getOrNull()

    fun clearAiPending() {
        prefs.edit().remove("ai_pending").apply()
    }

    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        prefs.edit()
            .putString("theme", next.themeMode)
            .putInt("fontSize", next.fontSize)
            .putBoolean("lineNumbers", next.showLineNumbers)
            .putBoolean("autoIndent", next.autoIndent)
            .putBoolean("trimOnSave", next.trimOnSave)
            .putBoolean("wordWrap", next.wordWrap)
            .putBoolean("autoSave", next.autoSave)
            .putInt("autoSaveDelay", next.autoSaveDelayMs)
            .putInt("retention", next.backupRetention)
            .putBoolean("autoBackup", next.autoBackup)
            .putInt("autoBackupMinutes", next.autoBackupMinutes)
            .putInt("backupKeepDays", next.backupKeepDays)
            .putBoolean("tabletLandscape", next.tabletLandscape)
            .putBoolean("lockPortraitPhone", next.lockPortraitPhone)
            .putBoolean("newRepoPrivate", next.newRepoPrivate)
            .putBoolean("aiReadProject", next.aiReadProject)
            .putBoolean("aiFullRead", next.aiFullRead)
            .putString("author", next.author)
            .putString("email", next.email)
            .apply()
        saveRemote(next.remote)
        saveAi(next.ai)
    }

    fun saveAi(ai: AiConfig) {
        val json = JSONObject().apply {
            put("baseUrl", ai.baseUrl)
            put("model", ai.model)
            put("key", ai.key)
        }.toString()
        prefs.edit().putString("ai", json).apply()
    }

    fun saveRemote(remote: RemoteConfig) {
        val json = JSONObject().apply {
            put("url", remote.url)
            put("token", remote.token)
            put("author", remote.author)
            put("email", remote.email)
            put("branch", remote.branch)
        }.toString()
        prefs.edit().putString("remote", json).apply()
    }

    /** 未配置作者时用设备信息兜底 */
    fun identity(engine: GitEngine): Pair<String, String> {
        val s = _settings.value
        val author = s.author.ifBlank { s.remote.author }
        val email = s.email.ifBlank { s.remote.email }
        return if (author.isBlank()) "GitStudio User" to email.ifBlank { "gitstudio@local" }
        else author to email.ifBlank { "gitstudio@local" }
    }
}