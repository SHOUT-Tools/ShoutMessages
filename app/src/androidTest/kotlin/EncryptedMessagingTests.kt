import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import org.fossify.messages.extensions.messagesDB
import org.fossify.messages.extensions.securePrefs
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.extensions.shoutsDB
import org.gisa.shout.handshake.Keystore
import org.gisa.shout.services.codec.TransportDecodingUtils
import org.gisa.shout.services.codec.TransportEncodingUtils
import org.gisa.shout.services.content.handlers.ShoutSMSCategory
import org.junit.After
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.operatorfoundation.madh.MADH
import setup.TestUtils



class EncryptedMessagingTests {
    val context = getInstrumentation().targetContext
    val transportEncodingUtils = TransportEncodingUtils(context)
    val transportDecodingUtils = TransportDecodingUtils(context)
    val testUtils = TestUtils(context)
    val prefs = context.securePrefs
    val relationshipsDb = context.sessionsDb


    val aliceAddress = "+237123456789"
    val bobAddress = "+237223456789"
    val aliceSessionId = 9999.toLong()
    val bobSessionId = 10000.toLong()

    @Before
    fun setupMockShoutRelationship() {
        testUtils.setupAliceAndBobKeysOK(aliceSessionId, bobSessionId, aliceAddress, bobAddress)

        val aliceKeyPair = MADH.generateKeypair()
        val bobKeyPair = MADH.generateKeypair()

        Keystore(
            sessionId = aliceSessionId,
            address = bobAddress,
            publicKey = aliceKeyPair.publicKey.bytes,
            privateKey = aliceKeyPair.privateKey.bytes,
            remotePublicKey = bobKeyPair.publicKey.bytes
        ).save(context)

        Keystore(
            sessionId = bobSessionId,
            address = aliceAddress,
            publicKey = bobKeyPair.publicKey.bytes,
            privateKey = bobKeyPair.privateKey.bytes,
            remotePublicKey = aliceKeyPair.publicKey.bytes
        ).save(context)
    }

    @Test
    fun sendEncryptedMessage() {
        Assert.assertEquals(testUtils.aliceMessageKeyPassword, testUtils.bobMessageKeyPassword)

        val simpleTextAliceIsSending = "Hello. I'm Joe Pera."

        val readyToSend = transportEncodingUtils.encodeAndEncrypt(
            simpleTextAliceIsSending,
            ShoutSMSCategory.CONTENT_UNCOMPRESSED,
            bobAddress
        )

        // Meanwhile on Bob's phone...

        // TODO: Grab meta.

//        val payload = readyToSend[0].drop(6)        // Shaves off transport meta, hopefully
        val payload = readyToSend.joinToString("") { it.drop(6) }

        val decoded = transportDecodingUtils.decryptReassembledString(
            payload,
            bobSessionId,
            aliceAddress
        )

        // This test will skip the parts reassembly for now. I am improving the API until this can be done smoothly, in individual steps
        // TODO: Shouldn't we be able to grab length and category from first two? Control character = 20

        val numBytesInContentMetadata = 2
        val minusContentMetadata = decoded.drop(numBytesInContentMetadata)
        val text = String(minusContentMetadata.toByteArray(), Charsets.UTF_8)

        assert(text == simpleTextAliceIsSending)
    }

    @After
    fun teardown() {
        prefs.clear()
        relationshipsDb.deleteShoutSession(aliceSessionId)
        relationshipsDb.deleteShoutSession(bobSessionId)
    }
}
