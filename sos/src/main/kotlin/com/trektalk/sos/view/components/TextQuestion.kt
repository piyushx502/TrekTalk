package com.trektalk.sos.view.components

import android.Manifest
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.components.PageSheet
import com.trektalk.design.components.PillButton
import com.trektalk.design.components.openAppSettings
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.sos.TextAsk
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.sos.R

/**
 * Explains the automatic text before Android asks whether TrekTalk may send SMS. After a contact was saved only
 * Android asks, because that sheet has explained it. The view model decides when, and an SOS takes the question away.
 */
@Composable
fun TextQuestion(viewModel: SosViewModel, sosButton: @Composable (Modifier) -> Unit) {
    val state = viewModel.state.collectAsStateWithLifecycle()
    val textAsk by remember(state) { derivedStateOf { state.value.textAsk } }
    val activity = LocalActivity.current
    fun mayExplain() = activity?.shouldShowRequestPermissionRationale(Manifest.permission.SEND_SMS) == true
    var isBlocked by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isAllowed ->
        viewModel.checkTextAbility()
        // Android asks no more after two refusals. Then only its settings help, but only somebody who came for it.
        if (!isAllowed && isBlocked && !mayExplain()) activity?.openAppSettings()
    }
    // The permission can also be changed in Android's settings.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.checkTextAbility() }
    fun ask(wasAsked: Boolean) {
        // An SOS may have started while the sheet was sinking.
        if (viewModel.state.value.own == null) {
            isBlocked = wasAsked && !mayExplain()
            request.launch(Manifest.permission.SEND_SMS)
        }
    }
    LaunchedEffect(textAsk) {
        if (textAsk == TextAsk.OnlyAndroid) {
            ask(viewModel.wasAskedToText)
            viewModel.textQuestionAnswered()
        }
    }
    if (textAsk == TextAsk.Explain) {
        PageSheet(stringResource(R.string.text_question), viewModel::textQuestionAnswered, sosButton) { close ->
            TextQuestionContent(
                onContinue = {
                    val wasAsked = viewModel.wasAskedToText
                    close { ask(wasAsked) }
                },
                onLater = { close { } },
            )
        }
    }
}

@Composable
internal fun TextQuestionContent(onContinue: () -> Unit, onLater: () -> Unit) {
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    Column(Modifier.padding(top = Space.m), Arrangement.spacedBy(Space.m)) {
        Text(
            stringResource(R.string.text_question_what), Modifier.padding(horizontal = Space.xs), page.content,
            style = type.bodyLarge,
        )
        Text(
            stringResource(R.string.text_question_next), Modifier.padding(horizontal = Space.xs), page.quiet,
            style = type.bodyMedium,
        )
        PillButton(stringResource(R.string.text_question_continue), onContinue, Modifier.fillMaxWidth())
        PillButton(stringResource(R.string.text_question_later), onLater, Modifier.fillMaxWidth(), isQuiet = true)
    }
}
