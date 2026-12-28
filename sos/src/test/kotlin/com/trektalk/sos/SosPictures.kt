package com.trektalk.sos

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.design.Look
import com.trektalk.design.Pictures
import com.trektalk.design.components.ContactForm
import com.trektalk.design.components.SheetContent
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.TouchSize
import com.trektalk.shared.domain.sos.ContactText
import com.trektalk.shared.domain.sos.SosAlert
import com.trektalk.shared.domain.sos.SosAudience
import com.trektalk.shared.domain.sos.SosContact
import com.trektalk.shared.domain.sos.TextStatus
import com.trektalk.shared.presentation.sos.SosState
import com.trektalk.sos.view.components.CardFace
import com.trektalk.sos.view.components.EmergencyContactRow
import com.trektalk.sos.view.components.SafeContent
import com.trektalk.sos.view.components.SendContent
import com.trektalk.sos.view.components.SosBars
import com.trektalk.sos.view.components.SosHold
import com.trektalk.sos.view.components.SosLabel
import com.trektalk.sos.view.components.TextQuestionContent
import com.trektalk.sos.view.components.cardWords
import com.trektalk.sos.view.components.sosPill
import com.trektalk.sos.view.components.toLines
import com.trektalk.sos.view.screens.AlertPage
import com.trektalk.sos.view.screens.OwnSosPage
import org.junit.Test

class SosPictures : Pictures() {
    private fun own(name: String, state: SosState, look: Look = Look.Light, mayLocate: Boolean = true) =
        picture("own-$name", look) {
            OwnSosPage(state, checkNotNull(state.own), mayLocate, noActions)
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
        answeredBy("Meera", LONG_NAME, "Tenzin", null, "Asha", "Dev", "Ravi", "Noor", "Li", "Jo", "Sam"),
    )

    @Test
    fun ownNoSquad() = own("no-squad", noSquad)

    @Test
    fun ownPartly() = own("partly", partlySent)

    @Test
    fun ownPartlyDark() = own("partly", partlySent, Look.Dark)

    @Test
    fun ownPartlyLargeText() = own("partly", partlySent, Look.LargeText)

    @Test
    fun ownPartlySideways() = own("partly", partlySent, Look.Sideways)

    @Test
    fun ownOnlyContact() = own("only-contact", onlyContact)

    @Test
    fun ownOnlyContactDark() = own("only-contact", onlyContact, Look.Dark)

    @Test
    fun ownOnlyContactLargeText() = own("only-contact", onlyContact, Look.LargeText)

    @Test
    fun ownOnlyContactSideways() = own("only-contact", onlyContact, Look.Sideways)

    @Test
    fun ownOnlyContactNoNumber() = own("only-contact-no-number", onlyContactNoNumber)

    @Test
    fun ownTextSending() = own("text-sending", notSent.texted(TextStatus.Sending()))

    @Test
    fun ownTextTrying() = own("text-trying", stillNotSent.texted(TextStatus.Trying))

    @Test
    fun ownTextTryingDark() = own("text-trying", stillNotSent.texted(TextStatus.Trying), Look.Dark)

    @Test
    fun ownTextTryingLargeText() = own("text-trying", stillNotSent.texted(TextStatus.Trying), Look.LargeText)

    @Test
    fun ownTextTryingSideways() = own("text-trying", stillNotSent.texted(TextStatus.Trying), Look.Sideways)

    @Test
    fun ownTextSent() = own("text-sent", sent.texted(TextStatus.Sent(NOW - 60, hasPosition = true)))

    @Test
    fun ownTextSentDark() = own("text-sent", sent.texted(TextStatus.Sent(NOW - 60, hasPosition = true)), Look.Dark)

    @Test
    fun ownTextNoSquad() = own("text-no-squad", noSquad.texted(TextStatus.Sent(NOW - 60, hasPosition = false)))

    @Test
    fun ownTextUnknown() = own("text-unknown", sent.texted(TextStatus.Unknown))

    @Test
    fun ownTextAlone() = own("text-alone", onlyContact.texted(TextStatus.Sent(NOW - 60, hasPosition = true)))

    @Test
    fun ownTextAloneTrying() = own("text-alone-trying", onlyContact.texted(TextStatus.Trying))

    @Test
    fun ownTextAloneTryingLargeText() =
        own("text-alone-trying", onlyContact.texted(TextStatus.Trying), Look.LargeText)

