package com.trektalk.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.trektalk.app.ui.SquadViewModel
import com.trektalk.app.ui.TrekTalkApp
import com.trektalk.app.ui.theme.TrekTalkTheme

class MainActivity : ComponentActivity() {
    private val squadViewModel: SquadViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // After the phone is turned, the same intent arrives again. Only the first one counts.
        if (savedInstanceState == null) openInvite(intent)
        setContent {
            TrekTalkTheme {
                TrekTalkApp(squadViewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openInvite(intent)
    }

    private fun openInvite(intent: Intent) {
        if (intent.action == Intent.ACTION_VIEW) intent.dataString?.let(squadViewModel::offerInvite)
    }
}
