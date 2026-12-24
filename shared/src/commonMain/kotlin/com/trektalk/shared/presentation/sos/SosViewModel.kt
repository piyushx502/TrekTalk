package com.trektalk.shared.presentation.sos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trektalk.shared.data.phone.TrackingControl
import com.trektalk.shared.data.sos.EmergencyTexts
import com.trektalk.shared.data.sos.SosCenter
import com.trektalk.shared.data.squad.SquadRepository
import com.trektalk.shared.data.squad.SquadStore
import com.trektalk.shared.data.squad.Whereabouts
import com.trektalk.shared.data.squad.WhereaboutsSource
import com.trektalk.shared.data.trek.TrekRecorder
import com.trektalk.shared.domain.sos.OwnSos
import com.trektalk.shared.domain.sos.SosAlert
import com.trektalk.shared.domain.sos.SosAnswer
import com.trektalk.shared.domain.sos.SosAudience
import com.trektalk.shared.domain.sos.TextAbility
import com.trektalk.shared.domain.sos.TextAsk
import com.trektalk.shared.domain.sos.TextStatus
import com.trektalk.shared.domain.sos.dialable
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.presentation.asState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** After this long without being sent, calling 112 becomes the main thing on the screen. */
private const val CALL_INSTEAD_SECONDS = 30

data class SosState(
    /** This phone's own SOS while it is active. */
    val own: OwnSos? = null,
    /** The SOS of others that still matter. */
    val alerts: List<SosAlert> = emptyList(),
    /** Who would get an SOS that is started now. */
    val audience: SosAudience = SosAudience.Nobody,
    val squadCount: Int = 0,
    val emergencyNumber: String = "",
    /** A trek is being recorded. If the SOS still goes to all squads, none was chosen for it. */
    val isOnTrek: Boolean = false,
    /** The user went back to the app while this SOS goes on. */
    val hiddenSosId: Long? = null,
    /** The SOS of somebody else that the user is looking at. */
    val opened: SosAlert? = null,
    val whereabouts: Whereabouts,
    /** What became of the text to the emergency contact during the own SOS. */
    val text: TextStatus = TextStatus.ByHand,
    /** Whether the app may text by itself. */
    val textAbility: TextAbility = TextAbility.Impossible,
    /** Whether a contact that is saved now gets the text by itself, if Android's question is answered with yes. */
    val textsItself: Boolean = false,
    val textAsk: TextAsk = TextAsk.No,
) {
    private val now: Long get() = whereabouts.now

    /** Everyone who has seen this phone's SOS, each person once. */
    val answers: List<SosAnswer> get() = own?.squads.orEmpty().flatMap { it.answers }
        .distinctBy { it.userId ?: it.senderId.toString() }

    /** How many squads have it. */
    val sentCount: Int get() = own?.squads.orEmpty().count { it.sentAt != null }

    /** Every squad has it. */
    val isSent: Boolean get() = sentCount > 0 && sentCount == own?.squads?.size
    val isOwnShown: Boolean get() = own != null && own.sosId != hiddenSosId

    val shouldCallInstead: Boolean
        get() = own != null && answers.isEmpty() && sentCount == 0 &&
            (own.squads.isEmpty() || now - own.startedAt >= CALL_INSTEAD_SECONDS)

    /** An SOS that nobody has seen on this phone comes before one that was opened again. */
    val shownAlert: SosAlert?
        get() = alerts.filter { !it.seen && it.endedAt == null }.minByOrNull { it.time }
            ?: alerts.find { it.isSame(opened) }

    /** What stays at the top of every tab. */
    val reminders: List<SosAlert> get() = alerts.filter { it.seen || it.endedAt != null }

    fun isOld(alert: SosAlert): Boolean = now >= alert.alarmUntil

    /** An SOS that is still being sent stays, so that nobody forgets it. */
    fun mayClose(alert: SosAlert): Boolean = alert.endedAt != null || isOld(alert)
}

