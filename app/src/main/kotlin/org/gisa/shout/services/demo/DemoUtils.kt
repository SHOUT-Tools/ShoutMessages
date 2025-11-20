package org.gisa.shout.services.demo

import android.content.Context
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.securePrefs
import org.gisa.shout.services.codec.ThreadId
import org.gisa.shout.services.content.handlers.handshakeBus
import javax.crypto.interfaces.PBEKey

class DemoUtils(context: Context) {

    val keyAgreementUtils = context.keyAgreementUtils
    val prefs = context.securePrefs

    fun pretendWeFinishShakingHands(threadId: ThreadId) {
        val bobKeyPair = keyAgreementUtils.issuePublicAndPrivateKeysForHandshake()
        val bobPublicKey = bobKeyPair!!.public

        val alicePublicKey = prefs.getLongtermPublicKeyForConvo(threadId)
        val alicePrivateKey = prefs.getLongtermPrivatekeyForConvo(threadId)

        val bobMessageKey = keyAgreementUtils.combineKeysIntoSharedSecret(alicePrivateKey, alicePublicKey) as PBEKey

        val aliceMessageKey = keyAgreementUtils.combineKeysIntoSharedSecret(alicePrivateKey, bobPublicKey) as PBEKey
        prefs.putLatestMessageKey(aliceMessageKey, threadId)

        assert(aliceMessageKey == bobMessageKey)

        print("Demo message key $aliceMessageKey")

        val mockResponseEvent =
        handshakeBus.post(event)

        // TODO: How do we then make the message key available to the incoming message?
        // Do we just make sure incoming messages all use Alice's key? I think so.

        // We can also keep the message key static.

        // How do we send messages from the command line? We could print to the log and then encrypt from that.
    }

}
