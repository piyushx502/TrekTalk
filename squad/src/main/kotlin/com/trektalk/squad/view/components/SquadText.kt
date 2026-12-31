package com.trektalk.squad.view.components

import androidx.annotation.StringRes
import androidx.compose.runtime.*
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.trektalk.shared.domain.chat.ChatPreview
import com.trektalk.shared.domain.squad.*
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.squad.R
import kotlinx.coroutines.delay

/** Screen readers say the digits one by one, because two people compare them. */
internal fun spokenDigits(number: String): String = number.toList().joinToString(" ")

/** A squad without a name and without anybody else still needs something to call it. */
@Composable
internal fun SquadSummary.name(): String = title ?: stringResource(R.string.squad_no_name)

/** Only those who may answer a request see it. */
internal val SquadSummary.shownRequests: List<JoinRequest> get() = if (role.isInCharge) requests else emptyList()

/** The number in the list: what was not read yet, and who wants to join. A muted squad does not count its messages. */
internal fun SquadSummary.newCount(preview: ChatPreview?): Int =
    shownRequests.size + if (isMuted || preview == null) 0 else preview.unread

/** No squad is connected, so the page says it once. */
internal val SquadState.isOffline: Boolean
    get() = squads.any { it.link == LinkState.NoConnection } && squads.none { it.link == LinkState.Connected }

@Composable
internal fun peopleText(count: Int): String = pluralStringResource(R.plurals.squad_people, count, count)

@Composable
internal fun onlineText(squad: SquadSummary, now: Long): String = when {
    squad.members.isEmpty() -> stringResource(R.string.squad_only_you)
    squad.members.none { squad.isOnline(it, now) } -> stringResource(R.string.squad_nobody_online)
    else -> stringResource(R.string.squad_some_online, squad.online(now), squad.people)
}

@Composable
private fun roleText(role: Role): String? = when (role) {
    Role.Creator -> stringResource(R.string.squad_creator)
    Role.Admin -> stringResource(R.string.squad_admin)
    Role.Member -> null
}

/** The role comes first, and what follows it does not begin a sentence. [silent] is in seconds, null if never seen. */
@Composable
internal fun roleAndSeen(role: Role, silent: Long?, isOnline: Boolean): String {
    val first = roleText(role)

    // The second text is for after a role.
    fun choose(@StringRes alone: Int, @StringRes afterRole: Int) = if (first == null) alone else afterRole
    val seen = when {
        silent == null -> stringResource(choose(R.string.squad_seen_never, R.string.squad_seen_never_after_role))

        isOnline -> stringResource(choose(R.string.squad_online, R.string.squad_online_after_role))

        silent < 3600 ->
            stringResource(choose(R.string.squad_seen_minutes, R.string.squad_seen_minutes_after_role), silent / 60)

        silent < 48 * 3600 ->
            stringResource(choose(R.string.squad_seen_hours, R.string.squad_seen_hours_after_role), silent / 3600)

        else -> stringResource(choose(R.string.squad_seen_days, R.string.squad_seen_days_after_role), silent / 86_400)
    }
    return if (first == null) seen else stringResource(R.string.squad_role_and_seen, first, seen)
}

@Composable
internal fun ownRoleText(role: Role): String = roleText(role) ?: stringResource(R.string.squad_member)

/** The time in Unix seconds, every few seconds while the app is on screen. Read it as late as possible. */
@Composable
internal fun rememberSeconds(): LongState {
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
