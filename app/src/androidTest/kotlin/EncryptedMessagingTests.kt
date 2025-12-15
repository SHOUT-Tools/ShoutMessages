import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import org.fossify.messages.extensions.securePrefs
import org.fossify.messages.extensions.shoutSessionsDb
import org.gisa.shout.services.codec.TransportDecodingUtils
import org.gisa.shout.services.codec.TransportEncodingUtils
import org.gisa.shout.services.content.handlers.ShoutSMSCategory
import org.junit.After
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import setup.TestUtils



class EncryptedMessagingTests {
    val context = getInstrumentation().targetContext
    val transportEncodingUtils = TransportEncodingUtils(context)
    val transportDecodingUtils = TransportDecodingUtils(context)
    val testUtils = TestUtils(context)
    val prefs = context.securePrefs
    val relationshipsDb = context.shoutSessionsDb

    val aliceSessionId = 9999.toLong()
    val bobSessionId = 10000.toLong()

    @Before
    fun setupMockShoutRelationship() {
        testUtils.setupAliceAndBobKeysOK(aliceSessionId, bobSessionId)
    }

    @Test
    fun sendEncryptedMessage() {
        Assert.assertEquals(testUtils.aliceMessageKeyPassword, testUtils.bobMessageKeyPassword)

        val simpleTextAliceIsSending = "Hello. I'm Joe Pera."

        val readyToSend = transportEncodingUtils.encodeAndEncrypt(simpleTextAliceIsSending, ShoutSMSCategory.CONTENT_UNCOMPRESSED, aliceSessionId)

        // Meanwhile on Bob's phone...

        // TODO: Grab meta.

        val payload = readyToSend[0].drop(6)        // Shaves off transport meta, hopefully

        val decoded = transportDecodingUtils.decryptReassembledString(payload, bobSessionId)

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
