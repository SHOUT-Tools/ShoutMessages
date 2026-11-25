package Ratchets

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import tools.shout.mobile.handshake.SecureKeystore
import tools.shout.mobile.ratchets.Ratchets
import tools.shout.mobile.ratchets.serializeForSending
import tools.shout.mobile.ratchets.toCiphertext
import tools.shout.mobile.utils.encryption.EncryptableCurve25519PrivateKey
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
    private var aliceSessionId = 0L
    private var bobSessionId = 1L
    val aliceKeypair = MADH.generateKeypair()
    val bobKeypair = MADH.generateKeypair()

    @Before
    fun setup() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        SecureKeystore(
            sessionId = aliceSessionId,
            address = bobAddress,
            longtermPublicKey = aliceKeypair.publicKey.bytes,
            longtermPrivateKey = EncryptableCurve25519PrivateKey(aliceKeypair.privateKey.bytes),
            remotePublicKey = bobKeypair.publicKey.bytes
        ).save(context)

        SecureKeystore(
            sessionId = bobSessionId,
            address = aliceAddress,
            longtermPublicKey = bobKeypair.publicKey.bytes,
            longtermPrivateKey = EncryptableCurve25519PrivateKey(bobKeypair.privateKey.bytes),
            remotePublicKey = aliceKeypair.publicKey.bytes
        ).save(context)
    }

    @After
    fun reset() {
        SecureKeystore.clearAll(context)
    }

    @Test
    fun ratchetEncryptDecrypt() {
        val aliceRatchets = Ratchets(context, bobAddress)
        val bobRatchets = Ratchets(context, aliceAddress)
        aliceRatchets.launch()
        bobRatchets.launch()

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
        val output = (ByteArray(32) + expected.serializeForSending()).toCiphertext()

        assertArrayEquals(expected.nonce.bytes, output.second.nonce.bytes)
        assertArrayEquals(expected.encrypted, output.second.encrypted)
        assertArrayEquals(expected.tag, output.second.tag)
    }
}
