package com.phigros.query

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.phigros.query.ui.AppRoot
import com.phigros.query.ui.PhigrosTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: AppViewModel = viewModel()
            PhigrosTheme(
                themeModeValue = viewModel.settings.themeMode,
                fontColorValue = viewModel.settings.fontColorMode,
                glassEnabled = viewModel.settings.glassEnabled,
            ) {
                AppRoot(viewModel)
            }
        }
    }
}
