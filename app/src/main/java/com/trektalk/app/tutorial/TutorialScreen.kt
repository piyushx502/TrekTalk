package com.trektalk.app.tutorial

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import com.trektalk.app.R
import com.trektalk.design.components.*
import com.trektalk.design.theme.*
import kotlin.math.*

/** Five pages on one climb. The real SOS button lies above this screen, at its top end. */
@Composable
fun TutorialScreen(onDone: () -> Unit, modifier: Modifier = Modifier) {
    val state = rememberSaveable(saver = TutorialState.Saver) { TutorialState() }
    state.hasMovement = areAnimationsOn()
    val isBigText = LocalDensity.current.fontScale >= 1.5f
    val isDark = LocalPageColors.current.isDark
    val tilt by rememberPhoneTilt(isOn = state.hasMovement && !isBigText)
    val moment = { Moment(state.place, state.shown, state.shownPage, isDark, tilt.x, tilt.y) }
    TutorialPlay(state, onDone)
    BackHandler(enabled = state.page > 0 && !state.isEnding) { state.open(state.page - 1) }
    val onSkip = { if (state.mayAct) onDone() }
    val onNext = {
        when {
            !state.mayAct -> Unit
            !state.isLast && state.page < TUTORIAL_LAST_PAGE -> state.open(state.page + 1)
            state.hasMovement -> state.ending = 0f
            else -> onDone()
        }
    }
    // Touches must not reach what lies below.
    BoxWithConstraints(modifier.fillMaxSize().pointerInput(Unit) { }) {
        val cardWidth = panelWidth(maxWidth)
        val view = when {
            !isBigText && isPanelBeside(maxWidth, maxHeight) -> SceneView.Sideways
            !isBigText && maxHeight < 700.dp -> SceneView.Small
            else -> SceneView.Tall
        }
        val drag = Modifier.climbByHand(state, if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1f else -1f)
        val isSideways = view == SceneView.Sideways
        Box(
            Modifier.fillMaxSize().opensIntoApp(state) { width, height ->
                if (isBigText) middleOf(width, height) else lastGlassCorners(view, width, height, moment())
            }.then(if (isSideways) Modifier else drag),
        ) {
            if (isBigText) {
                SkyAndHills(moment)
            } else {
                val hand = if (isSideways) drag else Modifier
                TutorialScene(moment, state.hasMovement && !state.isEnding, view, hand.fillMaxSize())
            }
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = (1f - 2.5f * (state.ending ?: 0f)).coerceIn(0f, 1f) }) {
                when {
                    isBigText -> BigTextLayout(state, onSkip, onNext)
                    isSideways -> SidewaysLayout(state, onSkip, onNext, Modifier.width(cardWidth))
                    else -> UprightLayout(state, onSkip, onNext, isSmall = view == SceneView.Small)
                }
            }
        }
    }
}

@Composable
private fun UprightLayout(state: TutorialState, onSkip: () -> Unit, onNext: () -> Unit, isSmall: Boolean) {
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        SkipButton(onSkip, Modifier.padding(Space.l))
        TutorialSosArrow(
            opacity = { soft(1.25f - 1.5f * abs(state.place - TUTORIAL_SOS_PAGE)) },
            size = if (isSmall) DpSize(44.dp, 40.dp) else DpSize(60.dp, 56.dp),
            modifier = Modifier.align(Alignment.TopEnd)
                .padding(top = Space.l + TouchSize.sosHeight + 6.dp, end = Space.l + 10.dp),
        )
        SlidingWords(
            state,
            if (isSmall) TutorialTextSize.Small else TutorialTextSize.Tall,
            Modifier.padding(start = Space.xl, end = Space.xl, top = if (isSmall) 80.dp else 92.dp)
                .widthIn(max = MaxWidth.text),
        )
        ClimbAndNext(
            state,
            onNext,
            Modifier.align(Alignment.BottomCenter).padding(Space.xl).widthIn(max = MaxWidth.action),
        )
    }
}

