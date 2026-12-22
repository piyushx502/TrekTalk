package com.trektalk.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.trektalk.app.ui.TrekTalkApp
import com.trektalk.app.ui.theme.TrekTalkTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TrekTalkTheme {
                TrekTalkApp()
            }
        }
    }
}
