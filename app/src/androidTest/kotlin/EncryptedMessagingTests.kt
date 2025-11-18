import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import org.fossify.messages.extensions.securePrefs
import org.fossify.messages.extensions.shoutRelationshipsDB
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
    val relationshipsDb = context.shoutRelationshipsDB

    val aliceThreadId = 9999.toLong()
    val bobThreadId = 10000.toLong()

    @Before
    fun setupMockShoutRelationship() {
        testUtils.setupAliceAndBobKeysOK(aliceThreadId, bobThreadId)
    }

    @Test
    fun sendEncryptedMessage() {
        Assert.assertEquals(testUtils.aliceMessageKeyPassword, testUtils.bobMessageKeyPassword)

        val simpleTextAliceIsSending = "Hello. I'm Joe Pera."

        val readyToSend = transportEncodingUtils.encodeAndEncrypt(simpleTextAliceIsSending, ShoutSMSCategory.CONTENT_UNCOMPRESSED, aliceThreadId)

        // Meanwhile on Bob's phone...

        // TODO: Grab meta.

        val payload = readyToSend[0].drop(6)        // Shaves off transport meta, hopefully

        val decoded = transportDecodingUtils.decodeReassembledString(payload, bobThreadId)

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
        relationshipsDb.deleteShoutRelationshipByThreadId(aliceThreadId)
        relationshipsDb.deleteShoutRelationshipByThreadId(bobThreadId)
    }
}
