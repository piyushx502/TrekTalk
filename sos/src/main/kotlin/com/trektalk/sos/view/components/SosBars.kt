package com.trektalk.sos.view.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.R as DesignR
import com.trektalk.design.theme.SosRed
import com.trektalk.shared.domain.sos.SosAlert
import com.trektalk.shared.presentation.sos.SosState
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.sos.R

/** Reminders at the top of every tab for as long as an SOS matters. */
@Composable
fun SosBars(viewModel: SosViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SosBars(state, onOpenOwn = viewModel::openOwn, onOpen = viewModel::open, onClose = viewModel::close)
}

@Composable
private fun SosBars(
    state: SosState,
    onOpenOwn: () -> Unit,
    onOpen: (SosAlert) -> Unit,
    onClose: (SosAlert) -> Unit,
) {
    val reminders = state.reminders
    if (state.own == null && reminders.isEmpty()) return
    val someone = stringResource(DesignR.string.someone)
    Surface(color = SosRed, contentColor = Color.White) {
        Column(Modifier.fillMaxWidth().statusBarsPadding()) {
            if (state.own != null) {
                val status = when {
                    state.answers.isNotEmpty() ->
                        stringResource(
                            R.string.has_seen_it,
                            state.answers.joinToString {
                                it.name ?: someone
                            },
                        )
                    state.roomId == null -> stringResource(R.string.sos_no_squad_short)
                    state.isSent -> stringResource(R.string.sos_sent)
                    else -> stringResource(R.string.sos_not_sent)
                }
                Bar(stringResource(R.string.own_sos_bar, status), onOpenOwn, stringResource(R.string.open), onOpenOwn)
            }
            for (alert in reminders) {
                val name = alert.name ?: someone
                val text = when {
                    alert.endedAt != null -> stringResource(R.string.is_safe, name)
                    state.isOld(alert) -> stringResource(R.string.old_sos, name)
                    else -> stringResource(DesignR.string.needs_help, name)
                }
                val mayClose = state.mayClose(alert)
                Bar(
                    text,
                    onOpen = { onOpen(alert) },
                    action = if (mayClose) stringResource(DesignR.string.close) else stringResource(R.string.open),
                    onAction = { if (mayClose) onClose(alert) else onOpen(alert) },
                )
            }
        }
    }
}

@Composable
private fun Bar(text: String, onOpen: () -> Unit, action: String, onAction: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f).padding(vertical = 8.dp), fontWeight = FontWeight.Bold)
        TextButton(onClick = onAction, colors = ButtonDefaults.textButtonColors(contentColor = Color.White)) {
            Text(action)
        }
    }
}
