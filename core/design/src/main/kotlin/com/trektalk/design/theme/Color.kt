package com.trektalk.design.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Everything about an SOS has this colour, in light and dark mode. Nothing else does. Text on it is pure white. */
val SosRed = Color(0xFFB3261E)

/** Fills the SOS button while it is held. */
val SosHeld = Color(0xFF7E1510)

/** Nearly black, with a little of the red. The edge of every key on red, and what is written on white there. */
val SosEdge = Color(0xFF1F0604)

private val Ink = Color(0xFF1D2328)
private val Bone = Color(0xFFEEEEE2)
private val Indigo = Color(0xFF2B3A8C)
private val Cream = Color(0xFFF1EBD9)

/** The colours on the map. They are the same in dark mode, because the map is always light. */
object MapColors {
    val Trail = Indigo

    /** A route in History. */
    val PastTrail = Color(0xFF18382A)

    /** The rest of a route in History while a part of it is marked. */
    val PaleTrail = Color(0xFF8FB59C)

    /** A flat, a sloping and a steep part of a route in History. */
    val Steepness = listOf(Color(0xFF3F8A5F), Color(0xFF235A3D), Color(0xFF0E1F17))
    val Edge = Color.White
    val Frame = Indigo
    val Person = Ink
    val PersonLongAgo = Color(0xFF5A6268)
}

/** The code of an invite. Its squares are dark and its grounds light, also in dark mode, or no camera reads it. */
object CodeColors {
    val Sky = Color(0xFF2B5F86)
    val SkyGround = Color(0xFFEAF3F8)
    val Sun = Color(0xFF9A4A12)
    val SunGround = Color(0xFFFFE9C2)
    val FarHills = Color(0xFF2C6B4C)
    val FarGround = Color(0xFFDDF0DF)
    val NearHills = Color(0xFF12301F)
    val NearGround = Color(0xFFC6E5CD)
}

/**
 * The deck is the part of the screen that is touched. Its colours are not in Material's scheme, which knows only one
 * ground for everything.
 */
@Immutable
data class DeckColors(
    val ground: Color,
    /** Lies lower than the deck: the track of a choice, and the ground under a climb. */
    val recess: Color,
    val content: Color,
    val quietContent: Color,
    /** The line where the deck begins, and lines on it. */
    val line: Color,
    /** The main key, its text, and its hard lower edge. */
    val key: Color,
    val onKey: Color,
    val keyEdge: Color,
    /** Every other key. Its border and its lower edge have the same colour. */
    val paleKey: Color,
    val onPaleKey: Color,
    val paleKeyEdge: Color,
    /** The own voice, the own route, and what is being recorded. */
    val live: Color,
    val onLive: Color,
    val liveEdge: Color,
)

internal val LightDeck = DeckColors(
    ground = Color(0xFFCBCA86),
    recess = Color(0xFFB5B46C),
    content = Ink,
    quietContent = Color(0xFF3F484F),
    line = Color(0xFF8A8942),
    key = Color(0xFF29323A),
    onKey = Color(0xFFF5F5EA),
    keyEdge = Color(0xFF0C0F12),
    paleKey = Color(0xFFF8F8F0),
    onPaleKey = Ink,
    paleKeyEdge = Ink,
    live = Indigo,
    onLive = Color.White,
    liveEdge = Color(0xFF141C4D),
)

internal val DarkDeck = DeckColors(
    ground = Color(0xFF43442F),
    recess = Color(0xFF313222),
    content = Bone,
    quietContent = Color(0xFFC9CDC6),
    line = Color(0xFF7D7C4E),
    key = Color(0xFFDEDDB0),
    onKey = Ink,
    keyEdge = Color(0xFF8F8E5C),
    // Lighter than the deck, so that it looks raised in the dark too.
    paleKey = Color(0xFF5C5D44),
    onPaleKey = Bone,
    paleKeyEdge = Color(0xFFB4B384),
    live = Color(0xFFB7C0FA),
    onLive = Ink,
    liveEdge = Color(0xFF6F7AC4),
)

val LocalDeckColors = staticCompositionLocalOf { LightDeck }

/** The colours of the floating tabs. They do not depend on what lies behind the bar. */
@Immutable
data class BarColors(
    /** Slightly see-through. */
    val ground: Color,
    /** The one line around the bar and Talk. Not see-through, or it would change with what is behind it. */
    val edge: Color,
    /** The icons of the tabs that are not open. */
    val quiet: Color,
    /** The container of the open tab, the dot, and the time of a talk. */
    val mark: Color,
    val onMark: Color,
    val talk: Color,
    val onTalk: Color,
    /** Talk while somebody else is talking. */
    val busy: Color,
    val onBusy: Color,
    /** Words that stand on the bar itself. */
    val content: Color,
    /** The part of a talk that is still left. */
    val track: Color,
)

internal val LightBar = BarColors(
    ground = Color(0xF018382A),
    edge = Color(0xFF7C8D7C),
    quiet = Color(0xFFDCE7D8),
    mark = Color(0xFFA9DDB8),
    onMark = Color(0xFF1E3F30),
    talk = Color(0xFFF7EED3),
    onTalk = Color(0xFF1E3F30),
    busy = Color(0xFF3B5B4C),
    onBusy = Color(0xFFC6D6CA),
    content = Color.White,
    track = Color(0x47FFFFFF),
)

