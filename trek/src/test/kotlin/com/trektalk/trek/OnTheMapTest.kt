package com.trektalk.trek

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.SosCorner
import com.trektalk.trek.view.components.OnTheMap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Nothing on the map may get under the SOS corner, and the credits of the map must stay free. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w900dp-h900dp")
class OnTheMapTest {
    @get:Rule
    val rule = createComposeRule()

    private var map by mutableStateOf(DpSize(411.dp, 500.dp))
    private var hasCard by mutableStateOf(false)
    private var direction by mutableStateOf(LayoutDirection.Ltr)

    private fun parts() = rule.onAllNodesWithTag("part").run {
        List(fetchSemanticsNodes().size) { this[it].getUnclippedBoundsInRoot() }
    }

    private fun check(part: DpRect) {
        val isLtr = direction == LayoutDirection.Ltr
        val cornerStart = if (isLtr) map.width - SosCorner.width else 0.dp
        val cornerEnd = cornerStart + SosCorner.width
        val isBesideCorner = part.right <= cornerStart || part.left >= cornerEnd
        val isAboveCorner = part.bottom <= map.height - SosCorner.height
        assertTrue("$part is under the SOS corner of $map", isBesideCorner || isAboveCorner)
        assertTrue("$part covers the credits of $map", part.bottom <= map.height - 28.dp)
        assertTrue("$part leaves $map", part.left >= 0.dp && part.top >= 0.dp && part.right <= map.width)
    }

    @Test
    fun `nothing gets under the SOS corner`() {
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                Box(Modifier.requiredSize(map)) {
                    OnTheMap(
                        keys = { repeat(2) { Box(Modifier.testTag("part").size(56.dp)) } },
                        card = { if (hasCard) Box(Modifier.testTag("part").width(340.dp).height(200.dp)) },
                    )
                }
            }
        }
        // A tall phone, a phone on its side, the lowest map there is, and that map on a narrow phone.
        for (size in listOf(411 to 500, 480 to 336, 411 to 152, 320 to 152)) {
            for (card in listOf(false, true)) {
                for (way in LayoutDirection.entries) {
                    map = DpSize(size.first.dp, size.second.dp)
                    hasCard = card
                    direction = way
                    rule.waitForIdle()
                    val parts = parts()
                    assertTrue(parts.isNotEmpty())
                    if (!card) assertEquals(2, parts.size)
                    parts.forEach(::check)
                }
            }
        }
    }
}
