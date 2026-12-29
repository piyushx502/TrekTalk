package com.trektalk.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.design.InApp
import com.trektalk.design.Look
import com.trektalk.design.Pictures
import com.trektalk.design.components.ContactForm
import com.trektalk.design.components.SheetContent
import com.trektalk.design.sampleFace
import com.trektalk.design.sampleFaceFile
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.profile.view.components.AppearanceForm
import com.trektalk.profile.view.components.ContactList
import com.trektalk.profile.view.components.Licence
import com.trektalk.profile.view.components.LicenceTexts
import com.trektalk.profile.view.components.ModeForm
import com.trektalk.profile.view.components.NameForm
import com.trektalk.profile.view.components.NameProblem
import com.trektalk.profile.view.components.PhotoForm
import com.trektalk.profile.view.components.PictureCropPage
import com.trektalk.profile.view.components.PictureForm
import com.trektalk.profile.view.screens.AboutScreen
import com.trektalk.profile.view.screens.ProfileScreen
import com.trektalk.profile.view.screens.SettingsScreen
import com.trektalk.profile.view.screens.StatisticsScreen
import com.trektalk.shared.data.settings.Appearance
import com.trektalk.shared.data.settings.PhotoLoading
import com.trektalk.shared.domain.maps.AreaState
import com.trektalk.shared.domain.sos.SosContact
import com.trektalk.shared.domain.sos.TextAbility
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.TrekTotals
import com.trektalk.shared.presentation.maps.OfflineMapsState
import com.trektalk.shared.presentation.profile.ProfileState
import org.junit.Test

/** Far behind the last card, so the list stands at its end. */
private const val END = 30

class ProfilePictures : Pictures() {
    @Composable
    private fun Profile(first: Int = 0, offset: Int = 0, totals: TrekTotals? = com.trektalk.profile.totals) =
        ProfileScreen(
            totals, "Asha", canRename = true, "98000 00000", openPoints = 2,
            list = rememberLazyListState(first, offset), textAbility = TextAbility.NotAllowed,
        )

    @Composable
    private fun Statistics(first: Int = 0) = StatisticsScreen(totals, list = rememberLazyListState(first))

    @Composable
    private fun Settings(first: Int = 0, maps: OfflineMapsState = OfflineMapsState(areas)) =
        SettingsScreen(ProfileState(totals), maps, "0.8.0", list = rememberLazyListState(first))

    @Composable
    private fun Empty() = ProfileScreen(TrekTotals(0, 0, null), "", canRename = true, "", openPoints = 1)

    private fun page(name: String, look: Look, content: @Composable () -> Unit) =
        picture(name, look) { InApp(look) { content() } }

    @Test
    fun light() = page("profile", Look.Light) { Profile() }

    @Composable
    private fun WithPicture() = ProfileScreen(
        totals, "Asha", canRename = true, "98000 00000", openPoints = 2, picture = sampleFaceFile(),
    )

    @Test
    fun pictureLight() = page("profile-picture", Look.Light) { WithPicture() }

    @Test
    fun pictureDark() = page("profile-picture", Look.Dark) { WithPicture() }

    @Test
    fun pictureLargeText() = page("profile-picture", Look.LargeText) { WithPicture() }

    @Composable
    private fun Crop() = PictureCropPage(sampleFace(), isUnreadable = false, onUse = {}, onOther = {})

    @Test
    fun cropLight() = page("profile-crop", Look.Light) { Crop() }

    @Test
    fun cropDark() = page("profile-crop", Look.Dark) { Crop() }

    @Test
    fun cropLargeText() = page("profile-crop", Look.LargeText) { Crop() }

    @Test
    fun cropSideways() = page("profile-crop", Look.Sideways) { Crop() }

    @Test
    fun choices() = page("profile-choices", Look.Light) {
        SheetContent("Your picture") {
            PictureForm(hasPicture = true, isOnlyHere = false, {}, {}, {})
        }
    }

    @Test
    fun dark() = page("profile", Look.Dark) { Profile() }

    @Test
    fun largeText() = page("profile", Look.LargeText) { Profile() }

    @Test
    fun sideways() = page("profile", Look.Sideways) { Profile() }

    @Test
    fun endLight() = page("profile-end", Look.Light) { Profile(END) }

