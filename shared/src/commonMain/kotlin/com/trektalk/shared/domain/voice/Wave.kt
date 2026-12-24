package com.trektalk.shared.domain.voice

import kotlin.math.log10

/** Quieter than this is drawn as silence. The loudest possible sound has 0 decibels. */
private const val SILENT_DECIBELS = -50f

/** Speech close to the phone reaches this, so its bars are full. */
private const val LOUD_DECIBELS = -10f

/**
 * Adds up 16-bit sound and says how loud it was, from 0 to 1. It follows the ear: twice as strong is only a step
 * louder.
 */
class LoudnessMeter {
    private var squares = 0.0
    private var count = 0

    fun add(sample: Short) {
        squares += sample.toDouble() * sample
        count++
    }

    /** What came since the last call. */
    fun take(): Float {
        val power = if (count == 0) 0.0 else squares / count / (Short.MAX_VALUE.toDouble() * Short.MAX_VALUE)
        squares = 0.0
        count = 0
        if (power <= 0.0) return 0f
        val decibels = 10 * log10(power).toFloat()
        return ((decibels - SILENT_DECIBELS) / (LOUD_DECIBELS - SILENT_DECIBELS)).coerceIn(0f, 1f)
    }
}

/** Divides [samples] evenly into [count] bars while they arrive, so that the whole sound is never in memory. */
class Wave(private val samples: Long, private val count: Int) {
    private val meter = LoudnessMeter()
    private val done = mutableListOf<Float>()
    private var seen = 0L

    fun add(sample: Short) {
        if (done.size == count) return
        meter.add(sample)
        seen++
        while (done.size < count && seen * count >= samples * (done.size + 1)) done += meter.take()
    }

    /** What is missing at the end is silence. */
    fun bars(): List<Float> = done + List(count - done.size) { 0f }
}
