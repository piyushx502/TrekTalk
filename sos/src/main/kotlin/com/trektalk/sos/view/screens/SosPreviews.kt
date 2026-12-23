package com.trektalk.sos.view.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import com.trektalk.design.components.ScreenPreviews
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.data.squad.Whereabouts
import com.trektalk.shared.domain.sos.OwnSos
import com.trektalk.shared.domain.sos.SosAlert
import com.trektalk.shared.domain.sos.SosAnswer
import com.trektalk.shared.domain.trek.TrackPoint
import com.trektalk.shared.presentation.sos.SosState
import com.trektalk.sos.view.components.EmergencyContactRow
import com.trektalk.sos.view.components.SosBars
import com.trektalk.sos.view.components.toLines

private const val NOW = 1_790_000_000L
private val here = TrackPoint(1, 1, (NOW - 120) * 1000, 30.13673, 79.194, 6f, 2100.0, 1f, 0f)
private val own = OwnSos(1, startedAt = NOW - 95)
private val state = SosState(own, roomId = "room", whereabouts = Whereabouts(NOW, here))
private val alert = SosAlert("room", 1, 1, "Meera", NOW - 40, NOW + 500, 30.14, 79.2, NOW - 60, 41)

@Composable
private fun OwnPreview(state: SosState) = TrekTalkTheme {
    OwnSosPage(state, own, mayLocate = true, onCall = {}, onText = {}, onAllowLocation = {}, onHide = {}, onEnd = {})
}

@ScreenPreviews
@Composable
private fun NotSentPreview() = OwnPreview(state)

@ScreenPreviews
@Composable
private fun AnsweredPreview() = OwnPreview(state.copy(answers = listOf(SosAnswer(1, 1, "Meera"))))

@ScreenPreviews
@Composable
private fun AlertPreview() = TrekTalkTheme {
    AlertPage(state.copy(own = null), alert, onSeen = {}, onHide = {}, onShowMap = {})
}

@ScreenPreviews
@Composable
private fun BarsPreview() = TrekTalkTheme {
    Surface {
        Column {
            SosBars(state.copy(alerts = listOf(alert.copy(seen = true))).toLines(), {}, {}, {})
            EmergencyContactRow("", onSave = {})
        }
    }
}
