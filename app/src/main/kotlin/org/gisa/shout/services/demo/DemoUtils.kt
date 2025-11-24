package org.gisa.shout.services.demo

import android.content.Context
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.securePrefs
import org.gisa.shout.services.codec.ThreadId
import org.gisa.shout.services.content.handlers.ShoutHandshakeEvent
import org.gisa.shout.services.content.handlers.handshakeBus
import org.gisa.shout.services.session.ShoutHandshakeMessage
import java.security.PublicKey
import java.util.UUID
import javax.crypto.interfaces.PBEKey

class DemoUtils(context: Context) {

    val keyAgreementUtils = context.keyAgreementUtils
    val prefs = context.securePrefs

    fun pretendWeFinishShakingHands(threadId: ThreadId) {
        val bobKeyPair = keyAgreementUtils.issuePublicAndPrivateKeysForHandshake() ?: throw Exception("Could not issue key pair for demo.")

        val bobPublicKey = bobKeyPair.public
        val bobPrivateKey = bobKeyPair.private

        val alicePublicKey = prefs.getLongtermPublicKeyForConvo(threadId)
        val alicePrivateKey = prefs.getLongtermPrivatekeyForConvo(threadId)

        val bobMessageKey = keyAgreementUtils.combineKeysIntoSharedSecret(bobPrivateKey, alicePublicKey) as PBEKey

        val aliceMessageKey = keyAgreementUtils.combineKeysIntoSharedSecret(alicePrivateKey, bobPublicKey) as PBEKey
        prefs.putLatestMessageKey(aliceMessageKey, threadId)

        assert(aliceMessageKey.password.contentEquals(bobMessageKey.password))

        print("Demo message key $aliceMessageKey.password")

        val mockResponseEvent = getMockResponseEvent(threadId)

        handshakeBus.post(mockResponseEvent)

        // The handshake activity will then respond to this event it subscribes to.

        // TODO: How do we then make the message key available to the incoming message?
        // Do we just make sure incoming messages all use Alice's key? I think so.

        // We can also keep the message key static.

        // How do we send messages from the command line? We could print to the log and then encrypt from that.
    }

    private fun getMockResponseEvent(threadId: ThreadId): ShoutHandshakeEvent.IncomingHandshakeEvent {
        val mockShoutMessage = ShoutHandshakeMessage.AcceptInvitationAndSharePublicKey(
            getNewBobMockPublicKey(),
            getNewBobMockSessionId()
        )

        val mockResponseEvent = ShoutHandshakeEvent.IncomingHandshakeEvent(
            mockShoutMessage,
            threadId = threadId
        )
        return mockResponseEvent
    }

    private fun getNewBobMockPublicKey(): PublicKey {
        val newPublicKey = keyAgreementUtils.issuePublicAndPrivateKeysForHandshake()?.public
        if (newPublicKey != null) {
            return newPublicKey
        }
        else {
            throw Error("Could not generate new mock public key for Bob for the demo")
        }
    }

    private fun getNewBobMockSessionId(): UUID {
        return UUID.randomUUID()
    }

}
