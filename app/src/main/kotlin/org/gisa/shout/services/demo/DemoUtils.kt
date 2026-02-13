//package org.gisa.shout.services.demo
//
//import android.content.Context
//import android.util.Log
//import org.fossify.messages.extensions.keyAgreementUtils
//import org.fossify.messages.extensions.securePrefs
//import org.gisa.shout.models.ShoutSession
//import org.gisa.shout.services.content.handlers.HandshakeBus
//import org.gisa.shout.services.content.handlers.ShoutHandshakeEvent
//import org.gisa.shout.services.session.ShoutHandshakeMessage
//import java.security.PublicKey
//import java.util.UUID
//import java.util.concurrent.TimeUnit
//import javax.crypto.interfaces.PBEKey
//import kotlinx.coroutines.*
//import org.fossify.messages.extensions.shoutSessionsDb
//import org.fossify.messages.models.shout.ThreadId
//import org.gisa.shout.Constants
//import org.gisa.shout.UtilMisc
//import org.gisa.shout.models.ShoutSessionId
//
//
//class DemoUtils(context: Context) {
//
//    val keyAgreementUtils = context.keyAgreementUtils
//    val prefs = context.securePrefs
//    val relationshipsDb = context.shoutSessionsDb
//
//    fun pretendWeFinishShakingHands(threadId: ThreadId) {
//        Log.d("EVENTBUS_DEBUG", "pretendWeFinishShakingHands called. Preparing to post.")
//
//        val bobKeyPair = keyAgreementUtils.issuePublicAndPrivateKeysForHandshake() ?: throw Exception("Could not issue key pair for demo.")
//
//        val bobPublicKey = bobKeyPair.public
//        val bobPrivateKey = bobKeyPair.private
//
//        val alicePublicKey = prefs.getLongtermPublicKeyForConvo(threadId)
//        val alicePrivateKey = prefs.getLongtermPrivatekeyForConvo(threadId)
//
//        val newMessage1 = ShoutHandshakeMessage.DemoMockProgress("Completing handshake...")
//        val newEvent1 = ShoutHandshakeEvent.IncomingHandshakeEvent(newMessage1, threadId, phoneNumber)
//
//        TimeUnit.SECONDS.sleep(3)
//
//        HandshakeBus.bus.post(newEvent1)
//
//        val bobMessageKey = keyAgreementUtils.combineKeysIntoSharedSecret(bobPrivateKey, alicePublicKey) as PBEKey
//        val aliceMessageKey = keyAgreementUtils.combineKeysIntoSharedSecret(alicePrivateKey, bobPublicKey) as PBEKey
//
//        prefs.putLatestMessageKey(aliceMessageKey, threadId)
//
//        assert(aliceMessageKey.password.contentEquals(bobMessageKey.password))
//
//        print("Demo message key $aliceMessageKey.password")
//
//        val mockResponseEvent = getMockOtherPartyRespondsEvent(threadId)
//
//        TimeUnit.SECONDS.sleep(3)
//
//        HandshakeBus.bus.post(mockResponseEvent)
//    }
//
//    private fun getMockOtherPartyRespondsEvent(sessionId: ShoutSessionId): ShoutHandshakeEvent.IncomingHandshakeEvent {
//        val mockShoutMessage = ShoutHandshakeMessage.AcceptInvitationAndSharePublicKey(
//            getNewBobMockPublicKey(),
//            getNewBobMockSessionId()
//        )
//
//        val mockResponseEvent = ShoutHandshakeEvent.IncomingHandshakeEvent(
//            mockShoutMessage,
//             sessionId
//        )
//        return mockResponseEvent
//    }
//
//    private fun getNewBobMockPublicKey(): PublicKey {
//        val newPublicKey = keyAgreementUtils.issuePublicAndPrivateKeysForHandshake()?.public
//        if (newPublicKey != null) {
//            return newPublicKey
//        }
//        else {
//            throw Error("Could not generate new mock public key for Bob for the demo")
//        }
//    }
//
//    private fun getNewBobMockSessionId(): UUID {
//        return UUID.randomUUID()
//    }
//
//    // Normally we would do this during a key-exchange handshake, but for the protoype we do it when an unfamiliar sender gets in touch
//
//    suspend fun setupPrototypeSession(phoneNumber: String, threadId: ThreadId? = null): ShoutSessionId {
//        val anyExistingRelationship = relationshipsDb.getShoutSessionWithPhoneNumber(phoneNumber)
//        if (anyExistingRelationship != null) {
//            Log.d("SHOUT", "We already have a Shout Relationship in place.")
//        }
//
//        val staticKeySession = ShoutSession(
//            id = null,
//            threadId = threadId,
//            createdAt = UtilMisc.timestamp().toInt(),
//            localUserIsInviter = true,                          // Only really matters in a handshake
//            invitationHash = null,
//            localSessionUuid = null,
//            remoteSessionUuid = null,
//            phoneNumber = phoneNumber,
//            messageNumber = 0,
//        )
//
//        val insertedSession = relationshipsDb.insertOrUpdate(staticKeySession)
//        return insertedSession
//    }
//
//}
