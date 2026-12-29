package com.trektalk.shared.presentation.profile

import androidx.lifecycle.ViewModel
import com.trektalk.shared.data.settings.AppSettings
import com.trektalk.shared.data.settings.Appearance
import com.trektalk.shared.data.settings.PhotoLoading
import com.trektalk.shared.data.squad.OwnPicture
import com.trektalk.shared.data.squad.SquadRepository
import com.trektalk.shared.data.trek.TrekRepository
import com.trektalk.shared.domain.millisNow
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.TrekTotals
import com.trektalk.shared.domain.trek.trekTotals
import com.trektalk.shared.presentation.asState
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.datetime.TimeZone

/** [totals] is null until the treks are loaded. */
data class ProfileState(
    val totals: TrekTotals? = null,
    /** Null asks every time. */
    val usualMode: TrackingMode? = null,
    val appearance: Appearance = Appearance.LikePhone,
    val photoLoading: PhotoLoading = PhotoLoading.Always,
    val picture: ByteArray? = null,
    /** The squads cannot get the picture yet, because the server is not ready for it. */
    val isPictureOnlyHere: Boolean = false,
)

class ProfileViewModel(
    treks: TrekRepository, private val settings: AppSettings, background: CoroutineContext = Dispatchers.Default,
    private val picture: OwnPicture? = null, squads: SquadRepository? = null,
    private val nowMillis: () -> Long = ::millisNow,
) : ViewModel() {
    val state: StateFlow<ProfileState> = combine(
        treks.finished.map { trekTotals(it, nowMillis(), TimeZone.currentSystemDefault()) }.flowOn(background),
        settings.usualMode, settings.appearance, settings.photoLoading, ::ProfileState,
    ).combine(
        combine(picture?.bytes ?: flowOf(null), squads?.hasNoPictures ?: flowOf(false), ::Pair),
    ) { state, (picture, isOnlyHere) ->
        state.copy(picture = picture, isPictureOnlyHere = picture != null && isOnlyHere)
    }.asState(
        this,
        ProfileState(
            null, settings.usualMode.value, settings.appearance.value, settings.photoLoading.value,
            picture?.bytes?.value,
        ),
    )

    /** Null removes it. */
    fun setPicture(bytes: ByteArray?) {
        picture?.set(bytes)
    }

    fun setUsualMode(mode: TrackingMode?) = settings.setUsualMode(mode)

    fun setPhotoLoading(loading: PhotoLoading) = settings.setPhotoLoading(loading)

    fun setAppearance(appearance: Appearance) = settings.setAppearance(appearance)
}
