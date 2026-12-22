package com.trektalk.shared.storage

internal actual fun <T> TrekDatabase.inTransaction(action: () -> T): T = runInTransaction<T> {
    action()
}
