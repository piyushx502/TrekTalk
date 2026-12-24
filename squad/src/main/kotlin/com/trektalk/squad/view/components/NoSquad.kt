package com.trektalk.squad.view.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.PillButton
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.squad.R

private const val WIDTH = 300f
private const val HEIGHT = 200f
private val Widest = 300.dp

private fun path(data: String) = PathParser().parsePathString(data).toPath()

/** Stands in the place of the list before the first squad. All of it scrolls. */
@Composable
internal fun NoSquad(
    isBusy: Boolean, onCreate: () -> Unit, onJoin: () -> Unit, emergencyContact: @Composable (Modifier) -> Unit,
) = Box(
    Modifier.fillMaxSize(), Alignment.TopCenter,
) {
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    Column(
        Modifier.verticalScroll(rememberScrollState()).widthIn(max = MaxWidth.text)
            .padding(horizontal = Space.xl, vertical = Space.l),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PeopleOnHill(Modifier.widthIn(max = Widest))
        Text(
            stringResource(R.string.squad_none), Modifier.padding(top = Space.xl).semantics { heading() },
            page.content, style = type.titleLarge, textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.squad_none_text),
            Modifier.widthIn(max = Widest).padding(top = 6.dp, bottom = 20.dp), page.quiet,
            style = type.bodyLarge, textAlign = TextAlign.Center,
        )
        val wide = Modifier.widthIn(max = Widest).fillMaxWidth()
        PillButton(stringResource(R.string.squad_create), onCreate, wide, enabled = !isBusy)
        Spacer(Modifier.height(10.dp))
        PillButton(stringResource(R.string.squad_join), onJoin, wide, isQuiet = true, enabled = !isBusy)
        // Nobody else can get an SOS from this phone now.
        Box(
            Modifier.padding(top = Space.xl).widthIn(max = MaxWidth.action).fillMaxWidth()
                .background(page.card, RoundedCornerShape(28.dp)),
        ) { emergencyContact(Modifier) }
    }
}

/** Three people on a hill. It says nothing that the words below it do not say. */
@Composable
private fun PeopleOnHill(modifier: Modifier) {
    val colors = LocalPageColors.current.hills
    val far = remember {
        path("M0 118C38 86 66 52 98 50C130 48 144 94 176 94C206 94 226 64 254 64C276 64 290 78 300 88V200H0Z")
    }
    val middle = remember { path("M0 150C60 116 110 112 160 118S250 130 300 122V200H0Z") }
    val near = remember { path("M0 182C70 156 200 160 300 170V200H0Z") }
    Canvas(modifier.aspectRatio(WIDTH / HEIGHT).clip(RoundedCornerShape(40.dp))) {
        drawRect(colors.sky)
        scale(size.width / WIDTH, Offset.Zero) {
            drawPath(far, colors.far)
            drawPath(middle, colors.middle)
            drawPath(near, colors.near)
            person(120f, 82f, 26f, colors.near)
            person(154f, 78f, 28f, colors.near)
            person(188f, 86f, 24f, colors.near)
        }
    }
}

private fun DrawScope.person(middle: Float, top: Float, height: Float, color: Color) {
    drawRoundRect(color, Offset(middle - 8, top), Size(16f, 16f), CornerRadius(7f))
    drawRoundRect(color, Offset(middle - 11, top + 19), Size(22f, height), CornerRadius(9f))
}
