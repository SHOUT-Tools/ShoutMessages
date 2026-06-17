import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import org.gisa.shout.models.ShoutOngoingStatus
import org.gisa.shout.models.ShoutTransportMeta
import org.gisa.shout.utils.codec.TransportEncodingUtils
import org.gisa.shout.utils.encryption.EncryptionUtils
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
    }

    @Test
    fun codecBytesConsistentlyEncodeAndDecode() {
        val messageId = 5

        val simpleMessage1 = "Hello, I'm Joe Pera."
        val simpleMessage2 = "I'd like to talk to you about geology."

        val payload = (simpleMessage1 + simpleMessage2).toByteArray()

        val encrypted = encryptionUtils.encryptWithDisposableCipher(payload)
        val chunks = transportEncodingUtils.breakEncryptedBytesIntoChunks(encrypted)

        val testTransportMeta1 = ShoutTransportMeta(
            ShoutOngoingStatus.MESSAGE_CONTINUES,
            parentMessageId = messageId,
            segmentIndex = 0
        )

        val testTransportMeta2 = ShoutTransportMeta(
            ongoingStatus = ShoutOngoingStatus.MESSAGE_CONCLUDES,
            parentMessageId = messageId,
            segmentIndex = 1
        )

        val annotated = transportEncodingUtils.annotateChunkedContentWithTransportMeta(chunks, messageId)

        assert(annotated.size == 2)

        val shoutMeta1 = ShoutTransportMeta.decodedFromBody(annotated[0])
        val shoutMeta2 = ShoutTransportMeta.decodedFromBody(annotated[1])

        assert(testTransportMeta1 == shoutMeta1)
        assert(testTransportMeta2 == shoutMeta2)

        assert(!shoutMeta1!!.isResend)
        assert(shoutMeta1!!.segmentIndex == 0)
        assert(shoutMeta2!!.segmentIndex == 1)
    }
}
