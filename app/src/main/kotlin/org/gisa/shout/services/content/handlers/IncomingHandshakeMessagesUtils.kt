package org.gisa.shout.services.content.handlers

import android.content.Context
import android.util.Base64
import android.util.Base64.NO_WRAP
import org.fossify.messages.extensions.handshakeUtils
import org.fossify.messages.extensions.keyUtils
import org.fossify.messages.extensions.securePrefs
import org.fossify.messages.extensions.shoutRelationshipsDB
import org.gisa.shout.UtilMisc
import org.gisa.shout.models.ShoutRelationship
import org.gisa.shout.services.codec.ThreadId
import org.gisa.shout.services.codec.models.ShoutEncodableHandshakeMessage
import java.security.PublicKey
import java.util.UUID

// TODO: Allow user to respond in UI to handshake invitation.
// TODO: Allow resync


enum class ShoutHandshakeCode(val byteValue: Byte) {
    INVITE_TO_SHOUT(0x49),
    ACCEPT_INVITATION_AND_OFFER_PUBLIC_KEY(0x41),
    RECIPROCATE_WITH_PUBLIC_KEY(0x52)
}

class IncomingHandshakeMessagesUtils(context: Context): IShoutDecryptHandler {

    val handshakeKeyUtils = context.handshakeUtils
    val keyUtils = context.keyUtils
    val shoutRelationshipsDb = context.shoutRelationshipsDB
    val securePrefs = context.securePrefs

    override fun handleDecryptedMessage(bytes: ByteArray, threadId: ThreadId) {
        val shoutRelationship = shoutRelationshipsDb.getShoutRelationshipForConversation(threadId)
        when(val message: ShoutEncodableHandshakeMessage? = ShoutEncodableHandshakeMessage.decode(bytes)) {
            is ShoutEncodableHandshakeMessage.InvitationToShout -> handleInvitationToShout(message, shoutRelationship, threadId)
            is ShoutEncodableHandshakeMessage.AcceptShoutInvitationAndSharePublicKey -> handleAcceptanceOfInvitation(message, shoutRelationship)
            is ShoutEncodableHandshakeMessage.CompleteHandshakeSharingOtherPublicKey -> handleReciprocalPublicKey(message, shoutRelationship)
            null -> throw Exception("Could not categorize incoming encoded handshake step")
        }
    }

    // They have sent us a hash of their public key that we will use later to authenticate the whole public key.
    private fun handleInvitationToShout(message: ShoutEncodableHandshakeMessage.InvitationToShout, relationship: ShoutRelationship?, threadId: ThreadId) {
        if (relationship != null) {
            print("Warning: We received an invite to start a Shout relationship, but we already had one. It might be a repeat.")
            if (relationship.weInitiatedHandshake) {
                print("Warning: We initiated a handshake but now the other party is trying to initiate.")
                // TODO: Work out situation with both parties trying to be Alice. Do we defer to the other user? I think so
                return
            }
        }
        val invitationHash = message.invitationHash ?: throw Exception("We got a handshake invitation but received no handshake hash for verification")

        val newRelationship = invitedPartyEstablishesNewShoutRelationship(invitationHash, threadId)
        shoutRelationshipsDb.insertOrUpdate(newRelationship)

        queueAcceptanceSendingInitialKey(newRelationship.threadId)
    }

    // They have sent us their public key and their session ID.
    private fun handleAcceptanceOfInvitation(message: ShoutEncodableHandshakeMessage.AcceptShoutInvitationAndSharePublicKey, shoutRelationship: ShoutRelationship?) {
        if (shoutRelationship == null) {
            throw Exception("The other party accepted our invitation, but no Shout relationship was ready to manage this.")
        }
        if (shoutRelationship.weInitiatedHandshake) {
            stashRemoteKeyAndAgreeOnSecret(message.keyBytes, shoutRelationship, shoutRelationship.threadId)
        }
        else {
            throw Exception("The handshake is out of order. The Shout Relationship was not in a valid handshake state when the first public key came in.")
        }

        queueReciprocatingWithOwnKey(shoutRelationship.threadId)

    }

