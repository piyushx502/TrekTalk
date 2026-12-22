package com.trektalk.shared.domain

import kotlin.time.Clock
import kotlin.time.TimeSource

/** The time in Unix milliseconds. */
internal fun millisNow(): Long = Clock.System.now().toEpochMilliseconds()

/** The time in Unix seconds. */
internal fun secondsNow(): Long = Clock.System.now().epochSeconds

private val start = TimeSource.Monotonic.markNow()

/** Milliseconds from a clock that only goes forward, also when somebody changes the phone's time. */
internal fun steadyMillis(): Long = start.elapsedNow().inWholeMilliseconds
