package com.trektalk.app

import android.content.ComponentCallbacks2
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.app.push.PendingTap
import com.trektalk.app.push.tapOf
import com.trektalk.app.view.components.PhoneBars
import com.trektalk.app.view.navigation.MainNavGraph
import com.trektalk.design.components.forgetMapPictures
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.data.settings.AppSettings
import com.trektalk.shared.data.settings.Appearance
import com.trektalk.shared.presentation.squad.SquadViewModel
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel

class MainActivity : ComponentActivity() {
    private val squadViewModel: SquadViewModel by viewModel()
    private val settings: AppSettings by inject()
    private val pendingTap: PendingTap by viewModels()

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // Not already when the app is left, because drawing the pictures again would cost more than keeping them.
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) forgetMapPictures()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Before Android 12 the logo is the window's own picture. It must not show behind the app.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) window.setBackgroundDrawableResource(R.color.ground)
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
            PhoneBars(isDark)
            TrekTalkTheme(isDark) {
                val tap by pendingTap.tap.collectAsStateWithLifecycle()
                MainNavGraph(squadViewModel, tap, onTapDone = pendingTap::done)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        open(intent)
    }

    private fun open(intent: Intent) {
        tapOf(intent)?.let(pendingTap::open)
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
