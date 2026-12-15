package com.gitstudio.editor.ui

import android.Manifest
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import android.graphics.Rect
import android.os.Build
import android.util.DisplayMetrics
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gitstudio.editor.MainViewModel
import com.gitstudio.editor.data.DataMigrator
import com.gitstudio.editor.ui.theme.GitStudioTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DataMigrator.run(this)
        ensureStorageAccess()
        enableEdgeToEdge()

        // 判断是不是平板：用窗口最大边界的短边换算成 dp，
        // 比 smallestScreenWidthDp 可靠（横屏时它会被配置改成横屏宽度）。
        val tablet = isTabletDevice()

        // 首帧就转好，避免竖屏闪一下再横过去
        if (tablet) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }

        setContent {
            val vm: MainViewModel = viewModel()
            val settings by vm.settings.collectAsStateWithLifecycle()

            // 平板默认锁横屏；手机端可单独锁竖屏
            LaunchedEffect(settings.tabletLandscape, settings.lockPortraitPhone) {
                requestedOrientation = when {
                    tablet && settings.tabletLandscape ->
                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    !tablet && settings.lockPortraitPhone ->
                        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    else -> ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
                }
            }

            GitStudioTheme(mode = settings.themeMode) {
                AppRoot(vm)
            }
        }
    }

    /**
     * 仓库要落在 /storage/emulated/0/GitStudio，需要「所有文件访问」权限；
     * 没授权就先把系统设置页拉起来，用户拒绝也照样能退回应用目录。
     */
    private fun ensureStorageAccess() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                if (!Environment.isExternalStorageManager()) {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                    startActivity(intent)
                }
            } else {
                val granted = checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                    PackageManager.PERMISSION_GRANTED
                if (!granted) {
                    requestPermissions(
                        arrayOf(
                            Manifest.permission.WRITE_EXTERNAL_STORAGE,
                            Manifest.permission.READ_EXTERNAL_STORAGE
                        ),
                        1001
                    )
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // 切后台/退出前把没保存的编辑内容全部落盘，避免被系统回收丢改动
        runCatching {
            val vm = ViewModelProvider(this)[MainViewModel::class.java]
            vm.saveAllTabs(silent = true)
        }
    }

    /** 短边 >= 600dp 视为平板 */
    private fun isTabletDevice(): Boolean {
        val bounds = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            windowManager.maximumWindowMetrics.bounds
        } else {
            @Suppress("DEPRECATION")
            val dm: DisplayMetrics = resources.displayMetrics
            Rect(0, 0, dm.widthPixels, dm.heightPixels)
        }
        val shortSide = minOf(bounds.width(), bounds.height()).toFloat()
        val dp = shortSide / resources.displayMetrics.density
        return dp >= 600f
    }
}
