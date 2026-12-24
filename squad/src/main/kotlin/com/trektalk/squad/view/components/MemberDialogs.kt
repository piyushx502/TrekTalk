package com.trektalk.squad.view.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.Question
import com.trektalk.design.components.SecondButton
import com.trektalk.design.components.TrekTalkDialog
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
    var removing by rememberSaveable { mutableStateOf(false) }
    if (removing) {
        val haptics = LocalHapticFeedback.current
        Question(
            title = stringResource(R.string.remove_question, member.name),
            text = stringResource(R.string.remove_text),
            confirm = stringResource(R.string.remove),
            dismiss = stringResource(DesignR.string.cancel),
            onConfirm = {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onRemove()
            },
            onClose = onClose,
        )
        return
    }
    TrekTalkDialog(
        onDismiss = onClose,
        title = member.name,
        confirm = { SecondButton(stringResource(DesignR.string.close), onClose, isWide = false) },
    ) {
        if (ownRole == Role.Creator) {
            val isAdmin = member.role == Role.Admin
            SecondButton(
                stringResource(if (isAdmin) R.string.remove_admin else R.string.make_admin),
                onClick = {
                    onSetAdmin(!isAdmin)
                    onClose()
                },
            )
        }
        SecondButton(stringResource(R.string.remove_from_squad), onClick = { removing = true })
    }
}
