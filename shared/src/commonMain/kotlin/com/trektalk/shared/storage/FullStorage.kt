package com.trektalk.shared.storage

import kotlinx.coroutines.CancellationException

/**
 * Runs [action], which saves something. False if that failed, mostly because the storage is full. Without this, work
 * that goes on behind the screens would close the app, in the middle of a trek or an SOS.
 */
internal suspend fun couldSave(action: suspend () -> Unit): Boolean = try {
    action()
    true
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    false
}
