package com.trektalk.squad.view.components

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * What became of something the user did, for the sheets. They lie over the place where the app shows its messages, so
 * an open sheet says it by itself.
 */
@Stable
internal class SquadNews {
    private var openSheets = 0

    var problem: String? by mutableStateOf(null)
        private set

    /** A squad that was just made. Its invite has not been shown yet. */
    var created: String? by mutableStateOf(null)

    /** The squad whose name and picture were just saved. */
    var savedLook: String? by mutableStateOf(null)

    fun sheetOpened() {
        openSheets++
    }

    fun sheetClosed() {
        openSheets--
    }

    /** False if no sheet is open that could show it. */
    fun tell(text: String): Boolean {
        if (openSheets == 0) return false
        problem = text
        return true
    }

    /** Call it before something new is tried. */
    fun clear() {
        problem = null
        savedLook = null
    }
}

/** The effects arrive in [SquadOverlay], above all screens, and are needed on the Squad tab. */
internal val squadNews = SquadNews()
