package com.trektalk.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.trektalk.app.view.navigation.MainNavGraph
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.presentation.squad.SquadViewModel
import org.koin.androidx.viewmodel.ext.android.viewModel

class MainActivity : ComponentActivity() {
    private val squadViewModel: SquadViewModel by viewModel()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // After the phone is turned, the same intent arrives again. Only the first one counts.
        if (savedInstanceState == null) openInvite(intent)
        setContent {
            TrekTalkTheme {
                MainNavGraph(squadViewModel)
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
