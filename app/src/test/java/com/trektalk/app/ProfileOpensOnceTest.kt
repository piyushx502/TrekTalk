package com.trektalk.app

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.storage.TrackPointEntity
import com.trektalk.shared.storage.TrekDao
import com.trektalk.shared.storage.TrekEntity
import java.util.concurrent.CompletableFuture
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private const val TREKS = 3
private const val MOST_FRAMES = 10

/** What Profile showed before is there when it opens again. It is not drawn empty first and then filled. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34], application = StartedByTest::class, qualifiers = "w390dp-h800dp", shadows = [NoMapLibrary::class],
    instrumentedPackages = ["com.trektalk.app.map"],
)
class ProfileOpensOnceTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private lateinit var app: ActivityScenario<MainActivity>

    @Before
    fun open() {
        val dao = GlobalContext.get().get<TrekDao>()
        CompletableFuture.runAsync {
            repeat(TREKS) {
                val id = dao.insertTrek(TrekEntity(0, it * 10L + 1, it * 10L + 2, TrackingMode.entries.first()))
                // With a height, or nobody knows the climb and Profile shows a dash for it.
                dao.insertPoint(TrackPointEntity(0, id, it * 10L + 1, 12.9, 77.6, 5f, 900.0, 1f, 0f))
            }
        }.get()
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

    private fun count(matcher: SemanticsMatcher) = rule.onAllNodes(matcher).fetchSemanticsNodes().size

    @Test
    fun `from its first picture on, Profile shows what it showed before`() {
        tab("Profile").performClick()
        rule.waitUntil { count(hasText("$TREKS")) == 1 }
        tab("Squad").performClick()
        rule.waitForIdle()

        rule.mainClock.autoAdvance = false
        tab("Profile").performClick()
        var frames = 0
        while (count(hasText("Statistics")) == 0) {
            check(++frames < MOST_FRAMES) { "Profile did not open" }
            rule.mainClock.advanceTimeByFrame()
        }
        check(count(hasText("$TREKS")) == 1) { "The number of treks is missing in the first picture" }
        check(count(hasContentDescription("not known")) == 0) { "The first picture has dashes" }
    }
}
