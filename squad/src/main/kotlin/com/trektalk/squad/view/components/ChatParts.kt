package com.trektalk.squad.view.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.needsRail
import com.trektalk.design.components.part
import com.trektalk.design.components.rememberPicture
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.shared.domain.chat.ChatPerson
import kotlin.math.max

/** Like every pill, a pressed key changes its colour a little. Nothing flashes over it. */
private const val PRESSED = 0.14f

/** A rounded square with a sign, such as Send and Play. */
@Composable
internal fun ChatKey(
    @DrawableRes icon: Int, description: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    size: Dp = 56.dp, ground: Color = LocalPageColors.current.key, sign: Color = LocalPageColors.current.onKey,
) {
    val touches = remember { MutableInteractionSource() }
    val isDown by touches.collectIsPressedAsState()
    Box(
        modifier.size(size).semantics { contentDescription = description }
            .clickable(touches, indication = null, role = Role.Button, onClick = onClick)
            .background(if (isDown) lerp(ground, sign, PRESSED) else ground, RoundedCornerShape(size * 0.36f)),
        Alignment.Center,
    ) {
        // The sign of a key changes softly, as play does to stop.
        Crossfade(icon, animationSpec = Flow.open(), label = "sign") {
            Icon(painterResource(it), null, Modifier.size(28.dp), tint = sign)
        }
    }
}

/** Somebody's picture, or the first letter. The colour differs by person, because two can have the same name. */
@Composable
internal fun PersonTile(person: ChatPerson, name: String, size: Dp = 36.dp) {
    val colors = LocalPageColors.current.squads
    val color = colors[person.key.mod(colors.size)]
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(color).clearAndSetSemantics { },
        Alignment.Center,
    ) {
        val image = rememberPicture(person.picture?.bytes)
        if (image != null) {
            Image(image, null, Modifier.size(size), contentScale = ContentScale.Crop)
        } else {
            val height = with(LocalDensity.current) { (size / 2).toSp() }
            Text(
                firstLetter(name), color = LocalPageColors.current.content, fontSize = height, lineHeight = height,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/**
 * The loudness of a sound, from 0 to 1 for each bar. What was played already is darker. [part] is read while drawing.
 */
@Composable
internal fun Wave(bars: List<Float>, part: () -> Float, modifier: Modifier = Modifier) {
    val page = LocalPageColors.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(
        modifier.drawBehind {
            if (bars.isEmpty()) return@drawBehind
            val wide = 3.dp.toPx()
            val most = (size.width / (wide * 1.6f)).toInt().coerceAtLeast(1)
            // On a narrow screen, several share one. The loudest counts, or short words would vanish.
            val shown = if (bars.size <= most) bars else bars.chunked((bars.size + most - 1) / most) { it.max() }
            val step = if (shown.size > 1) (size.width - wide) / (shown.size - 1) else 0f
            val played = part() * shown.size
            shown.forEachIndexed { i, loud ->
                val high = (size.height * loud.coerceIn(0f, 1f)).coerceAtLeast(wide)
                val x = if (isRtl) size.width - wide - i * step else i * step
                drawRoundRect(
                    if (i < played) page.content else page.chat.wave, Offset(x, (size.height - high) / 2),
                    Size(wide, high), CornerRadius(wide / 2),
                )
            }
        },
    )
}

private const val HILLS_WIDTH = 390f
private const val HILLS_HEIGHT = 374f
private val Hills = listOf(
    "M0 110C50 70 86 24 128 22C170 20 188 78 230 78C268 78 296 40 332 40C360 40 380 56 390 70V374H0Z",
    "M0 170C58 130 110 124 162 144C222 166 280 118 390 136V374H0Z",
    "M0 240C78 200 144 206 208 222C274 238 340 216 390 202V374H0Z",
)

/**
 * Faint hills behind the messages. They stand on the lower edge and take less than half of the page. Beside the tabs
 * there are none, because the page ends there and would cut them off.
 */
@Composable
internal fun ChatHills(modifier: Modifier = Modifier) {
    val window = LocalWindowInfo.current.containerDpSize
    if (needsRail(window.width, window.height)) return
    val colors = LocalPageColors.current.chat.hills
    val paths = remember { Hills.map { PathParser().parsePathString(it).toPath() } }
    Box(
        modifier.fillMaxSize().drawBehind {
            val high = size.height * HILLS_HEIGHT / 844f
            translate(top = size.height - high) {
                scale(size.width / HILLS_WIDTH, high / HILLS_HEIGHT, Offset.Zero) {
                    paths.forEachIndexed { i, path -> drawPath(path, colors[i]) }
                }
            }
        },
    )
}
