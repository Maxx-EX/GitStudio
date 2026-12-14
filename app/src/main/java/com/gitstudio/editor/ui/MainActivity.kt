package com.gitstudio.editor.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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

        setContent {
            val vm: MainViewModel = viewModel()
            val settings by vm.settings.collectAsStateWithLifecycle()

            GitStudioTheme(mode = settings.themeMode) {
                AppRoot(vm)
            }
        }
    }
}