internal val DarkBar = BarColors(
    ground = Color(0xF50D1E16),
    edge = Color(0xFF71786C),
    quiet = Color(0xFFC3D0C2),
    mark = Color(0xFF8CC4A0),
    onMark = Color(0xFF14271D),
    talk = Color(0xFFDDD4B8),
    onTalk = Color(0xFF14271D),
    busy = Color(0xFF2C4438),
    onBusy = Color(0xFFB4C6B9),
    content = Color.White,
    track = Color(0x47FFFFFF),
)

val LocalBarColors = staticCompositionLocalOf { LightBar }

/** The drawing of hills on an empty page, from the back to the front. */
@Immutable
data class HillColors(val sky: Color, val far: Color, val middle: Color, val near: Color, val way: Color)

/** What only the chats and their list have. */
@Immutable
data class ChatColors(
    /** The row of the squad that is on a trek. */
    val row: Color,
    /** Between two rows. */
    val line: Color,
    /** The time of something that was not read yet. */
    val fresh: Color,
    /** The part of a sound wave that was not played yet. */
    val wave: Color,
    /** Behind the messages, from the farthest to the nearest. */
    val hills: List<Color>,
    /** The key to talk live. */
    val live: Color,
    val onLive: Color,
    /** Where a photo will stand once it is loaded. */
    val photo: Color,
    /** Over the page while one message is held. */
    val dim: Color,
)

/** The pages of the new look, which match the floating tabs. History, Squad and Profile have it. */
@Immutable
data class PageColors(
    val ground: Color,
    val card: Color,
    val content: Color,
    val quiet: Color,
    /** The ground of a small route, and the ground under a climb. */
    val tile: Color,
    /** A small route, and the line of a climb. */
    val route: Color,
    val key: Color,
    val onKey: Color,
    val hills: HillColors,
    /** The line of a climb where it is flat, sloping and steep, and the ground under it. */
    val steepness: List<Color>,
    val steepGround: List<Color>,
    /** The bar of a kilometre. */
    val bar: Color,
    /** The SOS red as a number or a bar on a card. The red itself could not be seen on a dark one. */
    val sos: Color,
    val sosTrack: Color,
    /** Around the SOS button, where the ground is dark. */
    val sosOutline: Color,
    /** The colours of a squad: green, sand, blue, lilac, clay and stone. */
    val squads: List<Color>,
    val chat: ChatColors,
)

internal val LightPage = PageColors(
    ground = Color(0xFFF5EFDD),
    card = Color(0xFFFFFEFA),
    content = Color(0xFF18382A),
    quiet = Color(0xFF4C6055),
    tile = Color(0xFFCFEAD6),
    route = Color(0xFF18382A),
    key = Color(0xFF18382A),
    onKey = Color(0xFFFBF6E7),
    hills = HillColors(
        Color(0xFFCFEAD6), Color(0xFFA9D9B6), Color(0xFF6FAF8A), Color(0xFF2F6049), Color(0xFFFBF6E7),
    ),
    steepness = MapColors.Steepness,
    steepGround = listOf(Color(0xFFCFEAD6), Color(0xFFA3D3B3), Color(0xFF74B48E)),
    bar = Color(0xFFA9D9B6),
    sos = SosRed,
    sosTrack = Color(0xFFF0D9D3),
    sosOutline = Color.Unspecified,
    squads = listOf(
        Color(0xFFCFEAD6), Color(0xFFEBDDB4), Color(0xFFCFE0E8),
        Color(0xFFE0D8EA), Color(0xFFF2D5C8), Color(0xFFDCDFD0),
    ),
    chat = ChatColors(
        row = Color(0xFFE3F0DC),
        line = Color(0xFFE3DCC6),
        fresh = Color(0xFF2F6049),
        wave = Color(0xFF6B8276),
        hills = listOf(Color(0xFFEEECD8), Color(0xFFE8EBD5), Color(0xFFE1E9D1)),
        live = Color(0xFF18382A),
        onLive = Color(0xFFF7EED3),
        photo = Color(0xFFE3E4D2),
        dim = Color(0x8C0C1A13),
    ),
)

