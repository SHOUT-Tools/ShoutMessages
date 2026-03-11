package org.gisa.shout.services.content.handlers

import android.content.Context
import android.util.Base64
import android.util.Base64.NO_WRAP
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.notificationUtils
import org.fossify.messages.extensions.phoneNumberUtils
import org.fossify.messages.extensions.securePrefs
import org.fossify.messages.extensions.shoutSessionsDb
import org.fossify.messages.helpers.refreshMessages
import org.fossify.messages.models.shout.ThreadId
import org.gisa.shout.Constants
import org.gisa.shout.extensions.bytesToDecimal
import org.gisa.shout.handshake.HandshakeUIEvent
import org.gisa.shout.handshake.OOBImpl
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.services.codec.models.ContentMeta
import org.gisa.shout.services.codec.models.ShoutEncodableHandshakeMessage
import org.greenrobot.eventbus.EventBus
import org.operatorfoundation.madh.Curve25519PublicKey
import java.util.UUID


enum class ShoutHandshakeCode(val byteValue: Byte) {
    INVITE_TO_SHOUT(0x49),                          // "I", decimal 73
    ACCEPT_INVITATION_AND_OFFER_PUBLIC_KEY(0x41),   // "A", decimal 65
    RECIPROCATE_WITH_PUBLIC_KEY(0x52)               // "R", decimal 82
}


// TODO: Resync, retry


class IncomingHandshakeMessagesUtils(val context: Context): IShoutDecryptHandler {

