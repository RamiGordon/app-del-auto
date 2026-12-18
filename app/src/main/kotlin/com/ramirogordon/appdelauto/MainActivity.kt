package com.ramirogordon.appdelauto

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ramirogordon.appdelauto.ui.AppRoot
import com.ramirogordon.appdelauto.ui.AppTheme

class MainActivity : ComponentActivity() {
    /** Pantalla pedida por una notificación; la app la abre y la da por atendida. */
    private var requestedRoute by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestedRoute = intent.getStringExtra(EXTRA_ROUTE)
        setContent {
            AppTheme {
                AppRoot(requestedRoute = requestedRoute, onRouteHandled = { requestedRoute = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestedRoute = intent.getStringExtra(EXTRA_ROUTE)
    }

    companion object {
        const val EXTRA_ROUTE = "route"
    }
}
