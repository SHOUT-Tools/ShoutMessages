import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import org.fossify.messages.extensions.incomingHandshakeMessagesUtils
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.outgoingHandshakeUtils
import org.fossify.messages.extensions.securePrefs
import org.gisa.shout.models.ShoutSessionId
import org.junit.Assert
import org.junit.Test

class InvitationTests {

    val context = getInstrumentation().targetContext

    val incomingHandshakeMessagesUtils = context.incomingHandshakeMessagesUtils
    val outgoingHandshakeUtils = context.outgoingHandshakeUtils
    val keyAgreementUtils = context.keyAgreementUtils
    val prefs = context.securePrefs

    val SESSION_ID_ON_ALICES_PHONE: ShoutSessionId = 9999L

    val SESSION_ID_ON_BOBS_PHONE: ShoutSessionId = 10000

    @Test
    fun encodesInvitation() {
        val newInvitationMessage = outgoingHandshakeUtils.buildInvitationMessage(SESSION_ID_ON_ALICES_PHONE)
        val newInvitationMessageEncoded = newInvitationMessage.encode()
        Assert.assertNotNull(newInvitationMessageEncoded)
    }

    fun decodesInvitation() {

    }

    fun parsesSMSinvitation() {

    }
}
