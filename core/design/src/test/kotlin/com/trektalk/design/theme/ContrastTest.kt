package com.trektalk.design.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val TEXT = 4.5
private const val SIGN = 3.0

class ContrastTest {
    private fun contrast(a: Color, b: Color): Double {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05) / (dark + 0.05)
    }

    private fun check(what: String, front: Color, ground: Color, least: Double) {
        val found = contrast(front, ground)
        assertTrue("$what has a contrast of $found", found >= least)
    }

    private fun checkDeck(deck: DeckColors) {
        check("text", deck.content, deck.ground, TEXT)
        check("quiet text", deck.quietContent, deck.ground, TEXT)
    }

    private fun checkScheme(colors: ColorScheme, deck: DeckColors) {
        for (ground in listOf(colors.surface, colors.surfaceContainerLow, deck.ground)) {
            check("text", colors.onSurface, ground, TEXT)
            check("quiet text", colors.onSurfaceVariant, ground, TEXT)
            check("problem", colors.error, ground, TEXT)
            check("state", colors.tertiary, ground, TEXT)
        }
        check("outline", colors.outline, colors.surface, SIGN)
        check("text of a problem", colors.onErrorContainer, colors.errorContainer, TEXT)
        check("message", colors.inverseOnSurface, colors.inverseSurface, TEXT)
        check("chosen", colors.onSecondaryContainer, colors.secondaryContainer, TEXT)
    }

    @Test
    fun `the light colours can be read`() {
        checkScheme(LightColors, LightDeck)
        checkDeck(LightDeck)
    }

    @Test
    fun `the dark colours can be read`() {
        checkScheme(DarkColors, DarkDeck)
        checkDeck(DarkDeck)
    }

    /** The bar is slightly see-through, so every colour is checked on the lightest and the darkest page. */
    private fun checkBar(bar: BarColors) {
        for (page in listOf(Color.White, Color.Black)) {
            val ground = bar.ground.compositeOver(page)
            check("icon of a tab", bar.quiet, ground, TEXT)
            check("words on the bar", bar.content, ground, TEXT)
            check("open tab", bar.mark, ground, SIGN)
            check("Talk", bar.talk, ground, SIGN)
            check("time of a talk", bar.mark, bar.track.compositeOver(ground), SIGN)
            check("edge", bar.edge, ground, SIGN)
        }
        check("text on the open tab", bar.onMark, bar.mark, TEXT)
        check("icon on Talk", bar.onTalk, bar.talk, TEXT)
        check("icon on Talk while it is switched off", bar.onBusy, bar.busy, TEXT)
    }

    @Test
    fun `the tabs can be read, whatever is behind them`() {
        checkBar(LightBar)
        checkBar(DarkBar)
    }

    private fun checkPage(page: PageColors) {
        for (ground in listOf(page.ground, page.card)) {
            check("text", page.content, ground, TEXT)
            check("quiet text", page.quiet, ground, TEXT)
            check("main button", page.key, ground, SIGN)
        }
        check("text on the climb", page.content, page.tile, TEXT)
        check("route", page.route, page.tile, SIGN)
        check("line and marks of the climb so far", page.route, page.ground, SIGN)
        page.steepness.zip(page.steepGround).forEach { (line, ground) ->
            check("line of the climb on the page", line, page.ground, SIGN)
            // The ground is only an area. The line itself is what must be seen.
            assertTrue(contrast(line, ground) > 1.5)
        }
        page.steepness.zipWithNext { a, b -> assertTrue("two steps can be told apart", contrast(a, b) > 1.6) }
        check("pace on its bar", page.content, page.bar, TEXT)
        check("chosen kilometre", page.content, page.tile, TEXT)
        check("text on the main button", page.onKey, page.key, TEXT)
        for (color in page.squads) check("letter of a squad", page.content, color, TEXT)
        check("path over the hills", page.hills.way, page.hills.near, SIGN)
        for (hill in listOf(page.hills.sky, page.hills.far, page.hills.middle)) {
            check("name in the mountains of Profile", page.content, hill, TEXT)
        }
    }

    @Test
    fun `the pages of the new look can be read`() {
        checkPage(LightPage)
        checkPage(DarkPage)
        check("route on its white edge", MapColors.Trail, MapColors.Edge, SIGN)
        // Squares at a border lie partly on the ground of their neighbour.
        for (square in listOf(CodeColors.Sky, CodeColors.Sun, CodeColors.FarHills, CodeColors.NearHills)) {
            val grounds = listOf(
                CodeColors.SkyGround, CodeColors.SunGround, CodeColors.FarGround, CodeColors.NearGround,
            )
            for (ground in grounds) check("code of an invite", square, ground, TEXT)
        }
        for (color in MapColors.Steepness) check("steepness on the white edge", color, MapColors.Edge, SIGN)
    }

    @Test
    fun `the drawings of ridges can be seen at every time of day`() {
        for (page in listOf(LightPage, DarkPage)) {
            for (sky in RidgeSky.entries) {
                val colors = page.ridges(sky)
                assertEquals(8, colors.ridges.size)
                check("line of the climb, $sky", colors.line, colors.ridges[4], SIGN)
                for (ground in colors.ridges.take(4) + colors.sky) check("figure, $sky", colors.figure, ground, SIGN)
            }
        }
    }

    @Test
    fun `the sky shows when a trek ended`() {
        val skies = (0..23).groupBy { RidgeSky.at(it) }
        assertEquals((5..16).toList(), skies[RidgeSky.Day])
        assertEquals((17..19).toList(), skies[RidgeSky.Evening])
        assertEquals((0..4) + (20..23), skies[RidgeSky.Night])
    }

    @Test
    fun `the route can be seen on the map and told from the other people`() {
        // The map is light, also in the dark.
        for (ground in listOf(DrawnMapColors.Land, DrawnMapColors.Hill, DrawnMapColors.River)) {
            check("route", MapColors.Trail, ground, SIGN)
        }
        assertNotEquals(MapColors.Person, MapColors.Trail)
    }

    @Test
    fun `the name card and the sheets of Profile can be read`() {
        checkNameCard(LightPage.key, LightPage.onKey, LightBar)
        checkNameCard(DarkPage.tile, DarkPage.content, DarkBar)
        for ((page, scheme) in listOf(LightPage to LightColors, DarkPage to DarkColors)) {
            for (ground in listOf(page.ground, page.card)) check("problem", scheme.error, ground, TEXT)
            check("quiet button", page.content, page.tile, TEXT)
            check("chosen month", page.key, page.card, SIGN)
        }
    }

    @Test
    fun `the chats and their list can be read`() {
        for ((page, scheme) in listOf(LightPage to LightColors, DarkPage to DarkColors)) {
            val chat = page.chat
            // The own bubbles are on the tile, those of the others on the card.
            for (ground in listOf(page.tile, page.card, chat.row)) {
                check("message", page.content, ground, TEXT)
                check("time", page.quiet, ground, TEXT)
                check("not sent", scheme.error, ground, TEXT)
                check("play", page.key, ground, SIGN)
            }
            for (ground in listOf(page.tile, page.card)) check("sound wave", chat.wave, ground, SIGN)
            assertTrue("played part of a wave", contrast(page.content, chat.wave) > 2)
            for (ground in listOf(page.ground, chat.row)) check("time of what is new", chat.fresh, ground, TEXT)
            // Lines in the middle and the field stand over the hills.
            for (hill in chat.hills) {
                check("day", page.quiet, hill, TEXT)
                check("who is talking", page.content, hill, TEXT)
                check("not connected", scheme.error, hill, TEXT)
            }
            check("load a photo", page.content, chat.photo, TEXT)
            check("loading a photo", page.quiet, chat.photo, TEXT)
            check("live talk", chat.onLive, chat.live, TEXT)
            check("key of the live talk", chat.live, chat.hills.last(), SIGN)
        }
    }

    @Test
    fun `the page of a photo and the mark on a map can be read`() {
        check("words", PhotoPage.content, PhotoPage.ground, TEXT)
        check("days left", PhotoPage.quiet, PhotoPage.ground, TEXT)
        check("save", PhotoPage.onKey, PhotoPage.key, TEXT)
        check("reply", PhotoPage.content, PhotoPage.tile, TEXT)
        check("SOS", PhotoPage.sosOutline, PhotoPage.ground, SIGN)
        for (ground in listOf(DrawnMapColors.Land, DrawnMapColors.Hill, DrawnMapColors.River)) {
            check("mark", DrawnMapColors.Mark, ground, SIGN)
        }
    }

    private fun checkNameCard(ground: Color, text: Color, bar: BarColors) {
        check("name", text, ground, TEXT)
        check("quiet text", text.copy(alpha = 0.8f).compositeOver(ground), ground, TEXT)
        check("letter", bar.onMark, bar.mark, TEXT)
        check("square of the letter", bar.mark, ground, SIGN)
    }

    /** The red itself is hardly visible on a dark ground, so its outline must be. */
    @Test
    fun `the SOS button can be found`() {
        check("text", Color.White, SosRed, TEXT)
        check("red on the light deck", SosRed, LightDeck.ground, SIGN)
        check("text while it is held", Color.White, SosHeld, TEXT)
        check("red on a light page", SosRed, LightPage.ground, SIGN)
        for (ground in listOf(DarkDeck.ground, DarkPage.ground, DarkColors.surface)) {
            check("outline on a dark ground", DarkPage.sosOutline, ground, SIGN)
        }
    }

    @Test
    fun `the pages about an SOS can be read`() {
        for ((page, colors) in listOf(LightPage to LightColors, DarkPage to DarkColors)) {
            for (ground in listOf(page.ground, page.card)) check("NOT SENT", colors.error, ground, TEXT)
            check("seconds left", page.sos, page.card, TEXT)
            check("bar of the seconds", page.sos, page.sosTrack, SIGN)
        }
    }
}
