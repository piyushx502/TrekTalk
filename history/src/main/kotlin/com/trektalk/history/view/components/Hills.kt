package com.trektalk.history.view.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import com.trektalk.design.theme.LocalPageColors

private const val WIDTH = 300f
private const val HEIGHT = 220f

private fun path(data: String) = PathParser().parsePathString(data).toPath()

/** A path that leads over hills to a flag. It says nothing that the words below it do not say. */
@Composable
internal fun Hills(modifier: Modifier = Modifier) {
    val colors = LocalPageColors.current.hills
    val far = remember {
        path("M0 128C38 96 66 62 98 60C130 58 144 104 176 104C206 104 226 74 254 74C276 74 290 88 300 98V220H0Z")
    }
    val middle = remember { path("M0 160C44 132 84 128 124 142C170 158 214 124 300 136V220H0Z") }
    val near = remember { path("M0 196C60 168 110 172 160 184C210 196 260 180 300 170V220H0Z") }
    val way = remember {
        path("M66 220C84 196 150 200 160 182C170 164 104 164 104 146C104 130 134 128 130 110C127 96 106 94 98 62")
    }
    val flag = remember { path("M98 30L122 38L98 46Z") }
    Canvas(modifier.aspectRatio(WIDTH / HEIGHT).clip(RoundedCornerShape(40.dp))) {
        drawRect(colors.sky)
        scale(size.width / WIDTH, Offset.Zero) {
            drawPath(far, colors.far)
            drawPath(middle, colors.middle)
            drawPath(near, colors.near)
            val dots = PathEffect.dashPathEffect(floatArrayOf(1f, 12f))
            drawPath(way, colors.way, style = Stroke(6f, cap = StrokeCap.Round, pathEffect = dots))
            drawLine(colors.way, Offset(98f, 60f), Offset(98f, 30f), 4f, StrokeCap.Round)
            drawPath(flag, colors.way)
            drawPath(flag, colors.way, style = Stroke(3f, join = StrokeJoin.Round))
        }
    }
}
