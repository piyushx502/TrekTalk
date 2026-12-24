package com.trektalk.app

import android.content.ComponentCallbacks2
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.app.push.Tap
import com.trektalk.app.push.tapOf
import com.trektalk.app.view.navigation.MainNavGraph
import com.trektalk.design.components.forgetMapPictures
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.data.settings.AppSettings
import com.trektalk.shared.data.settings.Appearance
import com.trektalk.shared.presentation.squad.SquadViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel

/** Behind the buttons of old phones, as Android does it by itself. */
private val LightScrim = Color.argb(0xe6, 0xff, 0xff, 0xff)
private val DarkScrim = Color.argb(0x80, 0x1b, 0x1b, 0x1b)

class MainActivity : ComponentActivity() {
    private val squadViewModel: SquadViewModel by viewModel()
    private val settings: AppSettings by inject()

    /** The notification that was tapped, until its page is open. */
    private val taps = MutableStateFlow<Tap?>(null)

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // Not already when the app is left, because drawing the pictures again would cost more than keeping them.
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) forgetMapPictures()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // After the phone is turned, the same intent arrives again. Only the first one counts.
        if (savedInstanceState == null) open(intent)
        setContent {
            val appearance by settings.appearance.collectAsStateWithLifecycle()
            val isDark = when (appearance) {
                Appearance.LikePhone -> isSystemInDarkTheme()
                Appearance.Light -> false
                Appearance.Dark -> true
            }
            // The signs in the bars of the phone must be seen on the page, whatever the phone itself uses.
            LaunchedEffect(isDark) {
                enableEdgeToEdge(
                    SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { isDark },
                    SystemBarStyle.auto(LightScrim, DarkScrim) { isDark },
                )
            }
            TrekTalkTheme(isDark) {
                val tap by taps.collectAsStateWithLifecycle()
                MainNavGraph(squadViewModel, tap, onTapDone = { taps.value = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        open(intent)
    }

    private fun open(intent: Intent) {
        tapOf(intent)?.let { taps.value = it }
        openInvite(intent)
    }

    private fun openInvite(intent: Intent) {
        if (intent.action != Intent.ACTION_VIEW) return
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        val data = intent.data ?: return
        if (data.scheme != "trektalk" || data.host != "join") return
        intent.dataString?.let(squadViewModel::offerInvite)
    }
}
