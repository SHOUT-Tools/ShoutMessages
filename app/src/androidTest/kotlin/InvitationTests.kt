import android.util.Base64
import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import org.fossify.messages.extensions.incomingHandshakeMessagesUtils
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.outgoingHandshakeUtils
import org.fossify.messages.extensions.securePrefs
import org.fossify.messages.extensions.transportDecodingUtils
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.services.codec.models.ContentMeta
import org.gisa.shout.services.content.handlers.ShoutSMSCategory
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import setup.TestUtils

class InvitationTests {

    val context = getInstrumentation().targetContext

    val incomingHandshakeMessagesUtils = context.incomingHandshakeMessagesUtils
    val outgoingHandshakeUtils = context.outgoingHandshakeUtils
    val transportDecodingUtils = context.transportDecodingUtils

    val keyAgreementUtils = context.keyAgreementUtils
    val testUtils = TestUtils(context)

    val prefs = context.securePrefs

    val SESSION_ID_ON_ALICES_PHONE: ShoutSessionId = 9999L

    val SESSION_ID_ON_BOBS_PHONE: ShoutSessionId = 10000L

    @Before
    fun setupMockKeys() {
        testUtils.setupAliceAndBobKeysOK(SESSION_ID_ON_ALICES_PHONE, SESSION_ID_ON_BOBS_PHONE)
    }

    // TODO: We should set up guardrails in case we try to pass, let's say, a metadata + handshake message to a raw handshake handler without parsing out and removing the content meta first.

    @Test
    fun encodesAndDecodesInvitation() {
        val newInvitationMessage = outgoingHandshakeUtils.buildInvitationMessage(SESSION_ID_ON_ALICES_PHONE)
        val newInvitationAsBytes = newInvitationMessage.encode()
        Assert.assertNotNull(newInvitationAsBytes)

        val newInvitationAsBase64 = Base64.encodeToString(newInvitationAsBytes, Base64.NO_WRAP)


        val bobParsesInvitation = incomingHandshakeMessagesUtils.handleMessageBody(newInvitationAsBase64, SESSION_ID_ON_BOBS_PHONE)


    }



}
