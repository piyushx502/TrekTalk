package com.trektalk.squad

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.trektalk.design.Look
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.squad.Notice
import com.trektalk.shared.domain.squad.Role
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.squad.view.components.InviteDialog
import com.trektalk.squad.view.components.JoinDialog
import com.trektalk.squad.view.components.MemberDialogs
import com.trektalk.squad.view.components.NoticeDialog
import com.trektalk.squad.view.components.OfferedInvite
import com.trektalk.squad.view.components.SwitchQuestion
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * With a text field in a dialog, also in a plain one of Material, Robolectric only comes to rest on a screen this
 * narrow.
 */
private const val NARROW = "w320dp-h700dp-notnight-xhdpi"

/** The dialogs have a window of their own, so they are drawn apart from the screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-notnight-xhdpi")
class DialogPictures {
    @get:Rule
    val rule = createComposeRule()

    private fun dialog(
        name: String, look: Look = Look.Light, fontScale: Float = look.fontScale, content: @Composable () -> Unit,
    ) {
        if (look != Look.Light) RuntimeEnvironment.setQualifiers(look.qualifiers)
        RuntimeEnvironment.setFontScale(fontScale)
        rule.setContent {
            TrekTalkTheme {
                Surface(Modifier.fillMaxSize()) { Box(Modifier.fillMaxSize()) }
                content()
            }
        }
        rule.waitForIdle()
        val folder = File("build/pictures").apply { mkdirs() }
        File(folder, "dialog-$name-${look.name}.png").outputStream().use {
            rule.onNode(isDialog()).captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private val invite = Invite.create()
    private val asha = SquadState(name = "Asha", offered = invite)

    @Test
    fun invite() = dialog("invite") { InviteDialog(invite, {}, {}) }

    @Test
    fun inviteDark() = dialog("invite", Look.Dark) { InviteDialog(invite, {}, {}) }

    @Test
    fun inviteLarge() = dialog("invite", Look.LargeText) { InviteDialog(invite, {}, {}) }

    @Test
    fun inviteSideways() = dialog("invite", Look.Sideways) { InviteDialog(invite, {}, {}) }

    @Test
    @Config(qualifiers = NARROW)
    fun join() = dialog("join") { JoinDialog({}, {}, {}) }

    @Test
    @Config(qualifiers = NARROW)
    fun joinLarge() = dialog("join-large", fontScale = 2f) { JoinDialog({}, {}, {}) }

    @Test
    @Config(qualifiers = NARROW)
    fun offered() = dialog("offered") { OfferedInvite(asha, {}, {}, {}) }

    @Test
    fun switch() = dialog("switch") { SwitchQuestion({}, {}) }

    @Test
    fun notice() = dialog("notice") { NoticeDialog(Notice.Removed) {} }

    @Test
    fun member() =
        dialog("member") { MemberDialogs(member("Tenzin Wangchuk", 6), Role.Creator, {}, {}, {}) }

    @Test
    fun memberDark() =
        dialog("member", Look.Dark) { MemberDialogs(member("Tenzin Wangchuk", 6), Role.Creator, {}, {}, {}) }
}
