import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.every
import io.mockk.mockk
import org.fossify.messages.extensions.decodingUtils
import org.fossify.messages.models.Message
import org.fossify.messages.receivers.SmsReceiver
import org.gisa.shout.services.codec.DecodingUtils
import org.junit.Test
import org.junit.runner.RunWith



@RunWith(AndroidJUnit4::class)
class DecodingTests {
    lateinit var context: Context
    lateinit var decodingUtils: DecodingUtils

    @Test
    fun decodesShoutTextMessage() {
        context = getInstrumentation().targetContext
        decodingUtils = context.decodingUtils

        val mockMessage = mockk<Message>()
        every { mockMessage.body } returns "test"

        // TODO: Set it up so that it responds with the appropriate Shout content.
        decodingUtils.decode(mockMessage, 0L)
    }

}