    val handshakeKeyUtils = context.keyAgreementUtils
    val notificationUtils = context.notificationUtils
    val shoutSessionsDb = context.shoutSessionsDb
    val securePrefs = context.securePrefs
    val phoneNumberUtils = context.phoneNumberUtils
    val coroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob()) // Per https://stackoverflow.com/questions/68164790/how-to-get-coroutine-scope-in-lower-level-manager-class

    private val sessionsDb = context.shoutSessionsDb

    val isPrototypeMode = Constants.PROTOTYPE_MODE

    // Starting point for incoming handshake messages
    // The sessionID is optional only if it is an initial invitation message
    suspend fun handleMessageBody(body: String, sessionId: ShoutSessionId?, phoneNumber: String, threadId: ThreadId) {
        val bytes = Base64.decode(body, NO_WRAP)

        val handshakePayload = ContentMeta.unhitchFromPlainbytes(bytes)
        val message = ShoutEncodableHandshakeMessage.decode(handshakePayload)
        var shoutSession: ShoutSession? = null

        if (message !is ShoutEncodableHandshakeMessage.InvitationToShout) {
            if (sessionId == null) { throw Error("Couldn't find the session ID needed to handle a handshake message") }
            shoutSession = ShoutSession.attemptToFindExistingShoutSession(threadId, phoneNumber, context)
        }

        Log.d("SHOUT", "Received incoming handshake event: $message")

        when (message) {
            is ShoutEncodableHandshakeMessage.InvitationToShout ->  handleIncomingInvitation(message, shoutSession, phoneNumber, threadId)
            is ShoutEncodableHandshakeMessage.AcceptShoutInvitationAndSharePublicKey -> handleAcceptanceFromOtherEnd(message, shoutSession!!, phoneNumber)
            is ShoutEncodableHandshakeMessage.CompleteHandshakeSharingOtherPublicKey -> handleCompletionOfHandshake(message, shoutSession!!, phoneNumber)
            null -> throw Exception("Could not categorize incoming encoded handshake step")
        }
    }

    /**********************************************************************************
    // Begin: Handlers for different kinds of handshake strings that have just come in
    ***********************************************************************************/


    // They have sent us a hash of their public key that we will use later to authenticate the whole public key.
    private fun handleIncomingInvitation(message: ShoutEncodableHandshakeMessage.InvitationToShout, session: ShoutSession?, phoneNumber: String, threadId: ThreadId) {
        val standardizedPhoneNumber = phoneNumberUtils.standardizeE164PhoneNumber(phoneNumber)

        coroutineScope.launch {
            val newSessionId = ShoutSession.establishWithContact(context, false, standardizedPhoneNumber, threadId = threadId)
            require(newSessionId != null) { "We tried to create a shout session with $phoneNumber but no session ID came back" }

            refreshMessages()
            notifyInvitee(message, phoneNumber, newSessionId)
        }
    }


    /**
     * Handle the event in which a public key comes in
     */

    // For inviter: They have sent us their public key and their session ID.
    private suspend fun handleAcceptanceFromOtherEnd(message: ShoutEncodableHandshakeMessage.AcceptShoutInvitationAndSharePublicKey, shoutSession: ShoutSession, phoneNumber: String) {
        if (shoutSession.localUserIsInviter) {
            stashRemoteKeyAndAgreeOnSecret(message.key, message.sessionId, shoutSession!!)
            updateSessionWithPublicKeyCameIn(shoutSession)
            postPublicKeyCameIn()

        } else {
            throw Exception("The handshake is out of order. The Shout Relationship was not in a valid handshake state when the first public key came in.")
        }
    }

    // For invitee: They have sent us their public key
    private suspend fun handleCompletionOfHandshake(message: ShoutEncodableHandshakeMessage.CompleteHandshakeSharingOtherPublicKey, shoutSession: ShoutSession, phoneNumber: String) {
        if (!shoutSession.localUserIsInviter) {
            val localPublicKey = securePrefs.getLongtermLocalPublicKeyForConvo(shoutSession.id!!)
            val salt = "SHOUT v1.5".encodeToByteArray() + localPublicKey.bytes + message.key.bytes
            stashReciprocalKeyAndAgreeOnSecret(message.key, shoutSession.id!!, salt)
            updateSessionWithPublicKeyCameIn(shoutSession)
            postPublicKeyCameIn()
        } else {
            throw Exception("The handshake is out of order. A reciprocating public key message came in, but we as the inviters are supposed to be the ones sending that.")
        }
    }

    private suspend fun updateSessionWithPublicKeyCameIn(shoutSession: ShoutSession) {
        shoutSessionsDb.insertOrUpdate(
            shoutSession.copy(
                remoteUserHasSentPublicKey = true
            )
        )
    }


    // TODO: Think about how to handle situations where there is already a handshake in progress.

    private fun notifyUserOfInvitation(message: ShoutEncodableHandshakeMessage.InvitationToShout, phoneNumber: String, sessionId: ShoutSessionId) {
        print("Notifying user of invitation to Shout")
        notificationUtils.notifyUserOfInvitationToShout(
            message,
            phoneNumber,
            sessionId
        )

    }

    // Begin: Inform UI of updates

    private fun postInviteCameIn() {
        // TODO: Handle situation where you are already in some other handshake
        val newEvent = HandshakeUIEvent.InvitationCameIn()
        EventBus.getDefault().post(newEvent)
    }

    private fun postPublicKeyCameIn() {
        val newEvent = HandshakeUIEvent.PublicKeyCameIn()
        postToEventBus(newEvent)
    }

    private fun postToEventBus(event: HandshakeUIEvent) {
        EventBus.getDefault().post(event)
    }


    // Begin: Notifications


    // TODO: Potentially take the user there automatically if they are not already in a handshake
    private fun notifyInvitee(message: ShoutEncodableHandshakeMessage.InvitationToShout, phoneNumber: String, sessionId: ShoutSessionId) {
        notifyUserOfInvitation(message, phoneNumber, sessionId) // with notification action for entering handshake activity

    // TODO: And also, likewise, show in the main activity UI that this contact on our list is now trying to start Shout?
    }


    // Begin: Bookkeeping of keys

    // TODO: Stash both session UUIDS.

    private fun stashRemoteKeyAndAgreeOnSecret(key: Curve25519PublicKey, incomingSessionUUID: UUID, shoutSession: ShoutSession) {
        val sessionId = shoutSession.id
        require(sessionId != null) { "Missing session ID while trying to stash remote key"}

        securePrefs.putLongtermRemotePublicKeyForConvo(key, sessionId)

        val localPublicKey = securePrefs.getLongtermLocalPublicKeyForConvo(sessionId)
        val salt = "SHOUT v1.5".encodeToByteArray() + localPublicKey.bytes + key.bytes
        combineRemoteAndLocalKeysIntoSharedSecret(key, sessionId, salt)
    }

    // TODO: DRY from above function, since these are both identical public key + UUID messages
    private fun stashReciprocalKeyAndAgreeOnSecret(
        remotePublicKey: Curve25519PublicKey,
        sessionId: ShoutSessionId,
        salt: ByteArray
    ) {
        securePrefs.putLongtermRemotePublicKeyForConvo(remotePublicKey, sessionId)
        combineRemoteAndLocalKeysIntoSharedSecret(remotePublicKey, sessionId, salt)
    }

    private fun combineRemoteAndLocalKeysIntoSharedSecret(
        remotePublicKey: Curve25519PublicKey,
        shoutSessionId: ShoutSessionId,
        salt: ByteArray,
    ) {
        val localPrivateKey = securePrefs.getLongtermPrivateKeyForConvo(shoutSessionId)
        val messageKey = handshakeKeyUtils.combineKeysIntoSharedSecret(
            localPrivateKey, remotePublicKey, salt, Constants.COMBINE_LOCAL_AND_REMOTE_KEYS_INFO)
        if (messageKey == null) {
            throw Error("Trouble combining keys into shared secret")
        } else {
            securePrefs.putLatestMessageKey(messageKey, shoutSessionId)
        }
    }

    // Begin: Edge cases

    private fun returnToExistingHandshakeUI(message: ShoutEncodableHandshakeMessage, session: ShoutSession, phoneNumber: String) {
        TODO("Return to existing handshake")
    }


    private fun handleRedundantHandshake(message: ShoutEncodableHandshakeMessage.InvitationToShout, session: ShoutSession, phoneNumber: String) {
        print("Warning: We received an invite to start a Shout relationship, but we already had one. It might be a repeat.")
        if (session.localUserIsInviter) {
            print("Warning: We initiated a handshake but now the other party is trying to initiate.")
            // TODO: Work out situation with both parties trying to be Alice. Do we defer to the other user?
            return
        }
        returnToExistingHandshakeUI(message, session, phoneNumber)
    }

    // Begin verification code

    fun getVerificationCode(sessionId: ShoutSessionId, isInviter: Boolean): String {
        val dummySessionId = "0".encodeToByteArray()        // TODO: Real session IDs coming soon
        val localPublicKey = securePrefs.getLongtermLocalPublicKeyForConvo(sessionId)
        val remotePublicKey = securePrefs.getLongtermRemotePublicKeyForConvo(sessionId)

        val calculation = OOBImpl.getOobCalculation(
            context = context,
            isInviter = isInviter,
            bobSessionId = dummySessionId,
            longTermIdentificationPublicKey = localPublicKey,
            incomingLongTermIdentificationPublicKey = remotePublicKey
        )

        return OOBImpl.getEmojis(calculation)
    }




}