    @Test
    fun endDark() = page("profile-end", Look.Dark) { Profile(END) }

    @Test
    fun endLargeText() = page("profile-end", Look.LargeText) { Profile(END) }

    @Test
    fun endSideways() = page("profile-end", Look.Sideways) { Profile(END) }

    @Test
    fun folding() = page("profile-folding", Look.Light) { Profile(first = 0, offset = 700) }

    @Test
    fun statisticsLight() = page("statistics", Look.Light) { Statistics() }

    @Test
    fun settingsLight() = page("settings", Look.Light) { Settings() }

    @Test
    fun settingsEndLight() = page("settings-end", Look.Light) { Settings(END) }

    @Test
    fun statisticsDark() = page("statistics", Look.Dark) { Statistics() }

    @Test
    fun settingsDark() = page("settings", Look.Dark) { Settings() }

    @Test
    fun settingsEndDark() = page("settings-end", Look.Dark) { Settings(END) }

    @Test
    fun statisticsLargeText() = page("statistics", Look.LargeText) { Statistics() }

    @Test
    fun settingsLargeText() = page("settings", Look.LargeText) { Settings() }

    @Test
    fun settingsEndLargeText() = page("settings-end", Look.LargeText) { Settings(END) }

    @Test
    fun statisticsSideways() = page("statistics", Look.Sideways) { Statistics() }

    @Test
    fun settingsSideways() = page("settings", Look.Sideways) { Settings() }

    @Test
    fun settingsEndSideways() = page("settings-end", Look.Sideways) { Settings(END) }

    @Test
    fun yearLargeText() = page("profile-year", Look.LargeText) { Statistics(first = 1) }

    private fun open(name: String) = rule.onNodeWithContentDescription(name).performClick()

    @Test
    fun daysLight() = days(Look.Light)

    @Test
    fun daysDark() = days(Look.Dark)

    @Test
    fun daysLargeText() = days(Look.LargeText)

    private fun days(look: Look) {
        page("profile-days", look) { Statistics(first = 1) }
        open("December: 14.2 km")
        rule.waitForIdle()
        save("profile-days", look)
    }

    /** The movement cannot be seen in one picture, so it is saved in steps. */
    @Test
    fun opening() {
        page("film-days-0", Look.Light) { Statistics(first = 1) }
        rule.mainClock.autoAdvance = false
        open("October: 32.6 km")
        for (step in 1..5) {
            rule.mainClock.advanceTimeBy(125)
            save("film-days-$step", Look.Light)
        }
    }

    @Test
    fun recordsLargeText() = page("profile-records", Look.LargeText) { Statistics(first = 2) }

    @Test
    fun emptyLight() = page("profile-empty", Look.Light) { Empty() }

    @Test
    fun emptyDark() = page("profile-empty", Look.Dark) { Empty() }

    @Test
    fun emptyLargeText() = page("profile-empty", Look.LargeText) { Empty() }

    @Test
    fun notYetKnown() = page("profile-unknown", Look.Light) { Profile(totals = totals.copy(sums = null)) }

    @Test
    fun areaTooLarge() = page("profile-too-large", Look.Dark) {
        Settings(maps = OfflineMapsState(listOf(area(1, "Triund", AreaState.TooLarge, 50))))
    }

    @Test
    fun withoutSquads() = page("profile-no-squads", Look.Light) {
        ProfileScreen(totals, "", canRename = false, "", openPoints = 0)
    }

