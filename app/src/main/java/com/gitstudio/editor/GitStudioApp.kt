package com.gitstudio.editor

import android.app.Application

/**
 * 进程入口。真正的初始化都在需要时懒加载：
 * 原生库由 NativeGit 的 init 触发，设置与加密存储由 SettingsStore 构造时打开。
 */
class GitStudioApp : Application() {

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    companion object {
        lateinit var instance: GitStudioApp
            private set
    }
}
