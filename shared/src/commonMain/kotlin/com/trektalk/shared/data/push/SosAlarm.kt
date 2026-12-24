package com.trektalk.shared.data.push

import com.trektalk.shared.storage.LocalSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Android stops a short service after 3 minutes. */
const val CLOSED_ALARM_SECONDS = 170L
const val TEST_ALARM_SECONDS = 15L

/**
 * The only one that switches the siren, so one SOS never rings twice. While the app is on screen or records a trek,
 * [ringing] alone decides, as before. A closed app rings for a few minutes at a time. All of it runs on one thread.
 */
class SosAlarm(
    /** Every SOS that must sound the alarm. */
    ringing: Flow<Set<String>>,
    /** On screen, or recording a trek. */
    isOpen: Flow<Boolean>,
    private val siren: Siren,
    private val phone: PushPhone,
    private val settings: LocalSettings,
    private val scope: CoroutineScope,
) {
    /** One time that the alarm of a closed app began. If it is not [isHeld], Android must play it. */
    data class Call(val count: Int = 0, val isHeld: Boolean = true)

    private val mutableCalls = MutableStateFlow(Call())
    val calls: StateFlow<Call> = mutableCalls.asStateFlow()

    private var isDue = false
    private var isOpen = false
    private var isHeld = false
    private var holding: Job? = null
    private var testing: Job? = null

    /** Signals about an SOS that the phone could not fetch yet. */
    private val unknown = mutableSetOf<Any>()

    private val isWanted get() = isDue || unknown.isNotEmpty() || testing != null

    init {
        scope.launch {
            isOpen.distinctUntilChanged().collect { open ->
                val wasOpen = this@SosAlarm.isOpen
                this@SosAlarm.isOpen = open
                // Whoever leaves the app during an alarm still needs it, whatever Android allows.
                val hasLeft = wasOpen && !open
                if (hasLeft && isWanted && !isHeld) start(Notice.General.Sos, isSure = true)
                update()
            }
        }
        scope.launch { ringing.collect(::changed) }
    }

    /** A closed app can also find an SOS while it looks for a message. An earlier start may have rung for it. */
    private fun changed(ringing: Set<String>) {
        val rung = settings.texts(RUNG)
        if (ringing != rung) settings.setTexts(RUNG, ringing)
        isDue = ringing.isNotEmpty()
        if ((ringing - rung).isEmpty()) update() else ring()
    }

    /** Starts the alarm of a closed app, or starts it again. Does nothing while it rings. */
    private fun ring(first: Notice = Notice.General.Sos) {
        if (!isOpen && !isHeld && phone.isSosOn()) start(first)
        update()
    }

    private fun start(first: Notice, isSure: Boolean = false) {
        isHeld = siren.hold(first) || isSure
        mutableCalls.update { Call(it.count + 1, isHeld) }
        holding?.cancel()
        holding = scope.launch {
            delay(CLOSED_ALARM_SECONDS * 1000)
            // The next signal of the server starts it again.
            if (isHeld) letGo()
            update()
        }
    }

    /**
     * Rings for a [signal] whose SOS is not known yet, until [found] or [forget]. Somebody who shares two squads with
     * this phone causes two signals for one SOS, and the second one must not start the alarm again.
     */
    fun ringFor(signal: Any) {
        unknown += signal
        if (holding?.isActive == true) update() else ring()
    }

    /** What the signal meant is now known. If [isDue], the alarm goes on without a pause. */
    fun found(signal: Any, isDue: Boolean) {
        unknown -= signal
        this.isDue = isDue
        update()
    }

    fun forget(signal: Any) {
        unknown -= signal
        update()
    }

    /** The user has opened the app. An SOS that it finds then rings by itself. */
    fun forgetAll() {
        unknown.clear()
        update()
    }

    fun startTest() {
        testing?.cancel()
        testing = scope.launch {
            delay(TEST_ALARM_SECONDS * 1000)
            endTest()
        }
        ring(Notice.Test)
    }

    fun endTest() {
        val test = testing ?: return
        testing = null
        test.cancel()
        update()
    }

    private fun letGo() {
        isHeld = false
        siren.letGo()
    }

    private fun update() {
        val rings = isWanted && (isOpen || isHeld)
        siren.ring(rings)
        if (!isWanted) {
            holding?.cancel()
            if (isHeld) letGo()
        }
    }

    private companion object {
        const val RUNG = "rungSos"
    }
}
