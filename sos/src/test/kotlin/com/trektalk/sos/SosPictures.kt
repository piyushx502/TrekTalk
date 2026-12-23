package com.trektalk.sos

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.trektalk.design.Look
import com.trektalk.design.Pictures
import com.trektalk.design.components.Deck
import com.trektalk.design.theme.TouchSize
import com.trektalk.shared.domain.sos.SosAlert
import com.trektalk.shared.presentation.sos.SosState
import com.trektalk.sos.view.components.EmergencyContactRow
import com.trektalk.sos.view.components.SosBars
import com.trektalk.sos.view.components.SosLabel
import com.trektalk.sos.view.components.sosKey
import com.trektalk.sos.view.components.toLines
import com.trektalk.sos.view.screens.AlertPage
import com.trektalk.sos.view.screens.OwnSosPage
import org.junit.Test

class SosPictures : Pictures() {
    private fun own(name: String, state: SosState, look: Look = Look.Light, mayLocate: Boolean = true) =
        picture("own-$name", look) {
            OwnSosPage(state, checkNotNull(state.own), mayLocate, {}, {}, {}, {}, {})
        }

    private fun alert(name: String, alert: SosAlert, look: Look = Look.Light, state: SosState = watching) =
        picture("alert-$name", look) { AlertPage(state, alert, {}, {}, {}) }

    @Test
    fun ownNotSent() = own("not-sent", notSent)

    @Test
    fun ownNotSentDark() = own("not-sent", notSent, Look.Dark)

    @Test
    fun ownCallFirst() = own("call-first", stillNotSent)

    @Test
    fun ownCallFirstLargeText() = own("call-first", stillNotSent, Look.LargeText)

    @Test
    fun ownCallFirstSideways() = own("call-first", stillNotSent, Look.Sideways)

    @Test
    fun ownSent() = own("sent", sent)

    @Test
    fun ownOldPlace() = own("old-place", sent.withOldPlace())

    @Test
    fun ownAnswered() = own("answered", answered)

    @Test
    fun ownAnsweredByMany() = own(
        "answered-by-many",
        sent.copy(
            answers = answers("Meera", LONG_NAME, "Tenzin", null, "Asha", "Dev", "Ravi", "Noor", "Li", "Jo", "Sam"),
        ),
    )

    @Test
    fun ownNoSquad() = own("no-squad", noSquad)

    @Test
    fun ownNoPermission() = own(
        "no-permission", notSent.copy(whereabouts = notSent.whereabouts.copy(position = null)), mayLocate = false,
    )

    @Test
    fun alertUnseen() = alert("unseen", alert)

    @Test
    fun alertUnseenDark() = alert("unseen", alert, Look.Dark)

    @Test
    fun alertUnseenLargeText() = alert("unseen", alert, Look.LargeText)

    @Test
    fun alertUnseenSideways() = alert("unseen", alert, Look.Sideways)

    @Test
    fun alertSeen() = alert("seen", seen)

    @Test
    fun alertSeenLargeText() = alert("seen", seen, Look.LargeText)

    @Test
    fun alertLongName() = alert("long-name", alert.copy(name = LONG_NAME, latitude = 29.4, longitude = 77.9))

    @Test
    fun alertOld() = alert("old", old, state = watching.withOldPlace())

    @Test
    fun alertEnded() = alert("ended", ended)

    @Test
    fun alertVeryNear() = alert("very-near", seen.copy(latitude = here.latitude + 0.0001, longitude = here.longitude))

    @Test
    fun alertNorth() = alert("north", alert.copy(latitude = here.latitude + 0.1, longitude = here.longitude))

    @Test
    fun alertWithoutPlace() = alert("without-place", withoutPlace.copy(seen = true))

    @Test
    fun alertWithoutOwnPlace() = alert(
        "without-own-place", seen, state = watching.copy(whereabouts = watching.whereabouts.copy(position = null)),
    )

    @Test
    fun partsLight() = parts(Look.Light)

    @Test
    fun partsDark() = parts(Look.Dark)

    @Test
    fun partsLargeText() = parts(Look.LargeText)

    /** 360 by 740, as many phones have it below the clock. */
    private fun small(name: String, content: @Composable () -> Unit) = picture("small-$name", Look.Light) {
        Box(Modifier.size(360.dp, 740.dp)) { content() }
    }

    @Test
    fun smallAlert() = small("alert") { AlertPage(watching, alert, {}, {}, {}) }

    @Test
    fun smallOwn() = small("own") {
        val state = stillNotSent.withOldPlace()
        OwnSosPage(state, checkNotNull(state.own), mayLocate = false, {}, {}, {}, {}, {})
    }

    @Test
    fun smallAlertSouth() = small("alert-south") {
        AlertPage(watching, seen.copy(latitude = 30.02, longitude = 79.05), {}, {}, {})
    }

    private fun parts(look: Look) = picture("parts", look) {
        Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
            val others = listOf(seen, old.copy(sosId = 2, name = LONG_NAME), ended.copy(sosId = 3))
            SosBars(notSent.copy(alerts = others).toLines(), {}, {}, {})
            Column {
                EmergencyContactRow("", onSave = {})
                EmergencyContactRow("+91 98765 43210", onSave = {})
            }
            Deck {
                Row(Modifier.fillMaxWidth().padding(24.dp), Arrangement.SpaceBetween) {
                    for (held in listOf(0f, 0.5f, 0.99f)) SosFace(held)
                }
            }
            Row(Modifier.fillMaxWidth().padding(24.dp), Arrangement.SpaceBetween) {
                for (held in listOf(0f, 0.2f, 0.7f)) SosFace(held)
            }
        }
    }
}

@Composable
private fun SosFace(held: Float) = Box(
    Modifier.size(TouchSize.sos).sosKey({ held }, { if (held > 0) 1f else 0f }), Alignment.Center,
) { SosLabel(Modifier) }
