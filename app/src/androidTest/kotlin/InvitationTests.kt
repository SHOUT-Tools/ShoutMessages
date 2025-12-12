import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import org.fossify.messages.extensions.incomingHandshakeMessagesUtils
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.outgoingHandshakeUtils
import org.fossify.messages.extensions.securePrefs
import org.gisa.shout.services.codec.ThreadId
import org.junit.Test

class InvitationTests {

    val context = getInstrumentation().targetContext

    val incomingHandshakeMessagesUtils = context.incomingHandshakeMessagesUtils
    val outgoingHandshakeUtils = context.outgoingHandshakeUtils
    val keyAgreementUtils = context.keyAgreementUtils
    val prefs = context.securePrefs

    val THREAD_ID_ON_ALICES_PHONE: ThreadId = 9999
    val THREAD_ID_ON_BOBS_PHONE: ThreadId = 10000

    @Test
    fun encodesInvitation() {

    }
}
