import android.util.Base64
import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import org.fossify.messages.extensions.incomingHandshakeMessagesUtils
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.outgoingHandshakeUtils
import org.fossify.messages.extensions.securePrefs
import org.fossify.messages.extensions.transportDecodingUtils
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.services.codec.models.ContentMeta
import org.gisa.shout.services.codec.models.ShoutEncodableHandshakeMessage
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
        // TODO: Think about whether we want to overwrite things in storage or guard somehow against repeat writes?

        testUtils.setupAliceAndBobKeysOK(SESSION_ID_ON_ALICES_PHONE, SESSION_ID_ON_BOBS_PHONE)
    }

    // TODO: We should set up guardrails in case we try to pass, let's say, a metadata + handshake message to a raw handshake handler without parsing out and removing the content meta first.

    @Test
    fun encodesAndDecodesInvitation() {
        val alicesInvitationMessage = outgoingHandshakeUtils.buildInvitationMessage(SESSION_ID_ON_ALICES_PHONE)
        val alicesNewInvitationAsBytes = alicesInvitationMessage.toBytes()

        val newInvitationWithContentMeta = ContentMeta.hitchUpToPlainbytes(alicesNewInvitationAsBytes, ShoutSMSCategory.HANDSHAKE)
        val newInvitationAsOutgoingText = Base64.encodeToString(newInvitationWithContentMeta, Base64.NO_WRAP)

        val invitationContentMeta = ContentMeta.decodeAtStartOfBody(newInvitationWithContentMeta)
        Assert.assertTrue(invitationContentMeta.category == ShoutSMSCategory.HANDSHAKE)
        Assert.assertTrue(transportDecodingUtils.seemsLikeHandshake(newInvitationAsOutgoingText))

        val bobDecodesInvitation = ShoutEncodableHandshakeMessage.decode(alicesNewInvitationAsBytes)
        Assert.assertTrue(bobDecodesInvitation is ShoutEncodableHandshakeMessage.InvitationToShout)

        val bobAcceptanceMessage = outgoingHandshakeUtils.buildAcceptWithPublicKeyMessage(SESSION_ID_ON_BOBS_PHONE)
        val bobAcceptanceBytes = bobAcceptanceMessage.toBytes()
        val bobAcceptanceWithContentMeta = ContentMeta.hitchUpToPlainbytes(bobAcceptanceBytes, ShoutSMSCategory.HANDSHAKE)
        val bobAcceptanceText = Base64.encodeToString(bobAcceptanceWithContentMeta, Base64.NO_WRAP)

        Assert.assertTrue(transportDecodingUtils.seemsLikeHandshake(bobAcceptanceText))

        val aliceDecodesAcceptance = ShoutEncodableHandshakeMessage.decode(bobAcceptanceBytes)
        Assert.assertTrue(aliceDecodesAcceptance is ShoutEncodableHandshakeMessage.AcceptShoutInvitationAndSharePublicKey)

        val aliceSealsTheDealWithHerOwnPublicKey = outgoingHandshakeUtils.buildReciprocateWithOtherPublicKeyMessage(SESSION_ID_ON_ALICES_PHONE)
        val aliceSealsTheDealBytes = aliceSealsTheDealWithHerOwnPublicKey.toBytes()

        val aliceSealsTheDealWithContentMeta = ContentMeta.hitchUpToPlainbytes(aliceSealsTheDealBytes, ShoutSMSCategory.HANDSHAKE)
        val aliceSealsTheDealWithContentMetaText = Base64.encodeToString(aliceSealsTheDealWithContentMeta, Base64.NO_WRAP)

        Assert.assertTrue(transportDecodingUtils.seemsLikeHandshake(aliceSealsTheDealWithContentMetaText))

        val bobDecodesReciprocatingMessage = ShoutEncodableHandshakeMessage.decode(aliceSealsTheDealBytes)
        Assert.assertTrue(bobDecodesReciprocatingMessage is ShoutEncodableHandshakeMessage.CompleteHandshakeSharingOtherPublicKey)

        // Next assert that we can extract the right keys and perform a handshake.

        val bobsPublicKey = (bobAcceptanceMessage as ShoutEncodableHandshakeMessage.AcceptShoutInvitationAndSharePublicKey).key

        val alicesPublicKey = (aliceSealsTheDealWithHerOwnPublicKey as ShoutEncodableHandshakeMessage.CompleteHandshakeSharingOtherPublicKey).key
        val alicesPrivateKey = prefs.getLongtermPrivatekeyForConvo(SESSION_ID_ON_ALICES_PHONE)

        val info = "encodesAndDecodesInvitation".encodeToByteArray()
        val salt = "".encodeToByteArray()
        val aliceMessageKey = keyAgreementUtils.combineKeysIntoSharedSecret(
            alicesPrivateKey, bobsPublicKey, salt,info,)

        val bobsPrivateKey = prefs.getLongtermPrivatekeyForConvo(SESSION_ID_ON_BOBS_PHONE)
        val bobsMessageKey = keyAgreementUtils.combineKeysIntoSharedSecret(
            bobsPrivateKey, alicesPublicKey, salt,info)

//        val aliceKeyEncoded = aliceMessageKey!!.encoded
//        val bobKeyEncoded = bobsMessageKey!!.encoded
//
//
//        Assert.assertTrue(aliceKeyEncoded.contentEquals(bobKeyEncoded))
        Assert.assertArrayEquals(aliceMessageKey, bobsMessageKey)
    }



}
