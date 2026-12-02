package Ratchets

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import tools.shout.mobile.handshake.SecureKeystore
import tools.shout.mobile.ratchets.RatchetsApi
import tools.shout.mobile.helpers.serializeForSending
import tools.shout.mobile.helpers.toCiphertext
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
import org.operatorfoundation.ratchet.models.PlaintextMessage
import org.operatorfoundation.ratchet.models.PlaintextMessageType

class RatchetTest {

    private lateinit var context: Context
    private var aliceAddress = "+123456789"
    private var bobAddress = "+223456789"
    private var aliceSessionId = 0L
    private var bobSessionId = 1L
    val aliceKeypair = MADH.generateKeypair()
    val bobKeypair = MADH.generateKeypair()
    val aliceEphemeralKeypair = MADH.generateKeypair()
    val bobEphemeralKeypair = MADH.generateKeypair()

    @Before
    fun setup() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        SecureKeystore(
            sessionId = aliceSessionId,
            address = bobAddress,
            longtermPublicKey = aliceKeypair.publicKey.bytes,
            longtermPrivateKey = EncryptableCurve25519PrivateKey(aliceKeypair.privateKey.bytes),
            remoteLongtermPublicKey = bobKeypair.publicKey.bytes,
            ephemeralPublicKey = aliceEphemeralKeypair.publicKey.bytes,
            ephemeralPrivateKey = EncryptableCurve25519PrivateKey(aliceEphemeralKeypair.privateKey.bytes),
            remoteEphemeralPublicKey = bobEphemeralKeypair.publicKey.bytes
        ).save(context)

        SecureKeystore(
            sessionId = bobSessionId,
            address = aliceAddress,
            longtermPublicKey = bobKeypair.publicKey.bytes,
            longtermPrivateKey = EncryptableCurve25519PrivateKey(bobKeypair.privateKey.bytes),
            remoteLongtermPublicKey = aliceKeypair.publicKey.bytes,
            ephemeralPublicKey = bobEphemeralKeypair.publicKey.bytes,
            ephemeralPrivateKey = EncryptableCurve25519PrivateKey(bobEphemeralKeypair.privateKey.bytes),
            remoteEphemeralPublicKey = aliceEphemeralKeypair.publicKey.bytes
        ).save(context)
    }

    @After
    fun reset() {
        SecureKeystore.clearAll(context)
    }

    @Test
    fun ratchetEncryptDecrypt() {
        val aliceRatchets = RatchetsApi(context, bobAddress)
        val bobRatchets = RatchetsApi(context, aliceAddress)
        aliceRatchets.launch()
        bobRatchets.launch()

        val originalMessage = PlaintextMessage(
            type = PlaintextMessageType.UNCOMPRESSED_TEXT,
            bytes = "Hello, World!".toByteArray()
        )

        val result = aliceRatchets.forSending(originalMessage)
        assertNotNull(result)
        val ciphertext = result?.ciphertext
        assertNotNull(ciphertext)
        val outputMessage = bobRatchets.forReceiving(ciphertext!!, result.messageNumber)

        assertEquals(originalMessage, outputMessage)

        val result1 = bobRatchets.forSending(originalMessage)
        assertNotNull(result1)
        val ciphertext1 = result1?.ciphertext
        assertNotNull(ciphertext1)
        assertNotEquals(ciphertext, ciphertext1)

        val outputMessage1 = aliceRatchets.forReceiving(ciphertext1!!, result1.messageNumber)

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
