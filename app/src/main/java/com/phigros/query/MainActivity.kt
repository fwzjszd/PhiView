package com.phigros.query

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.phigros.query.ui.AgreementScreen
import com.phigros.query.ui.AppRoot
import com.phigros.query.ui.PhiQuerySplash
import com.phigros.query.ui.PhigrosTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: AppViewModel = viewModel()
            var splashVisible by remember { mutableStateOf(savedInstanceState == null) }
            PhigrosTheme(
                themeModeValue = viewModel.settings.themeMode,
                fontColorValue = viewModel.settings.fontColorMode,
                glassEnabled = viewModel.settings.glassEnabled,
            ) {
                Box(Modifier.fillMaxSize()) {
                    if (viewModel.agreementAccepted) {
                        AppRoot(viewModel)
                    } else {
                        AgreementScreen(
                            active = !splashVisible,
                            onAccept = viewModel::acceptAgreement,
                        )
                    }
                    if (splashVisible) {
                        PhiQuerySplash(onFinished = { splashVisible = false })
                    }
                }
            }
        }
    }
}