/** The SOS of this phone and of others. */
@OptIn(ExperimentalCoroutinesApi::class)
class SosViewModel(
    private val sos: SosCenter,
    private val squads: SquadRepository?,
    private val store: SquadStore,
    private val recorder: TrekRecorder,
    private val control: TrackingControl,
    whereabouts: WhereaboutsSource,
    private val texts: EmergencyTexts,
) : ViewModel() {
    private data class Choices(
        val emergencyNumber: String, val hiddenSosId: Long? = null, val opened: SosAlert? = null,
        val textAsk: TextAsk = TextAsk.No,
    )

    private val choices = MutableStateFlow(Choices(store.emergencyNumber))
    private val around = whereabouts.whereabouts.asState(this, whereabouts.unknown())
    private val squadCount: Flow<Int> = squads?.livingRooms?.map { it.size } ?: flowOf(0)

    private val reach = combine(sos.audience, squadCount, recorder.isRecording, ::Triple)

    private val alarms = combine(sos.own, sos.alerts, reach, choices) { own, alerts, reach, choices ->
        val (audience, squadCount, isOnTrek) = reach
        SosState(
            own, alerts, audience, squadCount, choices.emergencyNumber, isOnTrek, choices.hiddenSosId, choices.opened,
            around.value,
        )
    }

    private val text: Flow<TextStatus> = sos.own.map { it?.sosId }.distinctUntilChanged()
        .flatMapLatest { if (it == null) flowOf(TextStatus.ByHand) else texts.status(it) }

    val state: StateFlow<SosState> = combine(
        alarms, around, text, texts.ability, choices,
    ) { state, around, text, ability, choices ->
        state.copy(
            whereabouts = around, text = text, textAbility = ability,
            textsItself = ability == TextAbility.Allowed || (state.own == null && canAsk(ability)),
            textAsk = if (state.own == null) choices.textAsk else TextAsk.No,
        )
    }
        .asState(
            this,
            SosState(
                own = sos.own.value,
                alerts = sos.alerts.value,
                audience = sos.audienceNow(),
                squadCount = squads?.livingRoomIds?.size ?: 0,
                emergencyNumber = store.emergencyNumber,
                isOnTrek = recorder.isRecording.value,
                whereabouts = around.value,
            ),
        )

    /** Only the held SOS button, or its question for screen readers, calls this. It also sends the text. */
    fun start() {
        // Whatever was asked before must not stand in the way now.
        choices.update { it.copy(textAsk = TextAsk.No) }
        sos.start()
    }

    fun end() = sos.end()

    /** After an SOS on a trek with "Only me", or after leaving the squad that got it. */
    fun tellSquads() = sos.tellSquads()

    fun seen(alert: SosAlert) {
        sos.seen(alert)
        open(alert)
    }

    fun close(alert: SosAlert) = sos.close(alert)

    fun open(alert: SosAlert?) {
        choices.update { it.copy(opened = alert) }
    }

    fun hideOwn() {
        choices.update { it.copy(hiddenSosId = sos.own.value?.sosId) }
    }

    fun openOwn() {
        choices.update { it.copy(hiddenSosId = null) }
    }

    /**
     * An SOS also records a trek, so that the phone keeps its position and its connection with the screen off.
     * Needs the location permission. Nobody was chosen for it, so an old choice must not decide who gets the next SOS.
     * Only a trek that was interrupted goes on with its own.
     */
    fun record() {
        if (recorder.isRecording.value) return
        viewModelScope.launch {
            try {
                if (!recorder.hasUnfinished()) squads?.chooseCompany(null)
            } finally {
                control.start(TrackingMode.Endurance)
            }
        }
    }

    /** It never leaves this phone. Where it is typed, the app also says that it texts by itself. */
    fun setEmergencyNumber(number: String) {
        store.emergencyNumber = number
        choices.update { it.copy(emergencyNumber = number) }
        texts.contactChanged()
        askToTextOnce(TextAsk.OnlyAndroid)
    }

    /** A good moment for the question, if somebody has a contact from before the app could text. */
    fun trekStarted() = askToTextOnce(TextAsk.Explain)

    private fun canAsk(ability: TextAbility) = ability == TextAbility.NotAllowed && !texts.wasAsked

    private fun askToTextOnce(how: TextAsk) {
        val hasNumber = dialable(choices.value.emergencyNumber).isNotEmpty()
        if (hasNumber && canAsk(texts.ability.value)) ask(how)
    }

    private fun ask(how: TextAsk) {
        // A trek can start right after its contact was saved. One question is enough.
        if (sos.own.value == null) choices.update { if (it.textAsk == TextAsk.No) it.copy(textAsk = how) else it }
    }

    val wasAskedToText: Boolean get() = texts.wasAsked

    /** The user wants to allow it. */
    fun askToText() = ask(TextAsk.Explain)

    /** Whatever the answer was, the app does not ask again by itself. */
    fun textQuestionAnswered() {
        texts.wasAsked = true
        choices.update { it.copy(textAsk = TextAsk.No) }
    }

    fun checkTextAbility() = texts.checkAbility()
}
