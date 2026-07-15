import android.content.Context
import android.util.Base64
import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import org.fossify.messages.extensions.encryptionUtils
import tools.shout.mobile.models.ShoutOngoingStatus
import tools.shout.mobile.models.ShoutTransportMeta
import tools.shout.mobile.utils.codec.SHOUT_PREFIX_BYTES_LENGTH
import tools.shout.mobile.utils.codec.TransportEncodingUtils
import tools.shout.mobile.utils.encryption.EncryptionUtils
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import tools.shout.mobile.utils.content.handlers.ShoutSMSCategory

class CodecTests
{
    private lateinit var context: Context
    private lateinit var transportEncodingUtils: TransportEncodingUtils
    private lateinit var encryptionUtils: EncryptionUtils

    @Before
    fun setup() {
        context = getInstrumentation().targetContext
        transportEncodingUtils = TransportEncodingUtils(context)
        encryptionUtils = context.encryptionUtils
    }

    @Test
    fun codecBytesConsistentlyEncodeAndDecode() {
        val messageIdentityId = 5

        val simpleMessage1 = "Iron. It makes up most of the Earth's core and is in our blood. It is also the reason we're here, for the most part. In 1844, the Marquette Iron Range was discovered."

        val payload = simpleMessage1.toByteArray()

        val category = ShoutSMSCategory.DATA

        val encrypted = encryptionUtils.encryptWithDisposableCipher(payload)
        val chunks = transportEncodingUtils.breakEncryptedBytesIntoChunks(encrypted)
        val annotated = transportEncodingUtils.annotateChunkedContentWithTransportMeta(chunks, messageIdentityId, category)

        // Testing the initial segment

        val lengthening1 = annotated[0].size - chunks[0].size
        Assert.assertTrue(lengthening1 == SHOUT_PREFIX_BYTES_LENGTH)

        val sendableText1 = Base64.encodeToString(annotated[0], Base64.NO_WRAP)

        val receivedBytes1 = Base64.decode(sendableText1, Base64.NO_WRAP)
        Assert.assertTrue(receivedBytes1.contentToString() == annotated[0].contentToString())

        val transportBytes1 = receivedBytes1.take(SHOUT_PREFIX_BYTES_LENGTH).toByteArray()
        val transportMeta1 = ShoutTransportMeta.fromBytes(transportBytes1)

        Assert.assertNotNull(transportMeta1)
        Assert.assertTrue(transportMeta1!!.messageId == messageIdentityId)

        // Testing the concluding segment

        val sendableText3 = Base64.encodeToString(annotated.last(), Base64.NO_WRAP)

        val receivedBytes3 = Base64.decode(sendableText3, Base64.NO_WRAP)
        Assert.assertTrue(receivedBytes3.contentToString() == annotated[2].contentToString())

        val transportBytes3 = receivedBytes3.take(SHOUT_PREFIX_BYTES_LENGTH).toByteArray()
        val transportMeta3 = ShoutTransportMeta.fromBytes(transportBytes3)

        Assert.assertNotNull(transportMeta3)
        Assert.assertTrue(transportMeta3!!.messageId == messageIdentityId)

        Assert.assertTrue(transportMeta3.ongoingStatus == ShoutOngoingStatus.MESSAGE_CONCLUDES)
    }
}
