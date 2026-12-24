package com.trektalk.shared.domain.crypto

import com.trektalk.shared.domain.message.MessageType
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class MessageCryptoTest {
    private fun String.hex() = chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    private val header = Header(FORMAT_VERSION, MessageType.Text.code, -5, -6, -7, 4_000_000_000)

    @Test
    fun `key derivation matches RFC 5869 test case 1`() = assertContentEquals(
        "3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865".hex(),
        hkdfSha256("0b".repeat(22).hex(), "000102030405060708090a0b0c".hex(), "f0f1f2f3f4f5f6f7f8f9".hex(), 42),
    )

    @Test
    fun `key derivation matches RFC 5869 test case 3, without salt`() = assertContentEquals(
        "8da4e775a563c18f715f802a063c5a31b8a11f5c5ee1879ec3454e5f3c738d2d9d201395faa4b61a96c8".hex(),
        hkdfSha256("0b".repeat(22).hex(), ByteArray(0), ByteArray(0), 42),
    )

    @Test
    fun `encryption matches the published AES-GCM test case 4`() = assertContentEquals(
        (
            "42831ec2217774244b7221b784d0d49ce3aa212f2c02a4e035c17e2329aca12e" +
                "21d514b25466931c7d8f6a5aac84aa051ba30b396a0aac973d58e091" + "5bc94fbc3221a5db94fae95ae7121a47"
            ).hex(),
        aesGcmSeal(
            key = "feffe9928665731c6d6a8f9467308308".hex(),
            iv = "cafebabefacedbaddecaf888".hex(),
            protectedData = "feedfacedeadbeeffeedfacedeadbeefabaddad2".hex(),
            content = (
                "d9313225f88406e5a55909c5aff5269a86a7a9531534f7da2e4c303d8a318a72" +
                    "1c3c0c95956809532fcf0e2449a6b525b16aedf5aa0de657ba637b39"
                ).hex(),
        ),
    )

    @Test
    fun `a sealed message opens again and has 50 bytes of overhead`() {
        val crypto = MessageCrypto(ByteArray(16) { 1 })
        val message = crypto.seal(header, "hello".encodeToByteArray())
        assertEquals(55, message.size)
        assertEquals(header, Header.read(message))
        assertContentEquals("hello".encodeToByteArray(), crypto.open(message))
    }

    @Test
    fun `changing any single byte makes a message invalid`() {
        val crypto = MessageCrypto(ByteArray(16) { 1 })
        val message = crypto.seal(header, "hello".encodeToByteArray())
        for (i in message.indices) {
            val changed = message.copyOf().also { it[i] = (it[i].toInt() xor 1).toByte() }
            assertNull(crypto.open(changed), "byte $i")
        }
    }

    @Test
    fun `another squad's key cannot open a message`() {
        val message = MessageCrypto(ByteArray(16) { 1 }).seal(header, "hello".encodeToByteArray())
        assertNull(MessageCrypto(ByteArray(16) { 2 }).open(message))
    }

    @Test
    fun `the same content never looks the same twice`() {
        val crypto = MessageCrypto(ByteArray(16) { 1 })
        assertFalse(crypto.seal(header, ByteArray(9)).contentEquals(crypto.seal(header, ByteArray(9))))
    }

    @Test
    fun `oversized messages are rejected before opening`() {
        val crypto = MessageCrypto(ByteArray(16) { 1 })
        assertNull(crypto.open(ByteArray(MAX_MESSAGE_BYTES + 1)))
    }
}