/** The words on a card at the end, beside the picture. */
@Composable
private fun SidewaysLayout(state: TutorialState, onSkip: () -> Unit, onNext: () -> Unit, modifier: Modifier) {
    val isDark = LocalPageColors.current.isDark
    Box(Modifier.fillMaxSize()) {
        SkipButton(
            onSkip,
            Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start + WindowInsetsSides.Top))
                .padding(Space.l),
        )
        Column(
            modifier.fillMaxHeight().align(Alignment.CenterEnd).pointerInput(Unit) { }
                .background(
                    if (isDark) TutorialSideCardDark else TutorialSideCardLight,
                    RoundedCornerShape(topStart = 32.dp, bottomStart = 32.dp),
                )
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End + WindowInsetsSides.Vertical))
                .padding(start = 28.dp, end = Space.xl, top = Space.xl, bottom = 20.dp),
            Arrangement.spacedBy(Space.m),
        ) {
            val ink = tutorialInk(state.page, isDark, isOnCard = true)
            Box(Modifier.weight(1f).clipToBounds().scrollsFromTop(state.page, ink.copy(0.4f))) {
                SlidingWords(state, TutorialTextSize.Sideways)
            }
            ClimbAndNext(state, onNext, isOnCard = true)
        }
    }
}

/** For very large text: the words can be scrolled, and there is no phone. */
@Composable
private fun BigTextLayout(state: TutorialState, onSkip: () -> Unit, onNext: () -> Unit) {
    val ink = tutorialInk(state.page, LocalPageColors.current.isDark)
    val step by remember { derivedStateOf { if (state.shownPage == state.page) currentStep(state.shown) else 0 } }
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(Space.xl, Space.l),
        Arrangement.spacedBy(Space.m),
    ) {
        Box(Modifier.heightIn(min = TouchSize.sosHeight), Alignment.CenterStart) { SkipButton(onSkip) }
        Box(Modifier.weight(1f).widthIn(max = MaxWidth.text).scrollsFromTop(state.page, ink.copy(0.5f))) {
            TutorialPageWords(state.page, step, TutorialTextSize.BigText)
        }
        ClimbAndNext(
            state,
            onNext,
            Modifier.align(Alignment.CenterHorizontally).widthIn(max = MaxWidth.action),
            gap = Space.m,
        )
    }
}

@Composable
private fun Modifier.scrollsFromTop(page: Int, bar: Color): Modifier {
    val scroll = rememberScrollState()
    LaunchedEffect(page) { scroll.scrollTo(0) }
    return fillMaxWidth().scrollsVisibly(bar, state = scroll)
}

/** The words of all pages on top of each other. They come and go with the climb. */
@Composable
private fun SlidingWords(state: TutorialState, size: TutorialTextSize, modifier: Modifier = Modifier) {
    val aside = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -150.dp else 150.dp
    val step by remember { derivedStateOf { currentStep(state.shown) } }
    Box(modifier) {
        repeat(TUTORIAL_PAGE_COUNT) { page ->
            TutorialPageWords(
                page,
                if (page == state.shownPage) step else 0,
                size,
                Modifier.graphicsLayer {
                    alpha = (1f - 2.4f * abs(page - state.place)).coerceIn(0f, 1f)
                    translationX = aside.toPx() * (page - state.place)
                },
                isRead = page == state.page,
            )
        }
    }
}

@Composable
private fun ClimbAndNext(
    state: TutorialState,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    isOnCard: Boolean = false,
    gap: Dp = 14.dp,
) {
    val isDark = LocalPageColors.current.isDark
    val isLast by remember { derivedStateOf { state.isLast } }
    val (ground, ink) = when {
        !isOnCard -> TutorialNextGround to TutorialButtonInk
        isDark -> TutorialOnDarkKey to TutorialOnDarkKeyInk
        else -> TutorialButtonInk to TutorialOnDoneGreen
    }
    Column(modifier, Arrangement.spacedBy(gap)) {
        val track = if (isOnCard) tutorialInk(state.page, isDark, isOnCard = true) else TutorialOnDoneGreen
        TutorialClimb({ state.place }, state.page, track)
        val text = stringResource(if (isLast) R.string.tutorial_done else R.string.tutorial_next)
        TutorialButton(text, ground, ink, onNext, Modifier.fillMaxWidth().heightIn(min = TouchSize.button))
    }
}

