package com.trektalk.squad.view.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.components.*
import com.trektalk.design.theme.Space
import com.trektalk.shared.presentation.push.PushViewModel
import com.trektalk.squad.R
import kotlinx.coroutines.delay

/** So long nothing else was open, such as the invite of a new squad. */
private const val CALM_MILLIS = 1_000L

/**
 * Explains once what Google gets, before Android asks whether TrekTalk may show notifications. The view model decides
 * when, and an SOS takes the question away.
 */
@Composable
fun PushQuestion(viewModel: PushViewModel, sosButton: @Composable (Modifier) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    fun mayExplain() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        activity?.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) == true
    var isBlocked by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isAllowed ->
        viewModel.look()
        // Android asks no more after two refusals. Then only its settings help, but only somebody who came for it.
        if (!isAllowed && isBlocked && !mayExplain()) activity?.openAppSettings()
    }
    // The permission can also be changed in Android's settings.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.look() }

    if (!isTimeFor(state.isQuestionDue)) return
    var isAgreed by rememberSaveable { mutableStateOf(false) }
    PageSheet(
        stringResource(R.string.push_question),
        onClose = { if (!isAgreed) viewModel.putOff() }, sosButton,
    ) { close ->
        PushQuestionContent(
            onContinue = {
                isAgreed = true
                val wasAsked = viewModel.wasAsked
                close {
                    viewModel.agreed()
                    val needsAnswer = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        activity?.hasPermission(Manifest.permission.POST_NOTIFICATIONS) == false
                    if (needsAnswer && viewModel.mayAskAndroid) {
                        isBlocked = wasAsked && !mayExplain()
                        request.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            },
            onLater = { close { } },
        )
    }
}

/** Whether a question that [isDue] may be shown now. Once it is shown, it stays until it is no longer due. */
@Composable
private fun isTimeFor(isDue: Boolean): Boolean {
    var isShown by rememberSaveable { mutableStateOf(false) }
    // Another sheet has a window of its own and takes the focus. Two on top of each other would confuse.
    val isFree = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(isDue, isFree) {
        if (!isDue) {
            isShown = false
        } else if (isFree && !isShown) {
            delay(CALM_MILLIS)
            isShown = true
        }
    }
    return isShown && isDue
}

@Composable
internal fun PushQuestionContent(onContinue: () -> Unit, onLater: () -> Unit) {
    Column(Modifier.padding(top = Space.m), Arrangement.spacedBy(Space.m)) {
        MainText(
            stringResource(R.string.push_question_what), Modifier.padding(horizontal = Space.xs),
            style = MaterialTheme.typography.bodyLarge,
        )
        SheetText(stringResource(R.string.push_question_next))
        PillButton(stringResource(R.string.push_question_continue), onContinue, Modifier.fillMaxWidth())
        PillButton(stringResource(R.string.push_question_later), onLater, Modifier.fillMaxWidth(), isQuiet = true)
    }
}
