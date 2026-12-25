package com.trektalk.app.view.navigation

import com.trektalk.app.push.Tap
import com.trektalk.squad.view.navigation.SquadChat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TappedChatTest {
    @Test
    fun `the notification about photos asks at once whether to save them`() {
        assertEquals(SquadChat("a", savePhotos = true), Tap.Photos("a").chat())
        assertEquals(SquadChat("a"), Tap.Chat("a").chat())
        assertEquals(SquadChat("a", isAboutPeople = true), Tap.Details("a").chat())
        assertNull(Tap.Squads.chat())
    }
}
