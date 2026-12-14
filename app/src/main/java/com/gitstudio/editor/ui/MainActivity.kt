package com.gitstudio.editor.ui

import android.content.pm.ActivityInfo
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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gitstudio.editor.MainViewModel
import com.gitstudio.editor.data.DataMigrator
import com.gitstudio.editor.ui.theme.GitStudioTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DataMigrator.run(this)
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
