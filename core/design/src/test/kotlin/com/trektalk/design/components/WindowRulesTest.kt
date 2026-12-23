package com.trektalk.design.components

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WindowRulesTest {
    @Test
    fun `a phone has its tabs below and its panel under the map`() {
        assertFalse(needsRail(411.dp, 891.dp))
        assertFalse(isPanelBeside(411.dp, 800.dp))
    }

    @Test
    fun `a phone on its side has both beside the map`() {
        assertTrue(needsRail(800.dp, 360.dp))
        assertTrue(isPanelBeside(704.dp, 336.dp))
    }

    @Test
    fun `an upright tablet has its tabs at the side but the panel under the map`() {
        assertTrue(needsRail(800.dp, 1280.dp))
        assertFalse(isPanelBeside(704.dp, 1256.dp))
    }

    @Test
    fun `the panel always leaves room for the SOS button`() {
        assertEquals(480f, panelMaxHeight(800.dp).value, 0.01f)
        assertEquals(96f, panelMaxHeight(200.dp).value, 0.01f)
        assertEquals(0f, panelMaxHeight(90.dp).value, 0.01f)
        assertEquals(280f, panelWidth(480.dp).value, 0.01f)
        assertEquals(400f, panelWidth(1200.dp).value, 0.01f)
    }
}