    @Test
    fun ownTextRightToLeft() = picture("own-text-rtl", Look.Light) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            OwnSosPage(stillNotSent.texted(TextStatus.Trying), checkNotNull(stillNotSent.own), true, noActions)
        }
    }

    /** The beginning of the page, and the last contact. */
    private fun fiveContacts(look: Look, state: SosState = stillNotSent, name: String = "five-contacts") {
        val texts = listOf(
            ContactText(SosContact("+91 98765 43210", "Mum"), TextStatus.Sent(NOW - 60, hasPosition = true)),
            ContactText(SosContact("+91 98000 00000"), TextStatus.Sending()),
            ContactText(SosContact("+91 98111 11111", LONG_NAME), TextStatus.Trying),
            ContactText(SosContact("+91 98222 22222", "Tenzin"), TextStatus.Failed),
            ContactText(SosContact("+91 98333 33333", "Noor"), TextStatus.Unknown),
        )
        own(name, state.texted(texts[0].status).copy(texts = texts, contacts = texts.map { it.contact }), look)
        rule.onNodeWithText("Text Noor yourself").performScrollTo()
        rule.waitForIdle()
        save("own-$name-end", look)
    }

    @Test
    fun fiveContactsLight() = fiveContacts(Look.Light)

    @Test
    fun fiveContactsDark() = fiveContacts(Look.Dark)

    @Test
    fun fiveContactsLargeText() = fiveContacts(Look.LargeText)

    @Test
    fun fiveContactsSideways() = fiveContacts(Look.Sideways)

    @Test
    fun fiveContactsAlone() = fiveContacts(Look.Light, onlyContact, "five-contacts-alone")

    private fun contact(look: Look) = picture("contact", look) {
        SheetContent("Emergency contact") { ContactForm("+91 98765 43210", {}, true, {}, {}) }
    }

    @Test
    fun contactLight() = contact(Look.Light)

    @Test
    fun contactDark() = contact(Look.Dark)

    @Test
    fun contactLargeText() = contact(Look.LargeText)

    @Test
    fun contactSideways() = contact(Look.Sideways)

    @Test
    fun contactRightToLeft() = picture("contact-rtl", Look.Light) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            SheetContent("Emergency contact") { ContactForm("+91 98765 43210", {}, false, {}, {}) }
        }
    }

    @Test
    fun safeTellsContact() = picture("safe-contact", Look.Light) {
        SheetContent("Are you safe?") { SafeContent(3, {}, {}, tellsContact = true) }
    }

    private fun question(look: Look) = picture("text-question", look) {
        SheetContent("Text your emergency contact by itself?") { TextQuestionContent({}, {}) }
    }

    @Test
    fun questionLight() = question(Look.Light)

    @Test
    fun questionDark() = question(Look.Dark)

    @Test
    fun questionLargeText() = question(Look.LargeText)

    @Test
    fun questionSideways() = question(Look.Sideways)

    private fun card(look: Look, isWide: Boolean = false) = picture("hold-card", look) {
        val hold = SosHold(SosAudience.AllSquads, squadCount = 5)
        val width = if (isWide) 480.dp else 320.dp
        CardFace(hold, { 0.6f }, cardWords(hold), isWide, Modifier.width(width))
    }

    @Test
    fun cardLight() = card(Look.Light)

    @Test
    fun cardDark() = card(Look.Dark)

    @Test
    fun cardLargeText() = card(Look.LargeText)

    @Test
    fun cardSideways() = card(Look.Sideways, isWide = true)

    /** Every way to look, because it is answered in a hurry. */
    private fun safeSheet(look: Look, squadCount: Int = 1, name: String = "safe") = picture("$name-sheet", look) {
        SheetContent("Are you safe?") { SafeContent(squadCount, {}, {}) }
    }

    @Test
    fun safeLight() = safeSheet(Look.Light)

    @Test
    fun safeDark() = safeSheet(Look.Dark)

    @Test
    fun safeLargeText() = safeSheet(Look.LargeText)

    @Test
    fun safeSideways() = safeSheet(Look.Sideways)

    @Test
    fun safeNobody() = safeSheet(Look.Light, squadCount = 0, name = "safe-nobody")

    @Test
    fun safeRightToLeft() = picture("safe-sheet-right-to-left", Look.Light) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            SheetContent("Are you safe?") { SafeContent(3, {}, {}) }
        }
    }

    private fun sendSheet(look: Look) = picture("send-sheet", look) {
        SheetContent("Send an SOS?") { SendContent(SosHold(SosAudience.AllSquads, squadCount = 5), {}, {}) }
    }

    @Test
    fun sendLight() = sendSheet(Look.Light)

    @Test
    fun sendDark() = sendSheet(Look.Dark)

    @Test
    fun sendLargeText() = sendSheet(Look.LargeText)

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
        OwnSosPage(state, checkNotNull(state.own), mayLocate = false, noActions)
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
            Row(
                Modifier.fillMaxWidth().background(LocalPageColors.current.ground).padding(12.dp),
                Arrangement.SpaceBetween,
            ) {
                for (held in listOf(0f, 0.5f, 0.99f)) SosFace(held)
            }
            Row(Modifier.fillMaxWidth().padding(12.dp), Arrangement.SpaceBetween) {
                for (held in listOf(0f, 0.2f, 0.7f)) SosFace(held)
            }
        }
    }
}

@Composable
private fun SosFace(held: Float) = Box(
    Modifier.sizeIn(TouchSize.sos, TouchSize.sosHeight).sosPill(LocalPageColors.current.sosOutline) { held },
    Alignment.Center,
) { SosLabel() }
