import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import org.gisa.shout.services.codec.TransportEncodingUtils
import org.gisa.shout.services.content.handlers.ShoutSMSCategory
import org.junit.Before
import org.junit.Test

class TransportEncodingTests {
    private lateinit var context: Context
    private lateinit var transportEncodingUtils: TransportEncodingUtils


    @Before
    fun setup() {
        context = getInstrumentation().targetContext
        transportEncodingUtils = TransportEncodingUtils(context)
    }

    @Test
    fun encodesMessagePart() {
        val simpleMessage = "Hello, I'm Joe Pera."
        val encoded = transportEncodingUtils.encodeAndEncrypt(
            simpleMessage, ShoutSMSCategory.CONTENT_UNCOMPRESSED, 0)
        val encodableShoutStrings = encoded.first()
        assert(encodableShoutStrings != null)
    }
}
