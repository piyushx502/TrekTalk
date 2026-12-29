package com.trektalk.sos.view.screens

import android.Manifest
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.agoText
import com.trektalk.design.components.hasPreciseLocation
import com.trektalk.design.components.openAppSettings
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
import com.trektalk.shared.domain.sos.OwnSos
import com.trektalk.shared.domain.sos.TextStatus
import com.trektalk.shared.presentation.sos.SosState
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.sos.R
import com.trektalk.sos.view.components.FullScreen
import com.trektalk.sos.view.components.KeyPair
import com.trektalk.sos.view.components.OLD_SECONDS
import com.trektalk.sos.view.components.PageCard
import com.trektalk.sos.view.components.PageKey
import com.trektalk.sos.view.components.PageNotice
import com.trektalk.sos.view.components.PageParts
import com.trektalk.sos.view.components.PageSign
import com.trektalk.sos.view.components.ProblemLine
import com.trektalk.sos.view.components.Room
import com.trektalk.sos.view.components.RoomOf
import com.trektalk.sos.view.components.SafeSheet
import com.trektalk.sos.view.components.SosPage
import com.trektalk.sos.view.components.SquadCards
import com.trektalk.sos.view.components.TextLine
import com.trektalk.sos.view.components.isProblem
import com.trektalk.sos.view.components.leftToRight
import com.trektalk.sos.view.components.offers
import com.trektalk.sos.view.components.offersText
import com.trektalk.sos.view.components.ownLook
import com.trektalk.sos.view.components.seenBy
import com.trektalk.sos.view.components.textWords
import com.trektalk.sos.view.util.Reach
import com.trektalk.sos.view.util.clockTime
import com.trektalk.sos.view.util.coordinates
import com.trektalk.sos.view.util.hasIt
import com.trektalk.sos.view.util.openDialler
import com.trektalk.sos.view.util.openMessage
import com.trektalk.sos.view.util.reach

/** What the user can do during the own SOS. */
internal class OwnActions(
    val onCall: () -> Unit,
    val onText: () -> Unit,
    val onTellSquads: () -> Unit,
    val onAllowLocation: () -> Unit,
    val onHide: () -> Unit,
    val onEnd: () -> Unit,
    /** With several contacts, each has a key of its own. */
    val onTextTo: (String) -> Unit = {},
)

@Composable
internal fun OwnSosRoute(viewModel: SosViewModel, allState: State<SosState>) {
    val state by allState
    val sos = state.own ?: return
    val context = LocalContext.current
    var mayLocate by remember { mutableStateOf(context.hasPreciseLocation()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { mayLocate = context.hasPreciseLocation() }
    val askForLocation = rememberLocationQuestion {
        mayLocate = context.hasPreciseLocation()
        if (mayLocate) viewModel.followPosition()
    }
    val actions = OwnActions(
        onCall = context::openDialler,
        onText = { context.openMessage(state.emergencyNumber, state.whereabouts.position, state.whereabouts.now) },
        onTellSquads = { viewModel.tellSquads() },
        onAllowLocation = askForLocation,
        onHide = viewModel::hideOwn,
        onEnd = viewModel::end,
        onTextTo = { context.openMessage(it, state.whereabouts.position, state.whereabouts.now) },
    )
    OwnSosScreen(state, sos, mayLocate, actions)
}

/** Lets Android ask for the location, or opens its settings if it asks no more. [onAnswer] looks at what is allowed. */
@Composable
internal fun rememberLocationQuestion(onAnswer: () -> Unit): () -> Unit {
    val activity = LocalActivity.current
    val context = LocalContext.current
    fun mayExplain() =
        activity?.shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION) == true
    var isBlocked by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        onAnswer()
        // Whoever has refused just now, in Android's own question, does not want the settings.
        if (!context.hasPreciseLocation() && isBlocked && !mayExplain()) context.openAppSettings()
    }
    return {
        isBlocked = !mayExplain()
        request.launch(
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
        )
    }
}

