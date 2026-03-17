package Ratchets

import android.content.Context
import android.util.Base64
import androidx.test.platform.app.InstrumentationRegistry
import org.gisa.shout.handshake.Keystore
import org.gisa.shout.ratchets.Ratchets
import org.gisa.shout.ratchets.serialize
import org.gisa.shout.ratchets.toOperatorCiphertext
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.operatorfoundation.aes.Ciphertext
import org.operatorfoundation.aes.Nonce
import org.operatorfoundation.madh.MADH
import org.operatorfoundation.ratchet.PlaintextMessage
import org.operatorfoundation.ratchet.PlaintextMessageType

class RatchetTest {

    private lateinit var context: Context
    private var aliceAddress = "+123456789"
    private var bobAddress = "+223456789"
    private var aliceSessionId = 0
    private var bobSessionId = 1
    val aliceKeypair = MADH.generateKeypair()
    val bobKeypair = MADH.generateKeypair()

    @Before
    fun setup() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        Keystore(
            sessionId = aliceSessionId,
            address = bobAddress,
            publicKey = aliceKeypair.publicKey.bytes,
            privateKey = aliceKeypair.privateKey.bytes,
            remotePublicKey = bobKeypair.publicKey.bytes
        ).save(context)

        Keystore(
            sessionId = bobSessionId,
            address = aliceAddress,
            publicKey = bobKeypair.publicKey.bytes,
            privateKey = bobKeypair.privateKey.bytes,
            remotePublicKey = aliceKeypair.publicKey.bytes
        ).save(context)
    }

    @After
    fun reset() {
        Keystore.clear(context)
    }

    @Test
    fun ratchetEncryptDecrypt() {
        val aliceRatchets = Ratchets(context, aliceAddress, aliceSessionId)
        val bobRatchets = Ratchets(context, bobAddress, bobSessionId)

        val originalMessage = PlaintextMessage(
            type = PlaintextMessageType.UNCOMPRESSED_TEXT,
            bytes = "Hello, World!".toByteArray()
        )

        val ciphertext = aliceRatchets.forSending(originalMessage)
        assertNotNull(ciphertext)
        val outputMessage = bobRatchets.forReceiving(ciphertext!!)

        assertEquals(originalMessage, outputMessage)

        val ciphertext1 = bobRatchets.forSending(originalMessage)
        assertNotNull(ciphertext1)
        assertNotEquals(ciphertext, ciphertext1)

        val outputMessage1 = aliceRatchets.forReceiving(ciphertext1!!)

        assertEquals(originalMessage, outputMessage1)
    }

    @Test
    fun deserializeCiphertextTest() {
        val nonce = Nonce(ByteArray(12))
        val encrypted = "encrypted".encodeToByteArray()
        val tag = ByteArray(16)

        val expected = Ciphertext(nonce = nonce, encrypted = encrypted, tag = tag)
        val output = Base64.encodeToString(ByteArray(32) + expected.serialize(), Base64.DEFAULT)
            .toOperatorCiphertext()

        assertArrayEquals(expected.nonce.bytes, output.second.nonce.bytes)
        assertArrayEquals(expected.encrypted, output.second.encrypted)
        assertArrayEquals(expected.tag, output.second.tag)
    }
}
