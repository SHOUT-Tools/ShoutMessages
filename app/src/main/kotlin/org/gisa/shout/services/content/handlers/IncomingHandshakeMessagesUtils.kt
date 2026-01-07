package org.gisa.shout.services.content.handlers

import android.content.Context
import android.util.Base64
import android.util.Base64.NO_WRAP
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.securePrefs
import org.fossify.messages.extensions.shoutSessionsDb
import org.gisa.shout.UtilMisc
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.services.codec.models.ContentMeta
import org.gisa.shout.services.codec.models.ShoutEncodableHandshakeMessage
import java.security.PublicKey
import java.util.UUID

// TODO: Allow user to respond in UI to handshake invitation.
// TODO: Allow resync

typealias InvitationHash = ByteArray

enum class ShoutHandshakeCode(val byteValue: Byte) {
    INVITE_TO_SHOUT(0x49),  // "I", decimal 73
    ACCEPT_INVITATION_AND_OFFER_PUBLIC_KEY(0x41),   // "A", decimal 65
    RECIPROCATE_WITH_PUBLIC_KEY(0x52)   // "R", decimal 82
}


// TODO: Make more functional and testable!

class IncomingHandshakeMessagesUtils(context: Context): IShoutDecryptHandler {

    val handshakeKeyUtils = context.keyAgreementUtils
    val shoutSessionsDb = context.shoutSessionsDb
    val securePrefs = context.securePrefs


    fun handleMessageBody(body: String, sessionId: ShoutSessionId) {
        val bytes = Base64.decode(body, NO_WRAP)
        ensureBackgroundThread {
            val shoutSession = shoutSessionsDb.getShoutSession(sessionId)
            val handshakePayload = ContentMeta.unhitchFromPlainbytes(bytes)
            when(val message = ShoutEncodableHandshakeMessage.decode(handshakePayload)) {
                is ShoutEncodableHandshakeMessage.InvitationToShout -> handleInvitationToShout(message, shoutSession)
                is ShoutEncodableHandshakeMessage.AcceptShoutInvitationAndSharePublicKey -> handleAcceptanceOfInvitation(message, shoutSession)
                is ShoutEncodableHandshakeMessage.CompleteHandshakeSharingOtherPublicKey -> handleReciprocalPublicKey(message, shoutSession)
                null -> throw Exception("Could not categorize incoming encoded handshake step")
            }
        }
    }


    // They have sent us a hash of their public key that we will use later to authenticate the whole public key.
    private fun handleInvitationToShout(message: ShoutEncodableHandshakeMessage.InvitationToShout, session: ShoutSession?) {
        if (session != null) {
            print("Warning: We received an invite to start a Shout relationship, but we already had one. It might be a repeat.")
            if (session.localUserIsInviter) {
                print("Warning: We initiated a handshake but now the other party is trying to initiate.")
                // TODO: Work out situation with both parties trying to be Alice. Do we defer to the other user?
                return
            }
        }
        val invitationHash = message.invitationHash ?: throw Exception("We got a handshake invitation but received no handshake hash for verification")

        handleIncomingInvitationInUI(invitationHash)
    }

    private fun handleIncomingInvitationInUI(invitationHash: InvitationHash) {


        TODO("Launch activity to let the user decide whether to accept the invite.")
        // TODO: Show notifications.
    }

    // TODO: Wire this up to the AcceptShoutInvitationActivity
    private fun userAcceptsInvitationToShout(invitationHash: InvitationHash, phoneNumber: String) {
        val newSession = invitedPartyEstablishesNewSession(invitationHash, phoneNumber)
        ensureBackgroundThread {
            val newSessionId = shoutSessionsDb.insertOrUpdate(newSession)
            queueAcceptanceSendingInitialKey(newSessionId, phoneNumber)
        }
    }

