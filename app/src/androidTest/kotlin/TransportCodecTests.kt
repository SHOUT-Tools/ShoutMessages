import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import org.fossify.messages.models.shout.ShoutOngoingStatus
import org.fossify.messages.models.shout.ShoutTransportMeta
import org.gisa.shout.services.codec.TransportDecodingUtils
import org.gisa.shout.services.codec.TransportEncodingUtils
import org.junit.Before
import org.junit.Test

class TransportCodecTests {
    private lateinit var context: Context
    private lateinit var transportEncodingUtils: TransportEncodingUtils
    private lateinit var transportDecodingUtils: TransportDecodingUtils

    @Before
    fun setup() {
        context = getInstrumentation().targetContext
        transportEncodingUtils = TransportEncodingUtils(context)

        // TODO: Set up message key and Shout relationship.
    }

    @Test
    fun codecBytesConsistentlyEncodeAndDecode() {
        val messageId = 5

        val simpleMessage1 = "Hello, I'm Joe Pera."
        val simpleMessage2 = "I'd like to talk to you about geology."
        val simpleMessages = arrayListOf<String>(simpleMessage1, simpleMessage2)
//        val encoded = transportEncodingUtils.encodeAndEncrypt(
//            simpleMessage, ShoutSMSCategory.CONTENT_UNCOMPRESSED, 0)

        val testTransportMeta1 = ShoutTransportMeta(
            ShoutOngoingStatus.MESSAGE_CONTINUES,
            parentId = messageId,
            segmentIndex = 0
        )

        val testTransportMeta2 = ShoutTransportMeta(
            ongoingStatus = ShoutOngoingStatus.MESSAGE_CONCLUDES,
            parentId = messageId,
            segmentIndex = 1
        )

        val annotated = transportEncodingUtils.annotateTextChunksWithTransportMetadata(simpleMessages, messageId)
        assert(annotated.size == 2)

        val shoutMeta1 = ShoutTransportMeta.fromString(annotated[0])
        val shoutMeta2 = ShoutTransportMeta.fromString(annotated[1])

        assert(testTransportMeta1 == shoutMeta1)
        assert(testTransportMeta2 == shoutMeta2)

        assert(!shoutMeta1!!.concludesMessage())
        assert(shoutMeta2!!.concludesMessage())

        assert(!shoutMeta1.isResend)
        assert(shoutMeta1.segmentIndex == 0)
        assert(shoutMeta2.segmentIndex == 1)
    }
}
