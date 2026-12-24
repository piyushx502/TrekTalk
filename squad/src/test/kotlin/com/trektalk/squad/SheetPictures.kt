package com.trektalk.squad

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.trektalk.design.Look
import com.trektalk.design.Pictures
import com.trektalk.design.components.SheetContent
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.Notice
import com.trektalk.shared.domain.squad.Role
import com.trektalk.shared.domain.squad.SquadNotice
import com.trektalk.shared.domain.squad.SquadPicture
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.squad.view.components.AddContent
import com.trektalk.squad.view.components.CreateContent
import com.trektalk.squad.view.components.DetailsContent
import com.trektalk.squad.view.components.DetailsHead
import com.trektalk.squad.view.components.DetailsWays
import com.trektalk.squad.view.components.InviteContent
import com.trektalk.squad.view.components.JoinContent
import com.trektalk.squad.view.components.LookContent
import com.trektalk.squad.view.components.Me
import com.trektalk.squad.view.components.NoticeContent
import com.trektalk.squad.view.components.OfferedContent
import com.trektalk.squad.view.components.PersonContent
import com.trektalk.squad.view.components.PushQuestionContent
import com.trektalk.squad.view.components.SheetBody
import com.trektalk.squad.view.components.SheetHead
import com.trektalk.squad.view.components.SureContent
import com.trektalk.squad.view.components.positionText
import com.trektalk.squad.view.components.rememberLookDraft
import org.junit.Test

/** Sheets have a window of their own, so what stands in them is drawn alone. */
class SheetPictures : Pictures() {
    private fun sheet(name: String, look: Look, content: @Composable ColumnScope.() -> Unit) =
        picture("sheet-$name", look) {
            Box(Modifier.fillMaxWidth().background(LocalPageColors.current.ground).padding(top = 31.dp)) {
                SheetContent(null, content)
            }
        }

    private fun titled(
        name: String, look: Look, title: String, text: String? = null, problem: String? = null,
        content: @Composable ColumnScope.() -> Unit,
    ) = sheet(name, look) { SheetBody({ SheetHead(title, text) }, problem, content) }

    private fun push(look: Look) =
        sheet("push", look) {
            SheetHead("Notifications while TrekTalk is closed", null)
            PushQuestionContent({}, {})
        }

    @Test
    fun push() = push(Look.Light)

    @Test
    fun pushDark() = push(Look.Dark)

    @Test
    fun pushLarge() = push(Look.LargeText)

    private val asked = trek.copy(requests = listOf(request("Lakshmi Venkataraman")))

    private fun details(name: String, look: Look, squad: SquadSummary = asked) =
        sheet("details-$name", look) {
            val isInCharge = squad.role.isInCharge
            SheetBody(
                { DetailsHead(squad, { now }, if (isInCharge) ({ }) else null, {}) },
            ) {
                DetailsContent(
                    squad, Me("Asha", 80), positionText(asha, squad.roomId), isBusy = false, { now }, DetailsWays(),
                )
            }
        }

    @Test
    fun details() = details("asked", Look.Light)

    @Test
    fun detailsDark() = details("asked", Look.Dark)

    @Test
    fun detailsLarge() = details("asked", Look.LargeText)

    @Test
    fun detailsSideways() = details("asked", Look.Sideways)

    @Test
    fun detailsMember() = details("member", Look.Light, family)

    @Test
    fun detailsMemberDark() = details("member", Look.Dark, family)

    @Test
    fun detailsAlone() = details("alone", Look.Light, nameless.copy(role = Role.Creator))

    @Test
    fun detailsGone() = details("gone", Look.Light, trek.copy(link = LinkState.SquadGone))

    private fun add(look: Look) = titled("add", look, "Another squad") { AddContent(false, {}, {}) }

    @Test
    fun add() = add(Look.Light)

    @Test
    fun addDark() = add(Look.Dark)

    @Test
    fun addLarge() = add(Look.LargeText)

