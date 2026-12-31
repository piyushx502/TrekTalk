package com.trektalk.trek.view.components

import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.trektalk.shared.domain.trek.TrackingMode

/** What is open or chosen on the Trek tab. All but [recenter] survives a turn of the phone. */
@Stable
internal class TrekOpen(
    chosenMode: MutableState<TrackingMode?>, selected: MutableState<Long?>, step: MutableState<CompanyStep>,
    who: MutableState<String?>, finishing: MutableState<Long?>, isChangingMode: MutableState<Boolean>,
) {
    /** Null until a mode is chosen here, which is asked without a usual one and counts for one trek only. */
    var chosenMode by chosenMode

    /** The person whose card is open. */
    var selected by selected

    /** How far the question is who comes along. */
    var step by step

    /** The squad whose list of people is open. */
    var who by who

    /** The trek that the question about finishing is for. */
    var finishing by finishing
    var isChangingMode by isChangingMode

    /** Counts up each time the map should go back to this phone. */
    var recenter by mutableIntStateOf(0)

    val isAsking get() = step != CompanyStep.None || who != null || finishing != null || isChangingMode

    fun closeQuestions() {
        step = CompanyStep.None
        who = null
        finishing = null
        isChangingMode = false
    }

    /** The mode of the next trek. */
    fun mode(user: TrekUser): TrackingMode = user.usualMode ?: chosenMode ?: TrackingMode.Endurance
}

@Composable
internal fun rememberTrekOpen(): TrekOpen {
    val chosenMode = rememberSaveable { mutableStateOf<TrackingMode?>(null) }
    val selected = rememberSaveable { mutableStateOf<Long?>(null) }
    val step = rememberSaveable { mutableStateOf(CompanyStep.None) }
    val who = rememberSaveable { mutableStateOf<String?>(null) }
    val finishing = rememberSaveable { mutableStateOf<Long?>(null) }
    val isChangingMode = rememberSaveable { mutableStateOf(false) }
    return remember { TrekOpen(chosenMode, selected, step, who, finishing, isChangingMode) }
}
