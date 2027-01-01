package com.trektalk.app.tutorial

import com.trektalk.shared.data.settings.AppSettings
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

enum class TutorialStep {
    Checking,
    WaitingForInvite,
    AutoOpen,
    FromSettings,
    Closed,
    ;

    val isOpen: Boolean get() = this == AutoOpen || this == FromSettings
}

/** Decides who sees the tutorial and when. Whoever already uses the app does not get it. Call it on the main thread. */
class TutorialStart(
    private val settings: AppSettings,
    private val hasTrek: suspend () -> Boolean,
    private val hasSquad: () -> Boolean,
    private val hasName: () -> Boolean,
    private val hasContact: () -> Boolean,
    private val io: CoroutineContext,
) {
    private val mutableStep = MutableStateFlow(firstStep())
    val step: StateFlow<TutorialStep> = mutableStep.asStateFlow()
    private var isInviteFirst = false

    private fun firstStep() = if (settings.tutorialSeen.value) TutorialStep.Closed else TutorialStep.Checking

    /** A notification, the widget and the held icon open at once. The tutorial then waits for the next start. */
    fun onStart(isDirectOpen: Boolean, hasInvite: Boolean) {
        isInviteFirst = hasInvite
        mutableStep.value = if (isDirectOpen) TutorialStep.Closed else firstStep()
    }

    suspend fun decide() {
        val isUsed = try {
            !settings.tutorialPending && withContext(io) { hasTrek() || hasSquad() || hasName() || hasContact() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Nobody knows, so it does not come now and may come at the next start.
            null
        }
        if (mutableStep.value != TutorialStep.Checking) return
        if (isUsed == true) settings.setTutorialSeen()
        if (isUsed == false) settings.setTutorialPending(true)
        mutableStep.value = when {
            isUsed != false -> TutorialStep.Closed
            isInviteFirst -> TutorialStep.WaitingForInvite
            else -> TutorialStep.AutoOpen
        }
    }

    /** An invite goes before the tutorial, which comes back after it. */
    fun onInviteOpen(isOpen: Boolean) {
        isInviteFirst = isOpen
        mutableStep.value = when (val now = mutableStep.value) {
            TutorialStep.AutoOpen -> if (isOpen) TutorialStep.WaitingForInvite else now
            TutorialStep.WaitingForInvite -> if (isOpen) now else TutorialStep.AutoOpen
            TutorialStep.FromSettings -> if (isOpen) TutorialStep.Closed else now
            else -> now
        }
    }

    fun openFromSettings() {
        mutableStep.value = TutorialStep.FromSettings
    }

    /** Leaves the tutorial without counting it as seen. */
    fun close() {
        mutableStep.value = TutorialStep.Closed
    }

    fun finish() {
        settings.setTutorialSeen()
        close()
    }
}
