package org.gisa.shout.services.content.handlers

import android.content.Context
import android.util.Base64
import android.util.Base64.NO_WRAP
import org.fossify.messages.extensions.handshakeUtils
import org.fossify.messages.extensions.securePrefs
import org.fossify.messages.extensions.shoutRelationshipsDB
import org.gisa.shout.UtilMisc
import org.gisa.shout.models.ShoutRelationship
import org.gisa.shout.services.codec.ThreadId
import java.util.UUID

// TODO: Allow user to respond in UI to handshake invitation.
// TODO: Allow resync


class HandshakeMessageUtils(context: Context): IShoutDecryptHandler {

    val handshakeUtils = context.handshakeUtils
    val shoutRelationshipsDb = context.shoutRelationshipsDB
    val securePrefs = context.securePrefs

    override fun handleDecryptedMessage(handshakeBytes: ByteArray, threadId: ThreadId) {
        val shoutRelationship = shoutRelationshipsDb.getShoutRelationshipForConversation(threadId)

        if (shoutRelationship == null) {
            // Situation 1: User receives invitation, sets up a Shout Relationship on their phone.
            val newRelationship = invitedPartyEstablishesNewShoutRelationship(handshakeBytes, threadId)
            return
        }

        if (shoutRelationship.weInitiatedHandshake) {
            // Situation 2: User receives response to invitation in form of a public key and session UUID.
            invitingPartyStashesRemotePublicKeyAndAgreesOnSecret(handshakeBytes, shoutRelationship)
        }
        else {
            // Situation 3: User, having sent public key already, now receives the invited party's public key
            invitedPartyStashesReciprocalPublicKeyAndAgreesOnSecret(handshakeBytes, shoutRelationship)
        }

    }

    private fun invitedPartyEstablishesNewShoutRelationship(invitationHash: kotlin.ByteArray, threadId: ThreadId): ShoutRelationship? {
        val newSessionId = UUID.randomUUID()
        val encodedHash = Base64.encodeToString(invitationHash, NO_WRAP)

        val newRelationship = ShoutRelationship(
            threadId = threadId,
            createdAt = UtilMisc.timestamp().toInt(),
            weInitiatedHandshake = false,
            invitationHash = encodedHash,
            sessionUuid = newSessionId.toString(),
            messageNumber = 0
        )
        shoutRelationshipsDb.insertOrUpdate(newRelationship)
        return newRelationship
    }

    private fun invitingPartyStashesRemotePublicKeyAndAgreesOnSecret(keyAndSessionBytes: ByteArray, shoutRelationship: ShoutRelationship) {
        val uuidBytes = keyAndSessionBytes.takeLast(32).toByteArray()
        val uuid = Base64.encodeToString(uuidBytes, NO_WRAP)

        val publicKeyBytes = keyAndSessionBytes.dropLast(32)

        if (shoutRelationship.sessionUuid != null) {
            if (shoutRelationship.sessionUuid != uuid) {
                throw Error("Tried to assign a session ID but there was a different one already")
            }
            print("Warning: The session ID was somehow assigned already but a repeated ID came in.")
        }

        combineRemoteAndLocalKeysIntoSharedSecret(publicKeyBytes)
    }

    private fun invitedPartyStashesReciprocalPublicKeyAndAgreesOnSecret(publicKeyBytes: ByteArray, shoutRelationship: ShoutRelationship) {
        TODO("Not yet implemented")
        // TODO: Have a handy function for reconstituting EC keys.
        combineRemoteAndLocalKeysIntoSharedSecret(publicKeyBytes)

    }

    // MARK: Build messages to send

    // MARK: Encode outgoing
    fun acceptInvitation(newRelationship: ShoutRelationship) {
        // "Thanks for the invite, here's my public key and session ID."
        val newMessage = buildHandshakeAcceptanceMessage()
//        newMessage.send()
    }


    // TODO: Don't forget to build Shout Relationship too.
    private fun buildHandshakeInvitationMessage(): String {
        TODO("Not yet implemented")
    }

    private fun buildHandshakeAcceptanceMessage(): String {
        TODO("Not yet implemented")
    }

    private fun buildReciprocatingPublicKeyMessage(): String {
        TODO("Not yet implemented")
    }

    fun resyncHandshake() {
        // TODO: Somehow dump everything and restart.
        // TODO: Note that this is separate from syncing ratchet.
    }

    private fun combineRemoteAndLocalKeysIntoSharedSecret(remotePublicKeyBytes: ByteArray, threadId: ThreadId) {
        val remotePublicKey = getRemotePublicKey(remotePublicKeyBytes)
        val localPrivateKey = securePrefs.getLongtermPrivatekeyForConvo(threadId)
        val messageKey = handshakeUtils.combineKeysIntoSharedSecret(localPrivateKey, remotePublicKeyBytes)
        securePrefs.putLatestMessageKey(messageKey, threadId)
    }

}
