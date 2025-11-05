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
import org.gisa.shout.services.content.ShoutSMSCategory
import java.security.PublicKey
import java.util.UUID

// TODO: Allow user to respond in UI to handshake invitation.
// TODO: Allow resync

enum class ShoutHandshakeAction(val byteValue: Byte) {
    INVITE_TO_SHOUT(0x49),
    ACCEPT_INVITATION_AND_OFFER_PUBLIC_KEY(0x41),
    RECIPROCATE_WITH_PUBLIC_KEY(0x52)
}

// TODO: Dedicate this class to just decryption handling, not sending. We need a higher-order Handshake Utils that manges responses
// TODO: Handle this with an event based system? Is Task Manager too late an API?

class HandshakeMessageUtils(context: Context): IShoutDecryptHandler {

    val handshakeUtils = context.handshakeUtils
    val keyUtils = context.keyUtils
    val shoutRelationshipsDb = context.shoutRelationshipsDB
    val securePrefs = context.securePrefs

    fun queueResponse(localResponseNeeded: ShoutHandshakeAction) {
        // TODO: Queue this in a message bus that another class can act on.
        when(localResponseNeeded) {
            ShoutHandshakeAction.ACCEPT_INVITATION_AND_OFFER_PUBLIC_KEY -> TODO()
            ShoutHandshakeAction.RECIPROCATE_WITH_PUBLIC_KEY -> TODO()
            else -> throw Error("Invalid response called for")
        }
    }

    private fun getHandshakeStepFromBytes(completeHandshakeBytes: ByteArray): ShoutHandshakeAction? {
        val handshakeStepIndicatorByte = completeHandshakeBytes.first()
        return ShoutHandshakeAction.entries.firstOrNull {
            it.byteValue == handshakeStepIndicatorByte
        }
    }

    override fun handleDecryptedMessage(bytes: ByteArray, threadId: ThreadId) {
        val shoutRelationship = shoutRelationshipsDb.getShoutRelationshipForConversation(threadId)
        val handshakeStep = getHandshakeStepFromBytes(bytes) ?: throw Exception("Could not identify what kind of handshake arrived")
        when (handshakeStep) {
            ShoutHandshakeAction.INVITE_TO_SHOUT -> handleInvitationToShout(bytes, shoutRelationship, threadId)
            ShoutHandshakeAction.ACCEPT_INVITATION_AND_OFFER_PUBLIC_KEY -> handleAcceptanceOfInvitation(bytes, shoutRelationship, threadId)
            ShoutHandshakeAction.RECIPROCATE_WITH_PUBLIC_KEY -> handleReciprocalPublicKey(bytes, shoutRelationship, threadId)
        }
    }

    // They have sent us a hash of their public key that we will use later to authenticate the whole public key.
    private fun handleInvitationToShout(bytes: ByteArray, shoutRelationship: ShoutRelationship?, threadId: ThreadId) {
        if (shoutRelationship != null) {
            print("Warning: We received an invite to start a Shout relationship, but we already had one. It might be a repeat.")
            if (shoutRelationship.weInitiatedHandshake) {
                print("Warning: We initiated a handshake but now the other party is trying to initiate.")
                // TODO: Work out situation with both parties trying to be Alice. Do we defer to the other user? I think so
                return
            }
        }
        val newRelationship = invitedPartyEstablishesNewShoutRelationship(bytes, threadId)
        shoutRelationshipsDb.insertOrUpdate(newRelationship)

        queueResponse(ShoutHandshakeAction.ACCEPT_INVITATION_AND_OFFER_PUBLIC_KEY)
    }

    // They have sent us their public key and their session ID.
    private fun handleAcceptanceOfInvitation(bytes: ByteArray, shoutRelationship: ShoutRelationship?, threadId: ThreadId) {
        if (shoutRelationship == null) {
            throw Exception("The other party accepted our invitation, but no Shout relationship was ready to manage this.")
        }
        if (shoutRelationship.weInitiatedHandshake) {
            stashRemoteKeyAndAgreeOnSecret(bytes, shoutRelationship, threadId)
        }
        else {
            throw Exception("The handshake is out of order. The Shout Relationship was not in a valid handshake state when the first public key came in.")
        }

    }

    private fun handleReciprocalPublicKey(bytes: ByteArray, shoutRelationship: ShoutRelationship?, threadId: ThreadId) {
        if (shoutRelationship == null) {
            throw Exception("No Shout relationship was ready when the other party reciprocated with a public key.")
        }
        if (!shoutRelationship.weInitiatedHandshake) {
            stashReciprocalKeyAndAgreeOnSecret(bytes, shoutRelationship, threadId)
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

    private fun stashReciprocalKeyAndAgreeOnSecret(publicKeyBytes: ByteArray, shoutRelationship: ShoutRelationship, threadId: ThreadId) {
        val remotePublicKey = keyUtils.recreatePublicKeyFromEncoding(publicKeyBytes)
        combineRemoteAndLocalKeysIntoSharedSecret(remotePublicKey, threadId)

    }

    // MARK: Build messages to send

    // TODO: Don't forget to build Shout Relationship too. This should be called outside of this util.

    fun buildHandshakeInvitationMessage(threadId: ThreadId): ByteArray {
        // 1. Here's a hash of my public key. // TODO: Issue this in a sending class.
        val localPublicKey = securePrefs.getLongtermPublicKeyForConvo(threadId) // TODO: Issue it before this is called.
        val hashOfLocalPublicKey = handshakeUtils.hashPublicKeyForSessionInvitation(localPublicKey.encoded)
        val completeMessage = handshakeMessagePrependingCategoryByte(hashOfLocalPublicKey)
        // TODO: And length too.
        // TODO: And send.
    }

    // MARK: Encode outgoing
    fun acceptInvitation(newRelationship: ShoutRelationship) {
        // "Thanks for the invite, here's my public key and session ID."
        val newMessage = buildHandshakeAcceptanceMessage()
        val completeMessage = handshakeMessagePrependingCategoryByte(newMessage)
    //        newMessage.send()
    }


    private fun buildHandshakeAcceptanceMessage(): String {
        // TODO: We now need to issue keys even though this seems out of scope of this?
        val keypair = handshakeUtils.issuePublicAndPrivateKeysForHandshake()
        val localPublicKey = securePrefs.getLongtermPublicKeyForConvo(threadId) // TODO: Issue it before this is called.

    }

    private fun buildReciprocatingPublicKeyMessage(): String {
        TODO("Not yet implemented")
    }

    fun resyncHandshake() {
        // TODO: Somehow dump everything and restart.
        // TODO: Note that this is separate from syncing ratchet.
    }

    private fun combineRemoteAndLocalKeysIntoSharedSecret(remotePublicKey: PublicKey, threadId: ThreadId) {
        val localPrivateKey = securePrefs.getLongtermPrivatekeyForConvo(threadId)
        val messageKey = handshakeUtils.combineKeysIntoSharedSecret(localPrivateKey, remotePublicKey)
        if (messageKey == null) { throw Error("Trouble combining keys into shared secret") }
        else {
            securePrefs.putLatestMessageKey(messageKey, threadId)
        }
    }

    // TODO: Append length too
    // TODO: In shout 2.0 i think this would have another byte identifying what type of handshake. Do we need that too?
    private fun handshakeMessagePrependingCategoryByte(message: ByteArray): ByteArray {
        val handshakeIndicatorByte = ShoutSMSCategory.HANDSHAKE.byteValue
        return byteArrayOf(handshakeIndicatorByte) + message
    }




}


