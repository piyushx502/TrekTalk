package com.trektalk.app

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ActivityScenario
import com.trektalk.app.map.PhoneOfflineMaps
import com.trektalk.design.components.SosTouch
import com.trektalk.shared.domain.maps.Area
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

/** The map library runs only on a phone. Without the location, the Trek tab shows no map. */
@Implements(PhoneOfflineMaps::class)
class NoMapLibrary {
    @Suppress("unused", "UnusedParameter", "FunctionName", "ktlint:standard:function-naming")
    @Implementation
    fun __constructor__(context: Context) = Unit

    @Suppress("FunctionOnlyReturningConstant")
    @Implementation
    fun getStyleUrl(): String = ""

    @Implementation
    fun getAreas(): StateFlow<List<Area>?> = MutableStateFlow(emptyList())
}

/** The whole app with its real screens, tabs and bar. Only the map library is missing. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34], application = StartedByTest::class, qualifiers = "w390dp-h800dp", shadows = [NoMapLibrary::class],
    instrumentedPackages = ["com.trektalk.app.map"],
)
class SlidingInAppTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private lateinit var app: ActivityScenario<MainActivity>

    @Before
    fun open() {
        app = ActivityScenario.launch(MainActivity::class.java)
    }

    @After
    fun stop() {
        app.close()
        shadowOf(RuntimeEnvironment.getApplication().mainLooper).idle()
        stopApp()
    }

    private fun tab(name: String) = rule.onNode(
        hasContentDescription(name) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab),
    )

    /** In the upper half, where every tab has something to touch or to scroll. */
    private fun slide(x: Float, y: Float = 0f) {
        rule.onRoot().performTouchInput {
            val start = Offset(if (x < 0) width * 0.8f else width * 0.2f, height * 0.4f)
            swipe(start, start + Offset(x * width, y * height), 400)
        }
        rule.waitForIdle()
    }

    @Test
    fun `a slide goes through the tabs, but never away from Trek`() {
        tab("Trek").assertIsSelected()
        slide(-0.6f)
        tab("Trek").assertIsSelected()
        tab("Squad").performClick()
        slide(-0.6f)
        tab("History").assertIsSelected()
        slide(0f, -0.2f)
        tab("History").assertIsSelected()
        slide(-0.6f)
        tab("Profile").assertIsSelected()
        slide(-0.6f)
        tab("Profile").assertIsSelected()
        slide(0.6f)
        tab("History").assertIsSelected()
        slide(0.6f)
        slide(0.6f)
        tab("Trek").assertIsSelected()
    }

    @Test
    fun `while SOS is held, no page slides away under it`() {
        tab("Squad").performClick()
        SosTouch.began()
        try {
            slide(-0.6f)
        } finally {
            SosTouch.ended()
        }
        tab("Squad").assertIsSelected()
        slide(-0.6f)
        tab("History").assertIsSelected()
    }
}