@Composable
internal fun OwnSosScreen(state: SosState, sos: OwnSos, mayLocate: Boolean, actions: OwnActions) {
    // An answer for one SOS must not end the next one.
    var ending by rememberSaveable(sos.sosId) { mutableStateOf(false) }
    FullScreen(
        title = stringResource(R.string.sos_is_on),
        onDismiss = actions.onHide,
        look = ownLook(),
        parts = ownParts(state, sos, mayLocate, actions, onAskEnd = { ending = true }),
    )
    if (ending) {
        SafeSheet(
            sos.squads.size, tellsContact = state.text is TextStatus.Sent, onEnd = actions.onEnd,
            onClose = { ending = false }, severalContacts = state.hasSeveralContacts,
        )
    }
}

/** The same without a window of its own, for previews. */
@Composable
internal fun OwnSosPage(state: SosState, sos: OwnSos, mayLocate: Boolean, actions: OwnActions) = SosPage(
    title = stringResource(R.string.sos_is_on),
    look = ownLook(),
    parts = ownParts(state, sos, mayLocate, actions, onAskEnd = actions.onEnd),
)

private fun ownParts(
    state: SosState, sos: OwnSos, mayLocate: Boolean, actions: OwnActions, onAskEnd: () -> Unit,
): PageParts {
    val leave: @Composable () -> Unit = {
        KeyPair(
            { PageKey(stringResource(R.string.back_to_app), actions.onHide, it) },
            { PageKey(stringResource(R.string.i_am_safe), onAskEnd, it) },
        )
    }
    return PageParts(
        status = { OwnStatus(state, sos) },
        facts = { room ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Before the facts, because something can be done about it.
                if (!mayLocate) {
                    PageNotice(stringResource(R.string.sos_no_permission), DesignR.drawable.ic_location_off) {
                        PageKey(stringResource(DesignR.string.allow), actions.onAllowLocation)
                    }
                }
                if (room == Room.Low) Texting(state, sos, room, actions)
                OwnFacts(state, sos, actions)
                if (room == Room.Low) leave()
            }
        },
        // Above Call 112, so that both can grow upwards. Below it, a tap at that moment would hit the wrong one.
        actions = { room -> Texting(state, sos, room, actions) },
        call = {
            val type = MaterialTheme.typography
            val isHuge = isCallHuge(state, sos)
            PageKey(
                stringResource(R.string.call_112), actions.onCall, isMain = true, icon = DesignR.drawable.ic_call,
                height = when {
                    isHuge -> HugeCall
                    sos.onlyContact && !isTextFirst(state) && state.text !is TextStatus.Sent -> LargeKey
                    else -> TouchSize.button
                },
                style = if (isHuge) type.headlineMedium else type.labelLarge,
            )
        },
        below = { leave() },
    )
}

private val SosState.hasSeveralContacts get() = texts.size > 1

/** The larger of the two main keys on a trek with "Only me". */
private val LargeKey = 64.dp

/** If the SOS does not get through, nothing on the screen is larger than Call 112. */
private val HugeCall = 88.dp
private val HugeText = 72.dp

/** The user must press send, and there is somebody to send it to. */
private fun isTextFirst(state: SosState) = state.text == TextStatus.ByHand && state.emergencyNumber.isNotEmpty()

/** A text to the emergency contact is no failure, so there the keys keep their usual size. */
private fun isCallHuge(state: SosState, sos: OwnSos) = state.shouldCallInstead && !sos.onlyContact

/**
 * The text to the emergency contact, and what the app cannot do. The lines between the text and Call 112 keep them
 * apart: when Call 112 grows, a tap that was meant for the text must not hit it.
 */
