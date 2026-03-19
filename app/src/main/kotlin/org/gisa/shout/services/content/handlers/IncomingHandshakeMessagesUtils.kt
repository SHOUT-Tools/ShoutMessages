package org.gisa.shout.services.content.handlers

import android.content.Context
import android.util.Base64
import android.util.Base64.NO_WRAP
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.fossify.commons.extensions.toast
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.notificationUtils
import org.fossify.messages.extensions.phoneNumberUtils
import org.fossify.messages.extensions.securePrefs
import org.fossify.messages.extensions.shoutSessionsDb
import org.fossify.messages.helpers.refreshMessages
import org.fossify.messages.models.shout.ThreadId
import org.gisa.shout.Constants
import org.gisa.shout.handshake.HandshakeEvent
import org.gisa.shout.handshake.OOBImpl
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.services.codec.models.ContentMeta
import org.gisa.shout.services.codec.models.ShoutEncodableHandshakeMessage
import org.greenrobot.eventbus.EventBus
import org.operatorfoundation.madh.Curve25519PublicKey
import java.util.UUID


enum class ShoutHandshakeCode(val byteValue: Byte) {
    INVITE_TO_SHOUT(0x49),                          // "I"
    OFFER_PUBLIC_KEY(0x50)                          // "P"
}


// TODO: Resync, retry


class IncomingHandshakeMessagesUtils(val context: Context): IShoutDecryptHandler {

    val handshakeKeyUtils = context.keyAgreementUtils
    val notificationUtils = context.notificationUtils
    val shoutSessionsDb = context.shoutSessionsDb
    val securePrefs = context.securePrefs
    val phoneNumberUtils = context.phoneNumberUtils
    val coroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob()) // Per https://stackoverflow.com/questions/68164790/how-to-get-coroutine-scope-in-lower-level-manager-class

    // Starting point for incoming handshake messages
    // The sessionID is optional only if it is an initial invitation message
    suspend fun handleMessageBody(body: String, sessionId: ShoutSessionId?, phoneNumber: String, threadId: ThreadId) {
        val bytes = Base64.decode(body, NO_WRAP)

        val handshakePayload = ContentMeta.unhitchFromPlainbytes(bytes)
        val message = ShoutEncodableHandshakeMessage.decode(handshakePayload)
        val shoutSession = shoutSessionsDb.getShoutSessionWithPhoneNumber(phoneNumber)

        if (message !is ShoutEncodableHandshakeMessage.InvitationToShout) {
            require(shoutSession?.id != null) { throw Error("Couldn't find the session ID needed to handle a handshake message") }
        }

        Log.d("SHOUT", "Received incoming handshake event: $message")

        when (message) {
            is ShoutEncodableHandshakeMessage.InvitationToShout ->  handleIncomingInvitation(message, phoneNumber)
            is ShoutEncodableHandshakeMessage.OfferPublicKeyAndSessionUUID -> handleIncomingPublicKey(message, shoutSession!!)
            null -> throw Exception("Could not categorize incoming encoded handshake step")
        }
    }

    /**********************************************************************************
    // Begin: Handlers for different kinds of handshake strings that have just come in
    ***********************************************************************************/

    // They have sent us a hash of their public key that we will use later to authenticate the whole public key.
    private suspend fun handleIncomingInvitation(message: ShoutEncodableHandshakeMessage.InvitationToShout, phoneNumber: String) {
        val standardizedPhoneNumber = phoneNumberUtils.standardizeIntoE164(phoneNumber)
        val existingSession = shoutSessionsDb.getShoutSessionWithPhoneNumber(standardizedPhoneNumber)
        if (existingSession != null) {
            returnToExistingHandshakeUI(
                message = TODO(),
                session = TODO(),
                phoneNumber = TODO()
            )

        //            Log.d("SHOUT", "Deleted an existing shout session that we found.")
//            shoutSessionsDb.deleteShoutSession(existingSession.id!!)
        }

        val newSessionId = ShoutSession.establishWithContact(context, false, standardizedPhoneNumber)
        require(newSessionId != null) { "We tried to create a shout session with $phoneNumber but no session came back" }

        refreshMessages()

        val name = standardizedPhoneNumber // TODO: Better idea for this?
        notifyInvitee(message, phoneNumber, newSessionId, name)
    }


    /**
     * Handle the event in which a public key comes in, along with UUID.
     */

    private suspend fun handleIncomingPublicKey(message: ShoutEncodableHandshakeMessage.OfferPublicKeyAndSessionUUID, shoutSession: ShoutSession) {
        stashRemoteKeyAndAgreeOnSecret(message.key, message.sessionId, shoutSession)
        val updatedSession = updateSessionWithPublicKeyCameIn(shoutSession)
        postPublicKeyCameIn(updatedSession)
    }

    private suspend fun updateSessionWithPublicKeyCameIn(shoutSession: ShoutSession): ShoutSession {
        val latestSession = shoutSessionsDb.getShoutSession(shoutSession.id!!) ?: shoutSession
        latestSession.remoteUserHasSentPublicKey = true
        shoutSessionsDb.insertOrUpdate(latestSession)
        return latestSession
    }

    // TODO: Think about how to handle situations where there is already a handshake in progress.

    private fun notifyUserOfInvitation(message: ShoutEncodableHandshakeMessage.InvitationToShout, phoneNumber: String, sessionId: ShoutSessionId, name: String) {

        print("Notifying user of invitation to Shout")
        notificationUtils.notifyUserOfInvitationToShout(
            message,
            phoneNumber,
            name,
            sessionId
        )

    }

    // Begin: Inform UI of updates

    private fun postPublicKeyCameIn(session: ShoutSession) {
        val newEvent = HandshakeEvent.PublicKeyCameIn(session)
        context.toast("A public key came in.")
        postToEventBus(newEvent)
    }

    private fun postToEventBus(event: HandshakeEvent) {
        EventBus.getDefault().post(event)
    }


    // Begin: Notifications


    private fun notifyInvitee(message: ShoutEncodableHandshakeMessage.InvitationToShout, phoneNumber: String, sessionId: ShoutSessionId, name: String) {
        notifyUserOfInvitation(message, phoneNumber, sessionId, name) // with notification action for entering handshake activity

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
        combineRemoteAndLocalKeysIntoSharedSecret(key, sessionId)
    }


    private fun combineRemoteAndLocalKeysIntoSharedSecret(
        remotePublicKey: Curve25519PublicKey,
        shoutSessionId: ShoutSessionId,
    ) {
        val localPrivateKey = securePrefs.getLongtermPrivateKeyForConvo(shoutSessionId)

        val messageKey = handshakeKeyUtils.combineKeysIntoSharedSecret(
            localPrivateKey, remotePublicKey)
        if (messageKey == null) {
            throw Error("Trouble combining keys into shared secret")
        } else {
            securePrefs.putLatestMessageKey(messageKey, shoutSessionId)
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
