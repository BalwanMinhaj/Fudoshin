package com.unhooked.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import com.unhooked.app.data.apps.AppIconLoader
import com.unhooked.app.ui.components.LocalAppIconLoader
import com.unhooked.app.ui.navigation.UnhookedRoot
import com.unhooked.app.ui.theme.UnhookedTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var iconLoader: AppIconLoader

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            UnhookedTheme {
                CompositionLocalProvider(LocalAppIconLoader provides iconLoader) {
                    UnhookedRoot()
                }
            }
        }
    }
}
