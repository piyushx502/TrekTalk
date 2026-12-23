package com.trektalk.design

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.LocalTabRoom
import com.trektalk.design.theme.LocalBarColors
import com.trektalk.design.theme.TrekTalkTheme
import java.io.File
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The ways to look at a screen that most often break it. */
enum class Look(val qualifiers: String, val fontScale: Float = 1f) {
    Light("w411dp-h891dp-notnight-xhdpi"),
    Dark("w411dp-h891dp-night-xhdpi"),
    LargeText("w360dp-h740dp-notnight-xhdpi", fontScale = 2f),
    Sideways("w800dp-h360dp-land-notnight-xhdpi"),
}

/**
 * Draws screens without a phone and saves them in `build/pictures`. A screen that cannot be drawn fails the test. What
 * it looks like must be judged by somebody. As in a preview, a plain area stands in for the map.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
abstract class Pictures {
    @get:Rule
    val rule = createComposeRule()

    /** Call it once in a test. Dialogs are not part of the picture, so show their content alone. */
    protected fun picture(name: String, look: Look, content: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers(look.qualifiers)
        RuntimeEnvironment.setFontScale(look.fontScale)
        rule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                TrekTalkTheme { Surface { content() } }
            }
        }
        rule.waitForIdle()
        save(name, look)
    }

    /** The picture once more, after something was touched. */
    protected fun save(name: String, look: Look) {
        val folder = File("build/pictures").apply { mkdirs() }
        File(folder, "$name-${look.name}.png").outputStream().use {
            rule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}

/**
 * The room that a screen has in the app: the phone's own bars and the tabs take their part. A plain pill stands in for
 * the floating tabs, to show what is behind them. Sideways, the tabs stand beside the screen.
 */
@Composable
fun InApp(look: Look, content: @Composable () -> Unit) {
    if (look == Look.Sideways) {
        Box(Modifier.padding(start = 114.dp, top = 24.dp)) { content() }
        return
    }
    Box(Modifier.fillMaxSize().padding(top = 24.dp)) {
        CompositionLocalProvider(LocalTabRoom provides WindowInsets(bottom = 117.dp)) { content() }
        val bar = LocalBarColors.current
        Box(
            Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = 28.dp).fillMaxWidth()
                .height(76.dp).background(bar.ground, CircleShape),
        )
    }
}
