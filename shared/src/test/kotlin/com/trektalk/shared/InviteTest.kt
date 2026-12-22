package com.trektalk.shared

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InviteTest {
    private val invite = Invite.create()
    private val link = invite.toLink()

    @Test
    fun `an invite survives being shared, also inside a chat message`() {
        repeat(200) { Invite.create().let { assertEquals(it, Invite.find(it.toLink())) } }
        assertEquals(invite, Invite.find("Join my trek!\n$link\nSee you there"))
    }

    @Test
    fun `damaged and foreign invites are refused`() {
        val bad = listOf(
            "", "hello", "https://example.com/#r=1", link.dropLast(1), link + "A", link.replace("trektalk", "other"),
            link.replace("&j=", "&x="), link.replace(invite.roomId, invite.roomId.drop(1)),
        )
        for (text in bad) assertNull(text, Invite.find(text))
    }

    @Test
    fun `every invite is different and its secrets stay out of logs`() {
        assertNotEquals(link, Invite.create().toLink())
        assertFalse(invite.toString().contains(invite.joinSecretText))
    }
}
