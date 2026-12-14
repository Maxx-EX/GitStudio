package com.gitstudio.editor.ui

import android.content.pm.ActivityInfo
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

        // 首帧就转好，避免竖屏闪一下再横过来
        val smallest = resources.configuration.smallestScreenWidthDp
        if (smallest >= 600) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }

        setContent {
            val vm: MainViewModel = viewModel()
            val settings by vm.settings.collectAsStateWithLifecycle()

            // 平板默认锁横屏：7 寸以上按最短边 >= 600dp 判断，手机不受影响
            LaunchedEffect(settings.tabletLandscape, settings.lockPortraitPhone) {
                val smallest = resources.configuration.smallestScreenWidthDp
                val tablet = smallest >= 600 ||
                    resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE &&
                    resources.configuration.screenWidthDp >= 900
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
}