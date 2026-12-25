package com.trektalk.trek

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.trektalk.design.Look
import com.trektalk.design.Pictures
import com.trektalk.design.components.HeightPoint
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.trek.view.components.ClimbStrip
import com.trektalk.trek.view.components.climbLine
import com.trektalk.trek.view.components.kilometerMarks
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val WAY = 8_440.0
private val Title = Size(90f, 24f)

class ClimbStripTest : Pictures() {
    private fun way(altitude: (Double) -> Double) = List(120) {
        val part = it / 119.0
        HeightPoint(part * WAY, altitude(part))
    }

    private val up = way { 3_000 + 665 * it + 40 * sin(it * 14) }
    private val down = way { 3_665 - 665 * it }

    private fun line(heights: List<HeightPoint>) = climbLine(heights, end = 346f, base = 68f, top = 12f, title = Title)

    @Test
    fun `the line goes from the start to the dot and uses the height`() {
        val line = line(up)
        assertEquals(0f, line.first().x, 0f)
        assertEquals(346f, line.last().x, 0.01f)
        assertEquals(12f, line.minOf { it.y }, 0.01f)
        assertTrue("the lowest place has ground below it", line.maxOf { it.y } < 68f)
    }

    @Test
    fun `a flat walk does not look like a mountain`() {
        val line = line(way { 3_000 + 4 * sin(it * 40) })
        assertTrue(line.maxOf { it.y } - line.minOf { it.y } < 6f)
    }

    @Test
    fun `a way that begins high does not run through the title`() {
        for (heights in listOf(down, listOf(HeightPoint(0.0, 3_000.0), HeightPoint(WAY, 2_000.0)))) {
            val line = line(heights)
            assertTrue("${line.first()}", line.filter { it.x <= Title.width }.all { it.y >= Title.height - 0.01f })
        }
        // One long piece, of which only the end is higher than the title.
        val (from, to) = line(listOf(HeightPoint(0.0, 0.0), HeightPoint(WAY, 500.0)))
        assertTrue(from.y + (to.y - from.y) * Title.width / to.x >= Title.height)
    }

    @Test
    fun `without a way there is no line`() {
        val start = HeightPoint(0.0, 3_000.0)
        for (heights in listOf(emptyList(), listOf(start), listOf(start, start))) {
            assertEquals(emptyList<Offset>(), line(heights))
        }
    }

    @Test
    fun `the marks stand at whole steps of the way`() {
        val marks = kilometerMarks(8.44)
        assertEquals("every kilometre and the start", 9, marks.size)
        assertEquals(5 / 8.44f, marks[5], 0.0001f)
        for (way in listOf(0.5, 1.7, 16.0, 16.1, 42.0, 300.0)) {
            val count = kilometerMarks(way).size
            assertTrue("$count marks for $way km", count in 3..17)
        }
        assertEquals(emptyList<Float>(), kilometerMarks(0.0))
    }

    @Test
    fun `the strip keeps its height when the first heights come and says once what it is`() {
        var heights by mutableStateOf(emptyList<HeightPoint>())
        rule.setContent { TrekTalkTheme { ClimbStrip(heights) } }
        fun strip() = rule.onNodeWithContentDescription("Climb so far").getUnclippedBoundsInRoot()
        val before = strip()
        heights = up
        rule.waitForIdle()
        assertEquals(before, strip())
        assertEquals(78.dp, before.height)
        assertEquals(0, rule.onAllNodes(hasText("Climb so far")).fetchSemanticsNodes().size)
    }

    @Test
    fun light() = picture("climb", Look.Light) { Strips() }

    @Test
    fun dark() = picture("climb", Look.Dark) { Strips() }

    @Test
    fun largeText() = picture("climb", Look.LargeText) { Strips() }

    @Composable
    private fun Strips() = Column(
        Modifier.fillMaxWidth().background(LocalPageColors.current.ground).padding(16.dp),
        Arrangement.spacedBy(24.dp),
    ) {
        for (heights in listOf(up, down, way { 3_000.0 }, emptyList())) ClimbStrip(heights)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { ClimbStrip(up) }
    }
}