    private fun handleReciprocalPublicKey(message: ShoutEncodableHandshakeMessage.CompleteHandshakeSharingOtherPublicKey, shoutRelationship: ShoutRelationship?) {
        if (shoutRelationship == null) {
            throw Exception("No Shout relationship was ready when the other party reciprocated with a public key.")
        }
        if (!shoutRelationship.weInitiatedHandshake) {
            stashReciprocalKeyAndAgreeOnSecret(message.key, shoutRelationship.threadId)
        }
        else {
            throw Exception("The handshake is out of order. A reciprocating public key message came in, but we as the inviters are supposed to be the ones sending that.")
        }
    }

    private fun invitedPartyEstablishesNewShoutRelationship(invitationHash: ByteArray, threadId: ThreadId): ShoutRelationship {
        val publicKeyHashForAuthenticationLater = Base64.encodeToString(invitationHash, NO_WRAP)
        val newSessionId = UUID.randomUUID().toString()

        val newRelationship = ShoutRelationship(
            threadId = threadId,
            createdAt = UtilMisc.timestamp().toInt(),
            weInitiatedHandshake = false,
            invitationHash = publicKeyHashForAuthenticationLater,
            localSessionId = newSessionId,
            remoteSessionId = null,
            messageNumber = 0
        )
        return newRelationship
    }

    private fun stashRemoteKeyAndAgreeOnSecret(keyAndSessionBytes: ByteArray, shoutRelationship: ShoutRelationship, threadId: ThreadId) {
        val incomingUuidBytes = keyAndSessionBytes.takeLast(32).toByteArray()
        val incomingSessionId = Base64.encodeToString(incomingUuidBytes, NO_WRAP)

        val publicKeyBytes = keyAndSessionBytes.dropLast(32).toByteArray()

        if (shoutRelationship.remoteSessionId != null) {
            if (shoutRelationship.remoteSessionId != incomingSessionId) {
                throw Error("Tried to assign a session ID but there was a different one already")
            }
            print("Warning: The session ID was somehow assigned already but a repeated ID came in.")
        }
        val remotePublicKey = keyUtils.recreatePublicKeyFromEncoding(publicKeyBytes)

        combineRemoteAndLocalKeysIntoSharedSecret(remotePublicKey, threadId)
    }

    private fun stashReciprocalKeyAndAgreeOnSecret(publicKeyBytes: ByteArray, threadId: ThreadId) {
        val remotePublicKey = keyUtils.recreatePublicKeyFromEncoding(publicKeyBytes)
        combineRemoteAndLocalKeysIntoSharedSecret(remotePublicKey, threadId)

    }

    private fun combineRemoteAndLocalKeysIntoSharedSecret(remotePublicKey: PublicKey, threadId: ThreadId) {
        val localPrivateKey = securePrefs.getLongtermPrivatekeyForConvo(threadId)
        val messageKey = handshakeKeyUtils.combineKeysIntoSharedSecret(localPrivateKey, remotePublicKey)
        if (messageKey == null) { throw Error("Trouble combining keys into shared secret") }
        else {
            securePrefs.putLatestMessageKey(messageKey, threadId)
        }
    }

    fun queueAcceptanceSendingInitialKey(threadId: ThreadId) {
        val action = ShoutHandshakeCode.ACCEPT_INVITATION_AND_OFFER_PUBLIC_KEY
        val newEvent = OutgoingHandshakeEvent(action, threadId)
        handshakeBus.post(newEvent)
    }

    fun queueReciprocatingWithOwnKey(threadId: ThreadId) {
        val action = ShoutHandshakeCode.RECIPROCATE_WITH_PUBLIC_KEY
        val newEvent = OutgoingHandshakeEvent(action, threadId)
        handshakeBus.post(newEvent)

    }

}
