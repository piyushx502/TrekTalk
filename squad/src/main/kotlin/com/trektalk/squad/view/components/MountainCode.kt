package com.trektalk.squad.view.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.trektalk.design.theme.CodeColors
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

/** The empty edge that a camera needs to find the code, in squares of the code. */
private const val EDGE = 4

/** The three large squares in the corners. */
private const val EYE = 7

private const val SUN_ACROSS = 0.39f
private const val SUN_DOWN = 0.245f
private const val SUN_SIZE = 0.106f

/**
 * A QR code that is a view of mountains: its squares have the colour of the sky, the sun, the far or the near hills.
 * They are always dark on light, also in dark mode, or many cameras could not read it.
 */
@Composable
internal fun MountainCode(text: String, description: String, modifier: Modifier = Modifier) {
    val squares = remember(text) { squaresOf(text) }
    Spacer(
        modifier.clip(RoundedCornerShape(percent = 8)).semantics {
            contentDescription = description
            role = Role.Image
        }.drawWithCache {
            val view = View(squares)
            onDrawBehind { draw(view) }
        },
    )
}

private fun squaresOf(text: String): BitMatrix = QRCodeWriter().encode(
    text, BarcodeFormat.QR_CODE, 0, 0,
    // Still readable with a scratch, a drop of rain or the sun on the screen.
    mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 0),
)

/** One square of the code is 1 wide. The code begins at 0, and the edge lies around it. */
private class View(squares: BitMatrix) {
    val count = squares.width
    val sun = Offset(count * SUN_ACROSS, count * SUN_DOWN)
    val sunRadius = count * SUN_SIZE
    val farHills = below(::farTop)
    val nearHills = below(::nearTop)

    /** The squares of each colour in one path, so that drawing stays quick. */
    val squaresByColor: Map<Color, Path> = buildMap {
        for (y in 0 until count) {
            for (x in 0 until count) {
                if (squares[x, y] && !isEye(x, y)) getOrPut(colorAt(x, y), ::Path).addSquare(x, y)
            }
        }
    }

    val eyes = listOf(
        Offset.Zero to CodeColors.Sky, Offset((count - EYE).toFloat(), 0f) to CodeColors.Sky,
        Offset(0f, (count - EYE).toFloat()) to CodeColors.NearHills,
    )

    private fun isEye(x: Int, y: Int): Boolean {
        val last = count - EYE
        return (x < EYE && (y < EYE || y >= last)) || (x >= last && y < EYE)
    }

    private fun colorAt(x: Int, y: Int): Color = when {
        y > nearTop(x.toFloat()) -> CodeColors.NearHills
        y > farTop(x.toFloat()) -> CodeColors.FarHills
        hypot(x + 0.5f - sun.x, y + 0.5f - sun.y) < sunRadius -> CodeColors.Sun
        else -> CodeColors.Sky
    }

    /** Two summits. */
    private fun farTop(x: Float) =
        count * (0.5f - 0.143f * summit(x, 0.306f, 0.184f) - 0.224f * summit(x, 0.694f, 0.143f))

    private fun summit(x: Float, place: Float, width: Float): Float {
        val away = (x / count - place) / width
        return exp(-away * away)
    }

    private fun nearTop(x: Float) = count * (0.74f - 0.102f * sin(x / count * 6.125f + 0.6f))

    private fun below(top: (Float) -> Float) = Path().apply {
        val end = count + EDGE
        moveTo(-EDGE.toFloat(), end.toFloat())
        for (x in -EDGE..end) lineTo(x.toFloat(), top(x.toFloat()))
        lineTo(end.toFloat(), end.toFloat())
        close()
    }
}

private fun Path.addSquare(x: Int, y: Int) = addRoundRect(
    RoundRect(Rect(Offset(x.toFloat(), y.toFloat()), Size(1f, 1f)), CornerRadius(0.18f)),
)

private fun DrawScope.draw(view: View) {
    drawRect(CodeColors.SkyGround)
    scale(size.minDimension / (view.count + 2 * EDGE), pivot = Offset.Zero) {
        translate(EDGE.toFloat(), EDGE.toFloat()) {
            drawCircle(CodeColors.SunGround, view.sunRadius, view.sun)
            drawPath(view.farHills, CodeColors.FarGround)
            drawPath(view.nearHills, CodeColors.NearGround)
            for ((color, path) in view.squaresByColor) drawPath(path, color)
            for ((place, color) in view.eyes) {
                drawRoundRect(
                    color, place + Offset(0.5f, 0.5f), Size(6f, 6f), CornerRadius(1.9f), style = Stroke(1f),
                )
                drawRoundRect(color, place + Offset(2f, 2f), Size(3f, 3f), CornerRadius(1f))
            }
        }
    }
}
