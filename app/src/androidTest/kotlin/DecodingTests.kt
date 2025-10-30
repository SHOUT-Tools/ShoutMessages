//import android.content.Context
//import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
//import androidx.test.ext.junit.runners.AndroidJUnit4
//import org.fossify.messages.extensions.decodingUtils
//import org.fossify.messages.extensions.encodingUtils
//import org.fossify.messages.models.Message
//import org.gisa.shout.services.codec.DecodingUtils
//import org.gisa.shout.services.codec.EncodingUtils
//import org.gisa.shout.services.codec.ShoutMediaType
//import org.gisa.shout.services.codec.ThreadId
//import org.junit.Before
//import org.junit.Test
//import org.junit.runner.RunWith
//
//// TODO: And MAC?
//
//
//@RunWith(AndroidJUnit4::class)
//class DecodingTests {
//    lateinit var context: Context
//    lateinit var testUtils: Handshake1_5Tests
//    lateinit var decodingUtils: DecodingUtils
//    lateinit var encodingUtils: EncodingUtils
//
//    // TODO: Have this test use Shout encoding to encode a message and then decode it.
//    // TODO: Make sure there is a Shout Relationship set up along with Alice and Bob keypairs
//
//    @Before
//    fun initialize() {
//        testUtils.setupAliceAndBobKeys()
//    }
//
//    @Test
//    fun decodesSingleShoutTextMessage() {
//        context = getInstrumentation().targetContext
//        decodingUtils = context.decodingUtils
//        encodingUtils = context.encodingUtils
//
//        val mockMessage = Message(
//            id = TODO(),
//            body = TODO(),
//            type = TODO(),
//            status = TODO(),
//            participants = TODO(),
//            date = TODO(),
//            read = TODO(),
//            threadId = TODO(),
//            isMMS = TODO(),
//            attachment = TODO(),
//            senderPhoneNumber = TODO(),
//            senderName = TODO(),
//            senderPhotoUri = TODO(),
//            subscriptionId = TODO(),
//            isScheduled = TODO()
//        )
//
//        val TEST_MESSAGE = "Hi, I'm Joe Pera."
//
//        val THREAD_ID_ON_ALICES_PHONE: ThreadId = 9999
//        val THREAD_ID_ON_BOBS_PHONE: ThreadId = 10000
//
//        val encoded = encodingUtils.encode(TEST_MESSAGE, ShoutMediaType.TEXT_UNCOMPRESSED, THREAD_ID_ON_BOBS_PHONE)
//        every { mockMessage.body } returns encoded[0]
//
//        // TODO: Set it up so that it responds with the appropriate Shout content.
//        decodingUtils.decode(mockMessage, THREAD_ID_ON_ALICES_PHONE)
//    }
//
//}