    @Test
    fun rightToLeft() = picture("profile-rtl", Look.Light) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { Profile() }
    }

    @Test
    fun longWords() = page("profile-long", Look.Light) {
        ProfileScreen(
            TrekTotals(12_345, 0, sums.copy(distanceMeters = 123_456_700.0, climbMeters = 9_876_543.0)),
            "Venkatanarasimha Rajuvaripeta", canRename = true, "", openPoints = 0,
        )
    }

    @Test
    fun smallPhone() = picture("profile-small", Look.Light) { Box(Modifier.size(320.dp, 510.dp)) { Profile() } }

    private fun sheet(name: String, look: Look, title: String, content: @Composable ColumnScope.() -> Unit) =
        picture(name, look) {
            Box(Modifier.fillMaxWidth().background(LocalPageColors.current.ground).padding(top = 31.dp)) {
                SheetContent(title, content)
            }
        }

    private fun nameSheet(look: Look, problem: NameProblem? = null, name: String = "sheet-name") =
        sheet(name, look, "Your name") { NameForm("Asha", onText = {}, problem, onSave = {}) }

    @Test
    fun nameLight() = nameSheet(Look.Light)

    @Test
    fun nameDark() = nameSheet(Look.Dark)

    @Test
    fun nameLargeText() = nameSheet(Look.LargeText)

    @Test
    fun nameTooLong() = nameSheet(Look.Light, NameProblem.TooLong, "sheet-name-problem")

    private fun contactSheet(look: Look) =
        sheet("sheet-contact", look, "Emergency contact") { ContactForm("98000 00000", {}, true, {}, {}) }

    @Test
    fun contactLight() = contactSheet(Look.Light)

    @Test
    fun contactDark() = contactSheet(Look.Dark)

    private val five = listOf(
        SosContact("+91 98765 43210", "Mum"), SosContact("+91 98000 00000"),
        SosContact("+91 98111 11111", "Ravi Kumar Chandrasekhar from work"), SosContact("+91 98222 22222", "Tenzin"),
        SosContact("+91 98333 33333", "Noor"),
    )

    /** The beginning and the end of the list. */
    private fun fiveContacts(look: Look) {
        sheet("sheet-contacts", look, "Emergency contacts") { ContactList(five, {}, {}, {}) }
        rule.onNodeWithText("Each person can get", substring = true).performScrollTo()
        rule.waitForIdle()
        save("sheet-contacts-end", look)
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
    fun severalContactsLargeText() = page("profile-contacts", Look.LargeText) {
        ProfileScreen(
            totals, "Asha", canRename = true, five[2].number, openPoints = 0, list = rememberLazyListState(1),
            textAbility = TextAbility.Allowed, contacts = five.drop(2),
        )
    }

    private fun modeSheet(look: Look) = sheet("sheet-mode", look, "Tracking mode") {
        ModeForm(TrackingMode.Endurance, onChoose = {}, onDone = {})
    }

    @Test
    fun modeLight() = modeSheet(Look.Light)

    @Test
    fun modeLargeText() = modeSheet(Look.LargeText)

    private fun appearanceSheet(look: Look) = sheet("sheet-appearance", look, "Light or dark") {
        AppearanceForm(Appearance.LikePhone, onChoose = {}, onDone = {})
    }

    @Test
    fun appearanceLight() = appearanceSheet(Look.Light)

    @Test
    fun appearanceDark() = appearanceSheet(Look.Dark)

    private fun photoSheet(look: Look) = sheet("sheet-photos", look, "Loading photos") {
        PhotoForm(PhotoLoading.Always, onChoose = {}, onDone = {})
    }

    @Test
    fun photosLight() = photoSheet(Look.Light)

    @Test
    fun photosDark() = photoSheet(Look.Dark)

    @Test
    fun photosLargeText() = photoSheet(Look.LargeText)

    @Test
    fun photosSideways() = photoSheet(Look.Sideways)

    @Test
    fun licences() = sheet("sheet-licences", Look.Light, "Licences") {
        LicenceTexts(
            listOf(Licence("Anek Latin", "Copyright 2021 The Anek Project Authors"), Licence("Symbols", "Text")),
        )
    }

    @Composable
    private fun NoStatistics() = StatisticsScreen(TrekTotals(0, 0, null))

    @Test
    fun noStatisticsLight() = page("statistics-empty", Look.Light) { NoStatistics() }

    @Test
    fun noStatisticsDark() = page("statistics-empty", Look.Dark) { NoStatistics() }

    @Test
    fun noStatisticsLargeText() = page("statistics-empty", Look.LargeText) { NoStatistics() }

    @Test
    fun aboutLight() = page("about", Look.Light) { AboutScreen("0.8.0") }

    @Test
    fun aboutDark() = page("about", Look.Dark) { AboutScreen("0.8.0") }

    @Test
    fun aboutLargeText() = page("about", Look.LargeText) { AboutScreen("0.8.0") }

    @Test
    fun aboutSideways() = page("about", Look.Sideways) { AboutScreen("0.8.0") }
}