@Composable
private fun Texting(state: SosState, sos: OwnSos, room: Room, actions: OwnActions) {
    val canTellSquads = (sos.onlyContact || sos.squads.isEmpty()) && state.squadCount > 0
    if (canTellSquads) {
        // At the top, so that nothing else comes under the finger when this key is gone.
        val text = if (state.squadCount == 1) R.string.tell_squad else R.string.tell_squads
        PageKey(stringResource(text), actions.onTellSquads, icon = DesignR.drawable.ic_squad)
    }
    val isByHand = state.text == TextStatus.ByHand
    // On a trek with "Only me", it is the most important line of the page and stands at the top.
    if (!isByHand && !sos.onlyContact) TextLine(state.text, state.texts)
    val isMain = sos.onlyContact && isTextFirst(state)
    val key = @Composable { onClick: () -> Unit ->
        PageKey(
            stringResource(R.string.text_contact), onClick, isMain = isMain, icon = DesignR.drawable.ic_sms,
            height = when {
                isMain -> LargeKey
                isCallHuge(state, sos) && room != Room.Beside -> HugeText
                else -> TouchSize.button
            },
        )
    }
    if (state.hasSeveralContacts) {
        // Their keys stand with their names.
    } else if (state.offersText) {
        key(actions.onText)
    } else if (canTellSquads) {
        RoomOf { key {} }
    }
    val limits = stringResource(R.string.not_emergency_services)
    Text(
        if (sos.onlyContact && isByHand) "${stringResource(R.string.text_not_seen)} $limits" else limits,
        color = LocalPageColors.current.quiet, style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun OwnStatus(state: SosState, sos: OwnSos) = Column(
    Modifier.fillMaxWidth().padding(horizontal = Space.l).padding(top = Space.s),
    Arrangement.spacedBy(Space.xs),
) {
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    val reach = sos.reach
    Text(
        stringResource(R.string.sos_is_on), Modifier.semantics { heading() }, page.content,
        style = type.headlineMedium,
    )
    WhoKnows(state, sos, reach)
    val more = when (reach) {
        Reach.OnlyContact ->
            if (state.text == TextStatus.ByHand) R.string.trekking_alone else R.string.trekking_alone_texted
        Reach.Partly, Reach.Sent -> R.string.it_repeats
        Reach.NoSquad, Reach.NotSent -> null
    }
    if (more != null) Text(stringResource(more), color = page.quiet, style = type.bodyLarge)
}

/**
 * Who has seen the SOS, or how far it got. Only this is read out at once when it changes, never a time or an age. The
 * first line stays the same text in every state, so that a change is always announced.
 */
@Composable
private fun WhoKnows(state: SosState, sos: OwnSos, reach: Reach) {
    // On the texts themselves, because a change is announced only from there.
    val spoken = Modifier.semantics { liveRegion = LiveRegionMode.Assertive }
    val type = MaterialTheme.typography
    val someone = stringResource(DesignR.string.someone)
    val lines = when (reach) {
        Reach.OnlyContact -> listOf(textWords(state.text, state.texts))

        // The emergency contact may still get it.
        Reach.NoSquad -> listOf(
            stringResource(
                when {
                    state.text == TextStatus.ByHand ->
                        if (state.squadCount > 0) R.string.sos_left_squad else R.string.sos_no_squad
                    state.squadCount > 0 -> R.string.sos_left_squad_texted
                    else -> R.string.sos_no_squad_texted
                },
            ),
        )

        Reach.NotSent -> listOf(stringResource(R.string.sos_not_sent))

        Reach.Partly -> listOfNotNull(
            stringResource(R.string.sent_to_some, sos.squads.count { it.hasIt }, sos.squads.size),
            state.answers.takeIf { it.isNotEmpty() }?.let { seenBy(it) },
        )

        Reach.Sent -> state.answers.map { stringResource(R.string.has_seen_it, it.name ?: someone) }
            .ifEmpty { listOf(stringResource(R.string.sos_sent)) }
    }
    val isProblem = reach == Reach.NoSquad || reach == Reach.NotSent ||
        (reach == Reach.OnlyContact && state.text.isProblem)
    val color = if (isProblem) MaterialTheme.colorScheme.error else LocalPageColors.current.content
    val large = type.titleLarge.copy(fontSize = 24.sp, lineHeight = 30.sp, lineBreak = LineBreak.Heading)
    lines.forEachIndexed { index, line ->
        Row(Modifier, Arrangement.spacedBy(Space.s), Alignment.CenterVertically) {
            if (isProblem) Icon(painterResource(DesignR.drawable.ic_warning), null, Modifier.size(28.dp), tint = color)
            val isSmall = lines.size > 2 || (reach == Reach.Partly && index > 0)
            Text(line, spoken, color, style = if (isSmall) type.titleMedium else large)
        }
    }
}

/** What is known, from what matters most now. The position may have to be read out to 112. */
@Composable
private fun OwnFacts(state: SosState, sos: OwnSos, actions: OwnActions) {
    val isSeveral = state.hasSeveralContacts
    if (sos.squads.size > 1) SquadCards(sos.squads)
    if (sos.onlyContact) {
        if (isSeveral) ContactsCard(state, actions.onTextTo) else ContactCard(state)
    }
    PositionCard(state, sos)
    // Somebody who sees a wrong number here can still call.
    if (!sos.onlyContact) {
        if (isSeveral) {
            ContactsCard(state, actions.onTextTo)
        } else if (state.text != TextStatus.ByHand) {
            ContactCard(state)
        }
    }
}

/** Every contact, what became of their text, and a key to text by hand whoever has not got it. */
@Composable
private fun ContactsCard(state: SosState, onTextTo: (String) -> Unit) = PageCard {
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    Text(
        stringResource(R.string.contacts_title), Modifier.padding(top = Space.xs).semantics { heading() },
        page.quiet, style = type.bodySmall,
    )
    state.texts.forEach { (contact, status) ->
        val who = contact.name.ifEmpty { leftToRight(contact.number) }
        Column(Modifier.padding(vertical = Space.xs), Arrangement.spacedBy(Space.xs)) {
            Column(Modifier.semantics(mergeDescendants = true) { }) {
                Text(who, color = page.content, style = type.titleMedium)
                val word = when (status) {
                    is TextStatus.Sent -> R.string.contact_sent
                    is TextStatus.Sending, TextStatus.Trying -> R.string.contact_sending
                    else -> R.string.contact_not_sent
                }
                Text(stringResource(word), color = page.quiet, style = type.bodyLarge)
            }
            if (state.offers(status)) {
                PageKey(
                    stringResource(R.string.text_who, who), { onTextTo(contact.number) },
                    icon = DesignR.drawable.ic_sms,
                )
            }
        }
    }
}

@Composable
private fun ContactCard(state: SosState) = PageCard {
    val number = state.emergencyNumber
    val name = state.contacts.firstOrNull()?.name.orEmpty()
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    Row(
        Modifier.padding(vertical = Space.xs).semantics(mergeDescendants = true) { },
        Arrangement.spacedBy(Space.m), Alignment.CenterVertically,
    ) {
        PageSign { Icon(painterResource(DesignR.drawable.ic_contact), null, Modifier.size(24.dp), page.content) }
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.contact_title), color = page.quiet, style = type.bodySmall)
            if (number.isEmpty()) {
                Text(stringResource(R.string.no_contact_saved), color = page.content, style = type.titleSmall)
            } else {
                if (name.isNotEmpty()) Text(name, color = page.content, style = type.titleSmall)
                val large = type.titleLarge.copy(fontSize = 20.sp, lineHeight = 26.sp)
                Text(leftToRight(number), color = page.content, style = large)
            }
        }
    }
}

