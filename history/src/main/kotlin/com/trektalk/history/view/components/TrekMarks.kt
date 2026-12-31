package com.trektalk.history.view.components

import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** What is marked on the page of a trek: a place on the climb, or a kilometre, but never both. */
@Stable
internal class TrekMarks(place: Int? = null, kilometer: Int? = null) {
    var place: Int? by mutableStateOf(place)
        private set
    var kilometer: Int? by mutableStateOf(kilometer)
        private set

    /** Exactly where a finger is on the climb, from 0 to 1. */
    var slide: Float? by mutableStateOf(null)

    /** The map comes close to the chosen place. */
    var isNear: Boolean by mutableStateOf(false)
        private set

    val isEmpty: Boolean get() = place == null && kilometer == null

    fun choosePlace(index: Int) {
        place = index
        kilometer = null
        isNear = true
    }

    /** A second tap on the same kilometre ends its mark. True if it is marked now. */
    fun chooseKilometer(index: Int): Boolean {
        val isNew = kilometer != index
        clear()
        if (isNew) kilometer = index
        return isNew
    }

    fun clear() {
        place = null
        kilometer = null
        isNear = false
    }

    /** The map stays close for a moment after the finger has left the climb. */
    suspend fun leavesPlace() {
        snapshotFlow { listOf(place, kilometer) to (isNear && slide == null) }.collectLatest { (_, hasLeft) ->
            if (hasLeft) {
                delay(LOOK_MILLIS)
                isNear = false
            }
        }
    }

    companion object {
        val Saver = listSaver<TrekMarks, Int?>({ listOf(it.place, it.kilometer) }, { TrekMarks(it[0], it[1]) })
    }
}