    @Test
    fun addSideways() = add(Look.Sideways)

    private fun create(look: Look, needsOwnName: Boolean = false, name: String = "create") =
        titled(name, look, "Create a squad") { CreateContent(needsOwnName, 2, false) { _, _, _ -> } }

    @Test
    fun create() = create(Look.Light)

    @Test
    fun createDark() = create(Look.Dark)

    @Test
    fun createLarge() = create(Look.LargeText)

    @Test
    fun createSideways() = create(Look.Sideways)

    @Test
    fun createNoName() {
        create(Look.Light, needsOwnName = true, name = "create-no-name")
        rule.onNodeWithText("Create squad").performClick()
        save("sheet-create-no-name", Look.Light)
    }

    private fun invite(look: Look) =
        titled("invite", look, "Invite to Sahyadri group", "Let the others scan this code.") {
            InviteContent(trek.invite, {}, {})
        }

    @Test
    fun invite() = invite(Look.Light)

    @Test
    fun inviteDark() = invite(Look.Dark)

    @Test
    fun inviteLarge() = invite(Look.LargeText)

    @Test
    fun inviteSideways() = invite(Look.Sideways)

    private fun join(look: Look, problem: String? = null, name: String = "join") =
        titled(name, look, "Join a squad", problem = problem) { JoinContent({}, {}) }

    @Test
    fun join() = join(Look.Light)

    @Test
    fun joinDark() = join(Look.Dark)

    @Test
    fun joinLarge() = join(Look.LargeText)

    @Test
    fun joinSideways() = join(Look.Sideways)

    @Test
    fun joinWrong() = join(Look.Light, "This is not a TrekTalk invite.", "join-wrong")

    private fun look(look: Look, picture: ByteArray? = null, name: String = "look") =
        titled(name, look, "Name and picture", "Everybody in the squad sees them.") {
            val squad = trek.copy(look = trek.look.copy(picture = picture?.let { SquadPicture(1, it) }))
            LookContent("Sahyadri group", squad.look, rememberLookDraft(squad.look), false, picture != null, {}, {})
        }

    @Test
    fun look() = look(Look.Light)

    @Test
    fun lookDark() = look(Look.Dark)

    @Test
    fun lookLarge() = look(Look.LargeText)

    @Test
    fun lookSideways() = look(Look.Sideways)

    @Test
    fun lookPhoto() = look(Look.Light, stripes(64, 64), "look-photo")

    private fun ask(look: Look, needsOwnName: Boolean = true) = sheet("ask", look) {
        OfferedContent(needsOwnName, isWaiting = true, isBusy = false, {}, {})
    }

    @Test
    fun ask() = ask(Look.Light)

    @Test
    fun askDark() = ask(Look.Dark)

    @Test
    fun askLarge() = ask(Look.LargeText)

    @Test
    fun askSideways() = ask(Look.Sideways)

    @Test
    fun notice() = sheet("notice", Look.Light) { NoticeContent(SquadNotice(Notice.Removed, "Sahyadri group")) {} }

    @Test
    fun noticeLarge() =
        sheet("notice", Look.LargeText) { NoticeContent(SquadNotice(Notice.SafeNotTold, "Family")) {} }

    private fun leave(look: Look) = titled("leave", look, "Leave Sahyadri group?") {
        SureContent(listOf("Only somebody in the squad can let you in again."), "Leave squad", {}, {})
    }

    @Test
    fun leave() = leave(Look.Light)

    @Test
    fun leaveDark() = leave(Look.Dark)

    @Test
    fun leaveLarge() = leave(Look.LargeText)

    @Test
    fun person() = titled("person", Look.Light, "Tenzin Wangchuk") {
        PersonContent(four[1], Role.Creator, false, {}, {})
    }

    @Test
    fun personLarge() = titled("person", Look.LargeText, "Tenzin Wangchuk") {
        PersonContent(four[0], Role.Creator, false, {}, {})
    }
}
