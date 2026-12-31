package com.trektalk.squad.view.screens

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import com.trektalk.shared.data.chat.Recording
import com.trektalk.shared.domain.chat.MAX_CHAT_TEXT
import com.trektalk.shared.presentation.chat.ChatState
import com.trektalk.squad.view.components.chat.fitting
import com.trektalk.squad.view.components.photos.ChatDrafts
import com.trektalk.squad.view.components.photos.textOf
import kotlinx.coroutines.flow.drop

/** A message counts as read only while the chat itself is in front: not below a sheet, and not while it still grows. */
@Composable
internal fun OnScreen(isCovered: Boolean, onOnScreen: (Boolean) -> Unit) {
    val isInFront = LocalWindowInfo.current.isWindowFocused && !isCovered
    LifecycleResumeEffect(isInFront, onOnScreen) {
        onOnScreen(isInFront)
        onPauseOrDispose { onOnScreen(false) }
    }
}

/** Nobody can see that a recording goes on once the chat is left. What was recorded waits. */
@Composable
internal fun StopRecording(recording: () -> Recording?, onStop: () -> Unit) {
    val activity = LocalActivity.current
    LifecycleStartEffect(onStop) {
        onStopOrDispose { if (recording().isRunning && activity?.isChangingConfigurations != true) onStop() }
    }
}

/** Nobody touches the phone while they speak. If it went dark, the recording would stop. */
@Composable
internal fun KeepScreenOn(recording: () -> Recording?) {
    val view = LocalView.current
    val newest by rememberUpdatedState(recording)
    val isRecording by remember { derivedStateOf { newest().isRunning } }
    DisposableEffect(view, isRecording) {
        view.keepScreenOn = isRecording
        onDispose { view.keepScreenOn = false }
    }
}

private val Recording?.isRunning: Boolean get() = this != null && !isStopped

/** What is being written. It comes back when the chat is opened again. */
@Stable
internal class Draft(text: MutableState<TextFieldValue>, isRead: MutableState<Boolean>) {
    var text by text

    /** What was typed before the chat was left is here again. */
    var isRead by isRead
}

@Composable
internal fun rememberDraft(chat: ChatState, onDraft: (String, Boolean) -> Unit): Draft {
    val text = rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    val isRead = rememberSaveable { mutableStateOf(false) }
    val draft = remember(text, isRead) { Draft(text, isRead) }
    LaunchedEffect(chat.isKnown) {
        if (chat.isKnown && !draft.isRead) {
            // Whoever was faster than the storage keeps their own words.
            if (draft.text.text.isEmpty()) draft.text = textOf(chat.draft)
            draft.isRead = true
        }
    }
    val save by rememberUpdatedState(onDraft)
    LaunchedEffect(draft, draft.isRead) {
        if (draft.isRead) snapshotFlow { draft.text.text }.drop(1).collect { save(it, false) }
    }
    DisposableEffect(draft) { onDispose { if (draft.isRead) save(draft.text.text, true) } }
    return draft
}

/** Words for photos that were not sent go on in the message field. What does not fit waits until it is empty. */
@Composable
internal fun TakeWordsLeft(drafts: ChatDrafts, draft: Draft) = LaunchedEffect(drafts, draft) {
    snapshotFlow { Triple(draft.isRead, drafts.wordsLeft, draft.text.text) }.collect { (isRead, left, typed) ->
        if (!isRead || left.isEmpty()) return@collect
        val all = if (typed.isBlank()) fitting(textOf(left)).text else typed.trimEnd() + "\n" + left
        if (all.length > MAX_CHAT_TEXT) return@collect
        draft.text = textOf(all)
        drafts.wordsLeft = if (typed.isBlank()) left.substring(all.length) else ""
    }
}

/** The keyboard goes when a page comes over the chat. A message that is gone does not open again when it is back. */
@Composable
internal fun TidyWhenCovered(isCovered: Boolean, isKnown: Boolean, open: ChatOpen) {
    val focusManager = LocalFocusManager.current
    LaunchedEffect(!isCovered, isKnown) {
        if (isCovered) {
            focusManager.clearFocus()
        } else if (isKnown) {
            open.full = null
        }
    }
}
