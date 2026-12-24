package com.trektalk.shared.presentation.push

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trektalk.shared.data.push.PushAddress
import com.trektalk.shared.data.push.PushState
import com.trektalk.shared.data.push.TestResult
import com.trektalk.shared.data.sos.SosCenter
import com.trektalk.shared.presentation.asState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** How far a test alarm got. */
enum class TestAlarm { No, Sending, Sent, TooMany, NoConnection, NoAddress, Failed }

data class PushUiState(
    val push: PushState = PushState.NoSquad,
    /** The app should explain now what notifications are for. */
    val isQuestionDue: Boolean = false,
    val test: TestAlarm = TestAlarm.No,
)

/** Notifications while the app is closed: the question, and what Trek check says about them. */
class PushViewModel(private val address: PushAddress, private val sos: SosCenter) : ViewModel() {
    private val test = MutableStateFlow(TestAlarm.No)

    /** The user came for the question themselves. */
    private val isWanted = MutableStateFlow(false)

    val state: StateFlow<PushUiState> = combine(
        address.state, address.wasAsked, sos.own, sos.alerts, combine(test, isWanted, ::Pair),
    ) { push, wasAsked, own, alerts, (test, isWanted) ->
        // Nothing may stand in the way of an SOS.
        val isCalm = own == null && alerts.none { !it.seen && it.endedAt == null }
        PushUiState(push, push == PushState.NotAsked && isCalm && (!wasAsked || isWanted), test)
    }.asState(this, PushUiState(address.state.value))

    val wasAsked: Boolean get() = address.wasAsked.value

    fun ask() {
        isWanted.value = true
    }

    fun agreed() {
        isWanted.value = false
        address.agree()
    }

    /** Not now. Trek check offers it again. */
    fun putOff() {
        isWanted.value = false
        address.setAsked()
    }

    /** Android's question was answered, or the user comes back from its settings. */
    fun look() = address.look()

    /** An SOS may have started while the explanation was sinking. */
    val mayAskAndroid: Boolean get() = sos.own.value == null

    fun sendTestAlarm() {
        if (test.value == TestAlarm.Sending) return
        test.value = TestAlarm.Sending
        viewModelScope.launch {
            test.value = when (address.sendTestAlarm()) {
                TestResult.Sent -> TestAlarm.Sent
                TestResult.TooMany -> TestAlarm.TooMany
                TestResult.NoConnection -> TestAlarm.NoConnection
                TestResult.NoAddress -> TestAlarm.NoAddress
                TestResult.Failed -> TestAlarm.Failed
            }
        }
    }
}