internal val DarkPage = PageColors(
    ground = Color(0xFF16271F),
    card = Color(0xFF21382D),
    content = Cream,
    quiet = Color(0xFFB9C9BC),
    tile = Color(0xFF2D4F3F),
    route = Color(0xFFA9DDB8),
    key = Color(0xFF8CC4A0),
    onKey = Color(0xFF14271D),
    hills = HillColors(
        Color(0xFF1C3529), Color(0xFF24483A), Color(0xFF2F5C49), Color(0xFF3B7059), Color(0xFFA9DDB8),
    ),
    // Dark green could not be seen here, so steep is the lightest.
    steepness = listOf(Color(0xFF5E9A7A), Color(0xFF9AD3AC), Color(0xFFF1FFF6)),
    steepGround = listOf(Color(0xFF25412F), Color(0xFF35604A), Color(0xFF4E8A6A)),
    bar = Color(0xFF3F7058),
    sos = Color(0xFFFFA79E),
    sosTrack = Color(0xFF5A3530),
    sosOutline = Cream,
    squads = listOf(
        Color(0xFF2D4F3F), Color(0xFF544A2B), Color(0xFF2B4854),
        Color(0xFF463D54), Color(0xFF5E4036), Color(0xFF454B3C),
    ),
    chat = ChatColors(
        row = Color(0xFF21402F),
        line = Color(0xFF2A4034),
        fresh = Color(0xFFA9DDB8),
        wave = Color(0xFF86A192),
        hills = listOf(Color(0xFF182B21), Color(0xFF1A2F24), Color(0xFF1D3327)),
        live = Color(0xFFDDD4B8),
        onLive = Color(0xFF14271D),
        photo = Color(0xFF2A4236),
        dim = Color(0x9906100B),
    ),
)

/** Around a photo in full. It is dark in the light look too, so that nothing outshines the photo. */
val PhotoPage = DarkPage.copy(ground = Color(0xFF0E1814), key = Color(0xFFDDD4B8), onKey = Color(0xFF14271D))

/** A drawn map with a mark. Like a real one, it stays light in the dark. */
object DrawnMapColors {
    val Land = Color(0xFFCFEAD6)
    val Hill = Color(0xFFA9D9B6)
    val LowHill = Color(0xFFB9E0C3)
    val River = Color(0xFFCFE0E8)
    val Path = Color(0xFFFBF6E7)
    val Mark = Color(0xFF18382A)
}

val LocalPageColors = staticCompositionLocalOf { LightPage }

internal val LightColors = lightColorScheme(
    primary = Color(0xFF29323A),
    onPrimary = Color(0xFFF5F5EA),
    primaryContainer = Color(0xFFCBCA86),
    onPrimaryContainer = Ink,
    inversePrimary = Color(0xFFDEDDB0),
    secondary = Color(0xFF465058),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDDCB0),
    onSecondaryContainer = Ink,
    tertiary = Indigo,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFDDE1FF),
    onTertiaryContainer = Color(0xFF10194F),
    background = Color(0xFFEDEEE9),
    onBackground = Ink,
    surface = Color(0xFFEDEEE9),
    onSurface = Ink,
    surfaceVariant = Color(0xFFDADCD5),
    onSurfaceVariant = Color(0xFF465058),
    surfaceTint = Color(0xFF29323A),
    inverseSurface = Color(0xFF29323A),
    inverseOnSurface = Color(0xFFF5F5EA),
    // Amber-brown. The red of Material is the red of an SOS.
    error = Color(0xFF7A4300),
    onError = Color.White,
    errorContainer = Color(0xFFFFDDB8),
    onErrorContainer = Color(0xFF2B1700),
    outline = Color(0xFF69737A),
    outlineVariant = Color(0xFFBFC3BE),
    scrim = Color.Black,
    surfaceBright = Color(0xFFF8F8F0),
    surfaceDim = Color(0xFFD3D6CF),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8F8F0),
    surfaceContainer = Color(0xFFE2E4DD),
    surfaceContainerHigh = Color(0xFFDADCD5),
    surfaceContainerHighest = Color(0xFFD3D6CF),
)

internal val DarkColors = darkColorScheme(
    primary = Color(0xFFDEDDB0),
    onPrimary = Ink,
    primaryContainer = Color(0xFF43442F),
    onPrimaryContainer = Bone,
    inversePrimary = Color(0xFF29323A),
    secondary = Color(0xFFC3C8C6),
    onSecondary = Ink,
    secondaryContainer = Color(0xFF55563B),
    onSecondaryContainer = Bone,
    tertiary = Color(0xFFB7C0FA),
    onTertiary = Ink,
    tertiaryContainer = Color(0xFF35429A),
    onTertiaryContainer = Color(0xFFDDE1FF),
    background = Color(0xFF20252A),
    onBackground = Bone,
    surface = Color(0xFF20252A),
    onSurface = Bone,
    surfaceVariant = Color(0xFF3A4147),
    onSurfaceVariant = Color(0xFFC3C8C6),
    surfaceTint = Color(0xFFDEDDB0),
    inverseSurface = Bone,
    inverseOnSurface = Ink,
    error = Color(0xFFFFB95C),
    onError = Color(0xFF472A00),
    errorContainer = Color(0xFF5A3700),
    onErrorContainer = Color(0xFFFFDDB8),
    outline = Color(0xFF8D969C),
    outlineVariant = Color(0xFF454D53),
    scrim = Color.Black,
    surfaceBright = Color(0xFF3A4147),
    surfaceDim = Color(0xFF181C20),
    surfaceContainerLowest = Color(0xFF14181B),
    surfaceContainerLow = Color(0xFF272D32),
    surfaceContainer = Color(0xFF2C3238),
    surfaceContainerHigh = Color(0xFF333A40),
    surfaceContainerHighest = Color(0xFF3A4147),
)
