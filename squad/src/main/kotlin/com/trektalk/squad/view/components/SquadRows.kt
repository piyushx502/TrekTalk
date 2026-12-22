package com.trektalk.squad.view.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.shared.data.squad.ONLINE_SECONDS
import com.trektalk.shared.domain.squad.JoinRequest
import com.trektalk.shared.domain.squad.Member
import com.trektalk.shared.domain.squad.Role
import com.trektalk.squad.R

@Composable
internal fun OwnRequest(number: String, isBusy: Boolean, onCancel: () -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(R.string.waiting_other_squad)) },
        supportingContent = { Text(stringResource(R.string.check_number, number)) },
        trailingContent = {
            TextButton(onClick = onCancel, enabled = !isBusy) {
                Text(stringResource(DesignR.string.cancel))
            }
        },
    )
    HorizontalDivider()
}

@Composable
internal fun RequestRow(
    request: JoinRequest,
    isBusy: Boolean,
    onAccept: (JoinRequest) -> Unit,
    onDecline: (JoinRequest) -> Unit,
) {
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.wants_to_join, request.name), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.check_number, request.checkNumber))
            Text(stringResource(R.string.check_number_help), style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { onDecline(request) }, enabled = !isBusy, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.decline))
                }
                Button(onClick = { onAccept(request) }, enabled = !isBusy, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.accept))
                }
            }
        }
    }
}

@Composable
internal fun MemberRow(member: Member, now: Long, modifier: Modifier) {
    val silent = member.lastSeen?.let { now - it }
    val seen = when {
        silent == null -> stringResource(R.string.never_seen)
        silent <= ONLINE_SECONDS -> stringResource(R.string.online)
        silent < 3600 -> stringResource(R.string.seen_minutes, silent / 60)
        silent < 48 * 3600 -> stringResource(R.string.seen_hours, silent / 3600)
        else -> stringResource(R.string.seen_days, silent / 86_400)
    }
    ListItem(
        modifier = modifier,
        overlineContent = roleLabel(member.role),
        headlineContent = { Text(member.name) },
        supportingContent = { Text(seen) },
        trailingContent = { member.batteryPercent?.let { Text(stringResource(DesignR.string.battery, it)) } },
    )
}

internal fun roleLabel(role: Role): (@Composable () -> Unit)? = when (role) {
    Role.Creator -> {
        { Text(stringResource(R.string.role_creator)) }
    }
    Role.Admin -> {
        { Text(stringResource(R.string.role_admin)) }
    }
    Role.Member -> null
}

@Composable
internal fun Hint(@StringRes text: Int) = Text(stringResource(text), Modifier.padding(16.dp))
