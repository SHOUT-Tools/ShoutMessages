import android.content.Context
import android.util.Base64
import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import org.fossify.messages.extensions.encryptionUtils
import org.gisa.shout.models.ShoutOngoingStatus
import org.gisa.shout.models.ShoutTransportMeta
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
        val simpleMessage2 = "I'd like to talk to you about geology."

        val payload = (simpleMessage1 + simpleMessage2).toByteArray()

        val encrypted = encryptionUtils.encryptWithDisposableCipher(payload)
        val chunks = transportEncodingUtils.breakEncryptedBytesIntoChunks(encrypted)
        val annotated = transportEncodingUtils.annotateChunkedContentWithTransportMeta(chunks, messageId)

        assert(annotated.size == 2)

        val sendableTexts = annotated.map {
            Base64.encodeToString(it, Base64.NO_WRAP)
        }

        val shoutMeta1 = ShoutTransportMeta.decodedFromBody(sendableTexts[0])
        val shoutMeta2 = ShoutTransportMeta.decodedFromBody(sendableTexts[1])

        Assert.assertNotNull(shoutMeta1)
        Assert.assertNotNull(shoutMeta2)
    }
}
