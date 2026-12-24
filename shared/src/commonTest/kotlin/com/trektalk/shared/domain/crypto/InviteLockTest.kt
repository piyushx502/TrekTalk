package com.trektalk.shared.domain.crypto

import com.trektalk.shared.domain.message.Content
import com.trektalk.shared.domain.message.MessageSender
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InviteLockTest {
    private val invite = Invite.create()
    private val lock = InviteLock(invite)
    private val ravi = PhoneKeys.create()
    private val card = MemberCard(ravi.publicKey, -5, "Ravi")
    private val squadKey = createSquadKey()

    private fun ByteArray.changed(index: Int) = copyOf().also {
        it[index] = (it[index].toInt() xor 1).toByte()
    }

    @Test
    fun `a card can be read with the same invite only`() {
        val sealed = lock.sealCard(card)
        val opened = checkNotNull(InviteLock(checkNotNull(Invite.find(invite.toLink()))).openCard(sealed))
        assertContentEquals(ravi.publicKey, opened.publicKey)
        assertEquals(-5L to "Ravi", opened.senderId to opened.name)
        assertEquals(card.checkNumber, opened.checkNumber)
        assertFalse(sealed.map { it.toInt().toChar() }.joinToString("").contains("Ravi"))

        for (i in sealed.indices) assertNull(lock.openCard(sealed.changed(i)), "byte $i")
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
        assertContentEquals(squadKey, lock.openSquadKey(sealed, 3, restored))

        assertNull(lock.openSquadKey(sealed, 3, PhoneKeys.create()), "another phone")
        assertNull(lock.openSquadKey(sealed, 2, ravi), "another version")
        assertNull(InviteLock(Invite.create()).openSquadKey(sealed, 3, ravi), "another squad")
        for (i in sealed.indices) assertNull(lock.openSquadKey(sealed.changed(i), 3, ravi), "byte $i")
        for (size in 0..130) assertNull(lock.openSquadKey(ByteArray(size), 3, ravi))
    }

    @Test
    fun `someone without the request key cannot hand out a squad key`() {
        val server = InviteLock(Invite(invite.roomId, invite.joinSecret, ByteArray(16)))
        assertNull(lock.openSquadKey(server.sealSquadKey(squadKey, 1, ravi.publicKey), 1, ravi))
    }

    @Test
    fun `damaged phone keys are refused`() {
        for (text in listOf("", ".", "a", "!.!", "AA==.AA==", "${ravi.toText()}.extra")) {
            assertNull(PhoneKeys.parse(text), text)
        }
        val badCard = lock.sealCard(MemberCard(ByteArray(91), -5, "Bad"))
        assertNull(lock.openCard(badCard))
    }

    @Test
    fun `a waiting message stays the same message under a new key`() {
        val (old, new) = MessageCrypto(squadKey) to MessageCrypto(createSquadKey())
        val message = MessageSender(old, senderId = 7, session = 8).seal(Content.Text("hello"), 1_800_000_000)
        val relocked = checkNotNull(new.relock(message, old))
        assertEquals(Header.read(message), Header.read(relocked))
        assertNotEquals(message.toList(), relocked.toList())
        assertNull(old.open(relocked))
        assertContentEquals(old.open(message), new.open(relocked))
        assertNull(new.relock(relocked, old))
    }
}