private fun isPositionInText(status: TextStatus) =
    status == TextStatus.ByHand || (status is TextStatus.Sent && status.hasPosition)

@Composable
private fun PositionCard(state: SosState, sos: OwnSos) = PageCard {
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    val point = state.whereabouts.position
    if (point != null) {
        val age = state.whereabouts.now - point.time / 1000
        Column(Modifier.padding(vertical = Space.xs).semantics(mergeDescendants = true) { }) {
            val label = stringResource(R.string.your_position, agoText(age))
            // From then on, the phone may be somewhere else by now.
            if (age >= OLD_SECONDS) ProblemLine(label) else Text(label, color = page.quiet, style = type.bodySmall)
            // As large as the line allows. The numbers keep their order also where people read from right to left.
            Text(
                coordinates(point.latitude, point.longitude), color = page.content, maxLines = 1, softWrap = false,
                style = type.headlineSmall.copy(textDirection = TextDirection.Ltr),
                autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = type.headlineSmall.fontSize),
            )
            if (sos.onlyContact && isPositionInText(state.text)) {
                Text(stringResource(R.string.position_in_text), color = page.quiet, style = type.bodySmall)
            }
        }
    } else {
        val isLeftOut = sos.onlyContact && state.text == TextStatus.ByHand
        val text = if (isLeftOut) R.string.no_position_in_text else R.string.no_position_yet
        Text(stringResource(text), Modifier.padding(vertical = Space.s), page.content, style = type.titleSmall)
    }
    // Only if every squad has it. Otherwise it would look as if all of them did.
    sos.sentAt?.takeIf { state.isSent }?.let {
        Text(
            stringResource(R.string.last_sent, LocalContext.current.clockTime(it)),
            Modifier.padding(vertical = Space.xs), page.quiet, style = type.bodySmall,
        )
    }
}