@Composable
private fun SkipButton(onSkip: () -> Unit, modifier: Modifier = Modifier) = TutorialButton(
    stringResource(R.string.tutorial_skip),
    TutorialSkipGround,
    TutorialButtonInk,
    onSkip,
    modifier.heightIn(min = 52.dp),
)

@Composable
private fun TutorialButton(text: String, ground: Color, ink: Color, onClick: () -> Unit, modifier: Modifier) {
    Box(
        modifier.widthIn(min = TouchSize.least).pressedGently(ground, CircleShape, content = ink, onClick = onClick)
            .padding(horizontal = Space.xl, vertical = Space.s),
        Alignment.Center,
    ) {
        val style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight(680))
        Text(text, color = ink, textAlign = TextAlign.Center, style = style)
    }
}

/** Stands in for the picture when the text is very large. */
@Composable
private fun SkyAndHills(moment: () -> Moment) {
    val values = remember { MomentValues { "" } }
    Canvas(Modifier.fillMaxSize()) {
        values.update(moment())
        drawRect(Color(values.color("b0")))
        val unit = size.height / STAGE_HEIGHT
        val hills = Path()
        hills.moveTo(0f, size.height)
        for (part in 0..39) hills.lineTo(size.width * part / 39f, unit * (690f + 12f * sin(part / 6f)))
        hills.lineTo(size.width, size.height)
        drawPath(hills, Color(values.color("f")))
    }
}

/** At the end, a hole grows from the four corners in [from] until only the app below is left. */
private fun Modifier.opensIntoApp(state: TutorialState, from: (width: Float, height: Float) -> FloatArray) =
    graphicsLayer {
        compositingStrategy = if (state.isEnding) CompositingStrategy.Offscreen else CompositingStrategy.Auto
    }.drawWithContent {
        drawContent()
        val part = state.ending ?: return@drawWithContent
        val hole = endingHole(part, size.width, size.height, from(size.width, size.height))
        drawPath(hole.asComposePath(), Color.Black, blendMode = BlendMode.Clear)
    }

/** The corners of a quarter of the screen, in its middle. */
private fun middleOf(width: Float, height: Float): FloatArray {
    val (left, right) = width * 0.375f to width * 0.625f
    val (top, bottom) = height * 0.375f to height * 0.625f
    return floatArrayOf(left, top, right, top, right, bottom, left, bottom)
}

/** The climb follows the finger, and a tap shows the three steps again. [forward] is -1 if forward is to the left. */
private fun Modifier.climbByHand(state: TutorialState, forward: Float): Modifier = pointerInput(state, forward) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val from = state.place
        var way = 0f
        var isCutOff = !state.mayAct
        val follow = { change: PointerInputChange ->
            isCutOff = isCutOff || !state.mayAct
            if (!isCutOff) {
                change.consume()
                way = (change.position.x - down.position.x) * forward
                if (state.hasMovement) {
                    state.place = (from + way / 340.dp.toPx()).coerceIn(0f, TUTORIAL_LAST_PAGE.toFloat())
                }
            }
        }
        val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> follow(change) }
        if (start == null) {
            val up = currentEvent.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
            val isTap = !up.pressed && (up.position - down.position).getDistance() < viewConfiguration.touchSlop
            if (isTap && !up.isConsumed && !isCutOff) state.replay()
            return@awaitEachGesture
        }
        state.isDragging = true
        try {
            val isLifted = horizontalDrag(start.id, follow)
            val isFar = abs(way) > 45.dp.toPx()
            if (isLifted && !isCutOff && isFar) state.open(from.roundToInt() + way.sign.toInt())
        } finally {
            state.isDragging = false
        }
    }
}
