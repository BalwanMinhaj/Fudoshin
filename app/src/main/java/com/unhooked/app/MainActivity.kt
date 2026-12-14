package com.unhooked.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.unhooked.app.data.apps.AppIconLoader
import com.unhooked.app.ui.components.LocalAppIconLoader
import com.unhooked.app.ui.navigation.UnhookedRoot
import com.unhooked.app.ui.theme.UnhookedTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var iconLoader: AppIconLoader

    /** Opened from the "filter is off" notification or block screen: go to the filter setup. */
    private var openFilter by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) openFilter = intent.wantsFilter()
        setContent {
            UnhookedTheme {
                CompositionLocalProvider(LocalAppIconLoader provides iconLoader) {
                    UnhookedRoot(openAdultFilter = openFilter, onOpened = { openFilter = false })
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.wantsFilter()) openFilter = true
    }

    private fun Intent?.wantsFilter() = this?.getStringExtra(EXTRA_OPEN) == OPEN_ADULT_FILTER

    companion object {
        private const val EXTRA_OPEN = "open"
        private const val OPEN_ADULT_FILTER = "adult_filter"

        fun openAdultFilter(context: Context): Intent =
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(EXTRA_OPEN, OPEN_ADULT_FILTER)
    }
}
