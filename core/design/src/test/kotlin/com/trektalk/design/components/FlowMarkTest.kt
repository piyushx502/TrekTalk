package com.trektalk.design.components

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class FlowMarkTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `it knows the place of every choice as soon as they are there, and after they move`() {
        lateinit var mark: FlowMark
        var isMore by mutableStateOf(false)
        rule.setContent {
            mark = rememberFlowMark()
            Column(Modifier.flowMark(mark, "a", Color.Black, 8.dp)) {
                if (isMore) Box(Modifier.size(100.dp, 20.dp))
                for (key in listOf("a", "b")) Box(Modifier.size(100.dp, 40.dp).markPlace(mark, key))
            }
        }
        rule.waitForIdle()
        val px = rule.density.density
        assertEquals(Rect(0f, 0f, 100 * px, 40 * px), mark.places["a"])
        assertEquals(Rect(0f, 40 * px, 100 * px, 80 * px), mark.places["b"])
        rule.runOnUiThread { isMore = true }
        rule.waitForIdle()
        assertTrue(mark.places.getValue("a").top == 20 * px)
    }
}
