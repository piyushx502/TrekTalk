package com.trektalk.squad.view.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.Question
import com.trektalk.design.components.QuietButton
import com.trektalk.design.components.SecondButton
import com.trektalk.design.theme.Line
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.Member
import com.trektalk.shared.domain.squad.Role
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.squad.R
import com.trektalk.squad.view.components.Hint
import com.trektalk.squad.view.components.InviteDialog
import com.trektalk.squad.view.components.MemberDialogs
import com.trektalk.squad.view.components.MemberRow
import com.trektalk.squad.view.components.OwnRequest
import com.trektalk.squad.view.components.OwnRow
import com.trektalk.squad.view.components.RequestRow
import com.trektalk.squad.view.components.RulerLegend
import com.trektalk.squad.view.components.isTextLarge
import kotlinx.coroutines.delay

/** With more members than this, each gets a lower row. */
private const val FEW = 4

private const val ARRIVAL_MILLIS = 350

/** Everything about the squad except talking. What is rarely needed comes last. */
@Composable
internal fun InSquad(state: SquadState, actions: SquadActions, emergencyContact: @Composable (Modifier) -> Unit) {
    var leaving by rememberSaveable { mutableStateOf(false) }
    // Not in its row, because a request that arrives can push the row out of sight, and the code would close.
    var inviting by rememberSaveable { mutableStateOf(false) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val now = rememberSeconds()
    val arrival = rememberArrival()
    val list = rememberLazyListState()
    val line = MaterialTheme.colorScheme.outlineVariant
    val isGone = state.link == LinkState.SquadGone

    Box(
        Modifier.fillMaxSize().drawWithContent {
            drawContent()
            // Shows that there is more above. Otherwise the header and the list are one.
            if (list.canScrollBackward) drawRect(line, size = Size(size.width, Line.strong.toPx()))
        },
        Alignment.TopCenter,
    ) {
        LazyColumn(
            Modifier.widthIn(max = MaxWidth.list).fillMaxSize(), list,
            contentPadding = PaddingValues(bottom = Space.l),
        ) {
            // The list holds on to its first row by the key. This one never changes, so a new request comes into view.
            item(key = "top", contentType = "top") { Spacer(Modifier.height(Space.s)) }
            // Nothing else can be done in a squad that no longer exists.
            if (isGone) {
                row("leave now") {
                    SecondButton(
                        stringResource(R.string.leave_squad), onClick = { leaving = true },
                        Modifier.padding(start = Space.l, end = Space.l, bottom = Space.l), enabled = !state.isBusy,
                    )
                }
            }
            answers(state, actions)
            row("you") {
                OwnRow(
                    state.name, state.role, state.isRecording, canInvite = !isGone, onInvite = { inviting = true },
                )
            }
            people(state, now, arrival::value, onOpen = { selectedId = it.userId })
            row("contact") { emergencyContact(Modifier.padding(top = Space.m)) }
            if (!isGone) {
                row("leave") {
                    QuietButton(
                        stringResource(R.string.leave_squad), onClick = { leaving = true },
                        Modifier.padding(horizontal = Space.xs), enabled = !state.isBusy,
                    )
                }
            }
        }
    }

    val invite = state.invite
    if (inviting && invite != null && !isGone) {
        InviteDialog(invite, actions.onShareInvite, onClose = { inviting = false })
    }
    if (leaving) {
        val haptics = LocalHapticFeedback.current
        Question(
            title = stringResource(R.string.leave_question),
            text = stringResource(R.string.leave_text),
            confirm = stringResource(R.string.leave_squad),
            dismiss = stringResource(DesignR.string.cancel),
            onConfirm = {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                actions.onLeave()
            },
            onClose = { leaving = false },
        )
    }
    val selected = selectedId?.let { id ->
        state.members.find { it.userId == id && state.mayChange(it) && !isGone }
    }
    selected?.let { member ->
        MemberDialogs(
            member,
            ownRole = state.role,
            onSetAdmin = { isAdmin -> actions.onSetAdmin(member, isAdmin) },
            onRemove = { actions.onRemove(member) },
            onClose = { selectedId = null },
        )
    }
}

/** What waits for an answer: this phone's own request, and those of others. */
private fun LazyListScope.answers(state: SquadState, actions: SquadActions) {
    val waitingNumber = state.waitingNumber
    if (waitingNumber != null) {
        row("own request") { OwnRequest(waitingNumber, state.isBusy, actions.onCancelRequest) }
    }
    for (request in state.requests) {
        row("request ${request.id}", "request") {
            RequestRow(request, state.isBusy, actions.onAccept, actions.onDecline)
        }
    }
}

private fun LazyListScope.people(
    state: SquadState, now: LongState, arrival: () -> Float, onOpen: (Member) -> Unit,
) {
    val isShort = state.members.size > FEW
    val hasChevrons = state.members.any(state::mayChange)
    row("ruler") {
        if (isShort && !isTextLarge()) {
            RulerLegend(hasChevrons, Modifier.padding(top = Space.s))
        } else {
            Spacer(Modifier.height(Space.s))
        }
    }
    for (member in state.members) {
        row("member ${member.userId}", "person") {
            MemberRow(
                member, isShort, hasChevrons, now::longValue, arrival,
                onOpen = if (state.mayChange(member)) ({ onOpen(member) }) else null,
            )
        }
    }
    when {
        state.members.isEmpty() -> row("hint") { Hint(R.string.nobody_yet) }
        state.role == Role.Creator && state.members.none { it.role == Role.Admin } ->
            row("hint") { Hint(R.string.suggest_admin) }
    }
}

/**
 * Every row has a [key] that stays the same. Without one, a new request would turn the rows below it into other ones,
 * and close a dialog that was opened from them.
 */
private fun LazyListScope.row(key: String, type: String = key, content: @Composable LazyItemScope.() -> Unit) =
    item(key, type) {
        val motion = MaterialTheme.motionScheme
        Column(
            Modifier.animateItem(motion.defaultEffectsSpec(), motion.defaultSpatialSpec(), motion.fastEffectsSpec()),
        ) { content() }
    }

@Composable
private fun rememberSeconds(): LongState {
    val now = remember { mutableLongStateOf(System.currentTimeMillis() / 1000) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now.longValue = System.currentTimeMillis() / 1000
                delay(5_000)
            }
        }
    }
    return now
}

/** The marks on the rulers go to their places once, when the squad appears. Scrolling does not start it again. */
@Composable
private fun rememberArrival(): State<Float> {
    var hasArrived by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { hasArrived = true }
    return animateFloatAsState(if (hasArrived) 1f else 0f, tween(ARRIVAL_MILLIS), label = "arrival")
}
