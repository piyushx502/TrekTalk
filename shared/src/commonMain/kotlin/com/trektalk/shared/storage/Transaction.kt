package com.trektalk.shared.storage

/** Everything in [action] is saved, or nothing. Blocks. */
internal expect fun <T> TrekDatabase.inTransaction(action: () -> T): T
