import android.content.Context
import android.util.Base64
import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import org.fossify.messages.extensions.encryptionUtils
import org.gisa.shout.models.ShoutTransportMeta
import org.gisa.shout.utils.codec.SHOUT_PREFIX_BYTES_LENGTH
import org.gisa.shout.utils.codec.TransportEncodingUtils
import org.gisa.shout.utils.encryption.EncryptionUtils
import org.junit.Assert
import org.junit.Before
import org.junit.Test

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
        val messageId = 5

        val simpleMessage1 = "Hello, I'm Joe Pera."
        val simpleMessage2 = "I'd like to talk with you about geology."

        val payload = simpleMessage1.toByteArray() + simpleMessage2.toByteArray()

        val encrypted = encryptionUtils.encryptWithDisposableCipher(payload)
        val chunks = transportEncodingUtils.breakEncryptedBytesIntoChunks(encrypted)
        val annotated = transportEncodingUtils.annotateChunkedContentWithTransportMeta(chunks, messageId)

        val lengthening = annotated[0].size - chunks[0].size
        Assert.assertTrue(lengthening == SHOUT_PREFIX_BYTES_LENGTH)

        val sendableText = Base64.encodeToString(annotated[0], Base64.NO_WRAP)

        val receivedBytes = Base64.decode(sendableText, Base64.NO_WRAP)
        Assert.assertTrue(receivedBytes.contentToString() == annotated[0].contentToString())

        val transportBytes = receivedBytes.take(SHOUT_PREFIX_BYTES_LENGTH).toByteArray()
        val transportMeta = ShoutTransportMeta.fromBytes(transportBytes)

        Assert.assertNotNull(transportMeta)

//
//        val shoutMeta1 = ShoutTransportMeta.decodedFromBody(sendableTexts[0])
//        val shoutMeta2 = ShoutTransportMeta.decodedFromBody(sendableTexts[1])
//
//        Assert.assertNotNull(shoutMeta1)
//        Assert.assertNotNull(shoutMeta2)
    }
}
