package com.trektalk.squad.view.components

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.trektalk.design.R as DesignR
import com.trektalk.shared.domain.squad.Member
import com.trektalk.shared.domain.squad.Role
import com.trektalk.squad.R

@Composable
internal fun MemberDialogs(
    member: Member,
    ownRole: Role,
    onSetAdmin: (Boolean) -> Unit,
    onRemove: () -> Unit,
    onClose: () -> Unit,
) {
    var removing by remember { mutableStateOf(false) }
    if (removing) {
        Question(
            title = stringResource(R.string.remove_question, member.name),
            text = stringResource(R.string.remove_text),
            action = stringResource(R.string.remove),
            onConfirm = onRemove,
            onClose = onClose,
        )
        return
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(member.name) },
        text = {
            Column {
                if (ownRole == Role.Creator) {
                    val isAdmin = member.role == Role.Admin
                    TextButton(
                        onClick = {
                            onSetAdmin(!isAdmin)
                            onClose()
                        },
                    ) {
                        Text(stringResource(if (isAdmin) R.string.remove_admin else R.string.make_admin))
                    }
                }
                TextButton(onClick = { removing = true }) { Text(stringResource(R.string.remove_from_squad)) }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(DesignR.string.close)) } },
    )
}

@Composable
internal fun Question(title: String, text: String, action: String, onConfirm: () -> Unit, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(
                onClick = {
                    onClose()
                    onConfirm()
                },
            ) { Text(action) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(DesignR.string.cancel)) } },
    )
}
