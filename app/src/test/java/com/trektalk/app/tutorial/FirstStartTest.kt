package com.trektalk.app.tutorial
import android.os.Looper
import androidx.compose.ui.semantics.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import com.trektalk.app.*
import com.trektalk.shared.data.settings.AppSettings
import org.junit.*
import org.junit.Assert.assertTrue
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34], application = StartedByTest::class, qualifiers = "w390dp-h800dp",
    shadows = [NoMapLibrary::class], instrumentedPackages = ["com.trektalk.app.map"],
)
class FirstStartTest {
    @get:Rule val rule = createEmptyComposeRule()
    private lateinit var app: ActivityScenario<MainActivity>

    @Before fun open() = run {
        rule.mainClock.autoAdvance = false
    }.also { app = ActivityScenario.launch(MainActivity::class.java) }

    @After fun stop() = app.close().also { shadowOf(Looper.getMainLooper()).idle() }.also { stopApp() }
    private val tabs = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
    private fun waitFor(matcher: SemanticsMatcher) {
        val end = System.nanoTime() + 20_000_000_000
        while (rule.onAllNodes(matcher).fetchSemanticsNodes().isEmpty()) {
            check(System.nanoTime() < end) { "Not on the screen" }
            shadowOf(Looper.getMainLooper()).idle().also { rule.mainClock.advanceTimeBy(50) }.also { Thread.sleep(5) }
        }
    }

    @Test fun `a new person gets the tutorial, and Skip leads to the tabs for good`() {
        waitFor(hasText("Skip")).also { rule.onAllNodes(tabs).assertCountEquals(0) }
        rule.onNode(hasText("Skip")).performClick().also { waitFor(tabs) }
        rule.onAllNodes(hasText("Skip")).assertCountEquals(0)
        assertTrue(GlobalContext.get().get<AppSettings>().tutorialSeen.value)
    }
}
