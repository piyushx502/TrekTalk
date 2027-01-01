package com.trektalk.app

import android.content.ComponentCallbacks2
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.*
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.app.push.*
import com.trektalk.app.tutorial.TutorialStart
import com.trektalk.app.view.components.PhoneBars
import com.trektalk.app.view.navigation.MainNavGraph
import com.trektalk.design.components.forgetMapPictures
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.data.settings.AppSettings
import com.trektalk.shared.data.settings.Appearance
import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.presentation.squad.SquadViewModel
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel

class MainActivity : ComponentActivity() {
    private val squadViewModel: SquadViewModel by viewModel()
    private val settings: AppSettings by inject()
    private val pendingTap: PendingTap by viewModels()
    private val tutorialStart: TutorialStart by inject()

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
        if (savedInstanceState == null) {
            val (isDirectOpen, hasInvite) = open(intent)
            tutorialStart.onStart(isDirectOpen, hasInvite)
        }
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
                MainNavGraph(squadViewModel, tap, onTapDone = pendingTap::done, tutorialStart = tutorialStart)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val tap = tapOf(intent)
        tap?.let(pendingTap::open)
        // An SOS covers the tutorial and gives it back on the same page; other taps leave it for the next start.
        if (tap != null && tap !is Tap.Alert && tap !is Tap.OwnSos) tutorialStart.close()
        openInvite(intent)
    }

    private fun open(intent: Intent): Pair<Boolean, Boolean> {
        val tap = tapOf(intent)
        tap?.let(pendingTap::open)
        return (tap != null) to openInvite(intent)
    }

    private fun openInvite(intent: Intent): Boolean {
        if (intent.action != Intent.ACTION_VIEW) return false
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return false
        val data = intent.data ?: return false
        if (data.scheme != "trektalk" || data.host != "join") return false
        val text = intent.dataString ?: return false
        squadViewModel.offerInvite(text)
        return squadViewModel.state.value.isSetUp && Invite.find(text) != null
    }
}