    // They have sent us their public key and their session ID.
    private fun handleAcceptanceOfInvitation(message: ShoutEncodableHandshakeMessage.AcceptShoutInvitationAndSharePublicKey, shoutSession: ShoutSession?) {
        if (shoutSession == null) {
            throw Exception("The other party accepted our invitation, but no Shout relationship was ready to manage this.")
        }
        if (shoutSession.localUserIsInviter) {
            stashRemoteKeyAndAgreeOnSecret(message.key, message.sessionId, shoutSession)
        }
        else {
            throw Exception("The handshake is out of order. The Shout Relationship was not in a valid handshake state when the first public key came in.")
        }

        queueReciprocatingWithOwnKey(shoutSession.id!!, shoutSession.phoneNumber)

    }

    private fun handleReciprocalPublicKey(message: ShoutEncodableHandshakeMessage.CompleteHandshakeSharingOtherPublicKey, shoutSession: ShoutSession?) {
        if (shoutSession == null) {
            throw Exception("No Shout relationship was ready when the other party reciprocated with a public key.")
        }
        if (!shoutSession.localUserIsInviter) {
            stashReciprocalKeyAndAgreeOnSecret(message.key, shoutSession.id!!)
        }
        else {
            throw Exception("The handshake is out of order. A reciprocating public key message came in, but we as the inviters are supposed to be the ones sending that.")
        }
    }

    private fun invitedPartyEstablishesNewSession(invitationHash: ByteArray, phoneNumber: String): ShoutSession {
        val publicKeyHashForAuthenticationLater = Base64.encodeToString(invitationHash, NO_WRAP)

        val newSessionUuid = UUID.randomUUID().toString()

        val newSession = ShoutSession(
            id = null,
            createdAt = UtilMisc.timestamp().toInt(),
            localUserIsInviter = false,
            invitationHash = publicKeyHashForAuthenticationLater,
            localSessionUuid = newSessionUuid,
            remoteSessionUuid = null,
            messageNumber = 0,
            phoneNumber = phoneNumber
        )
        return newSession
    }

    private fun stashRemoteKeyAndAgreeOnSecret(key: PublicKey, incomingSessionId: UUID, shoutSession: ShoutSession) {
        if (shoutSession.remoteSessionUuid != null) {
            if (shoutSession.remoteSessionUuid != incomingSessionId.toString()) {
                throw Error("Tried to assign a session ID but there was a different one already")
            }
            print("Warning: The session ID was somehow assigned already but a repeated ID came in.")
        }
        combineRemoteAndLocalKeysIntoSharedSecret(key, shoutSession.id!!)
    }

    private fun stashReciprocalKeyAndAgreeOnSecret(remotePublicKey: PublicKey, ShoutSessionId: ShoutSessionId) {
        combineRemoteAndLocalKeysIntoSharedSecret(remotePublicKey, ShoutSessionId)
    }

    private fun combineRemoteAndLocalKeysIntoSharedSecret(remotePublicKey: PublicKey, ShoutSessionId: ShoutSessionId) {
        val localPrivateKey = securePrefs.getLongtermPrivatekeyForConvo(ShoutSessionId)
        val messageKey = handshakeKeyUtils.combineKeysIntoSharedSecret(localPrivateKey, remotePublicKey)
        if (messageKey == null) { throw Error("Trouble combining keys into shared secret") }
        else {
            securePrefs.putLatestMessageKey(messageKey, ShoutSessionId)
        }
    }

    fun queueAcceptanceSendingInitialKey(ShoutSessionId: ShoutSessionId, phoneNumber: String) {
        val action = ShoutHandshakeCode.ACCEPT_INVITATION_AND_OFFER_PUBLIC_KEY
        val newEvent = ShoutHandshakeEvent.OutgoingHandshakeEvent(action, ShoutSessionId, phoneNumber)
        HandshakeBus.bus.post(newEvent)
    }

    fun queueReciprocatingWithOwnKey(ShoutSessionId: ShoutSessionId, phoneNumber: String) {
        val action = ShoutHandshakeCode.RECIPROCATE_WITH_PUBLIC_KEY
        val newEvent = ShoutHandshakeEvent.OutgoingHandshakeEvent(action, ShoutSessionId, phoneNumber)
        HandshakeBus.bus.post(newEvent)
    }

}
