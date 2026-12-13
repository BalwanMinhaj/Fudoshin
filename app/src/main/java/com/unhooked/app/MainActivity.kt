package com.unhooked.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.unhooked.app.ui.navigation.UnhookedNavRoot
import com.unhooked.app.ui.theme.UnhookedTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            UnhookedTheme {
                UnhookedNavRoot()
            }
        }
    }
}
