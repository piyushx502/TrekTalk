package com.trektalk.shared

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InviteLockTest {
    private val invite = Invite.create()
    private val lock = InviteLock(invite)
    private val ravi = PhoneKeys.create()
    private val card = MemberCard(ravi.publicKey, -5, "Ravi")
    private val squadKey = createSquadKey()

    private fun ByteArray.changed(index: Int) = clone().also { it[index] = (it[index].toInt() xor 1).toByte() }

    @Test
    fun `a card can be read with the same invite only`() {
        val sealed = lock.sealCard(card)
        val opened = checkNotNull(InviteLock(checkNotNull(Invite.find(invite.toLink()))).openCard(sealed))
        assertArrayEquals(ravi.publicKey, opened.publicKey)
        assertEquals(-5L to "Ravi", opened.senderId to opened.name)
        assertEquals(card.checkNumber, opened.checkNumber)
        assertFalse(String(sealed, Charsets.ISO_8859_1).contains("Ravi"))

        for (i in sealed.indices) assertNull("byte $i", lock.openCard(sealed.changed(i)))
        assertNull(InviteLock(Invite.create()).openCard(sealed))
        // The server knows these two parts of the invite, but not the request key.
        val server = Invite(invite.roomId, invite.joinSecret, ByteArray(16))
        assertNull(InviteLock(server).openCard(sealed))
        for (size in 0..40) assertNull(lock.openCard(ByteArray(size)))
    }

    @Test
    fun `the check number has four digits and belongs to the phone`() {
        val numbers = List(50) { MemberCard(PhoneKeys.create().publicKey, 1, "Ravi").checkNumber }
        assertTrue(numbers.all { Regex("[0-9]{4}").matches(it) })
        assertTrue(numbers.toSet().size > 40)
    }

    @Test
    fun `only the accepted phone can open the squad key`() {
        val sealed = lock.sealSquadKey(squadKey, 3, ravi.publicKey)
        val restored = checkNotNull(PhoneKeys.parse(ravi.toText()))
        assertArrayEquals(squadKey, lock.openSquadKey(sealed, 3, restored))

        assertNull("another phone", lock.openSquadKey(sealed, 3, PhoneKeys.create()))
        assertNull("another version", lock.openSquadKey(sealed, 2, ravi))
        assertNull("another squad", InviteLock(Invite.create()).openSquadKey(sealed, 3, ravi))
        for (i in sealed.indices) assertNull("byte $i", lock.openSquadKey(sealed.changed(i), 3, ravi))
        for (size in 0..130) assertNull(lock.openSquadKey(ByteArray(size), 3, ravi))
    }

    @Test
    fun `someone without the request key cannot hand out a squad key`() {
        val server = InviteLock(Invite(invite.roomId, invite.joinSecret, ByteArray(16)))
        assertNull(lock.openSquadKey(server.sealSquadKey(squadKey, 1, ravi.publicKey), 1, ravi))
    }

    @Test
    fun `damaged phone keys are refused`() {
        for (text in listOf("", ".", "a", "!.!", "AA==.AA==")) assertNull(text, PhoneKeys.parse(text))
    }

    @Test
    fun `a waiting message stays the same message under a new key`() {
        val (old, new) = MessageCrypto(squadKey) to MessageCrypto(createSquadKey())
        val message = MessageSender(old, senderId = 7, session = 8).seal(Content.Text("hello"), 1_800_000_000)
        val relocked = checkNotNull(new.relock(message, old))
        assertEquals(Header.read(message), Header.read(relocked))
        assertNotEquals(message.toList(), relocked.toList())
        assertNull(old.open(relocked))
        assertArrayEquals(old.open(message), new.open(relocked))
        assertNull(new.relock(relocked, old))
    }
}
