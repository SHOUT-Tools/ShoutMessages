package org.gisa.shout.services.content.handlers

import android.content.Context
import org.fossify.messages.extensions.shoutRelationshipsDB
import org.gisa.shout.UtilMisc
import org.gisa.shout.models.ShoutRelationship
import org.gisa.shout.services.codec.ThreadId
import org.gisa.shout.services.content.Plaintext
import java.util.UUID

// TODO: Allow user to respond in UI to handshake invitation.
// TODO: Allow resync

/**
 * TODO: Handle flawed situations:
 *
 * 1. What if the handshake invitation was bad the first time, can we retry? Resync.
 */

class HandshakeMessageUtils(context: Context): IShoutDecryptHandler {

    val shoutRelationshipsDb = context.shoutRelationshipsDB

    override fun handleDecryptedMessage(plaintext: String, threadId: ThreadId) {
        val shoutRelationship = shoutRelationshipsDb.getShoutRelationshipForConversation(threadId)
        if (shoutRelationship == null) {
            val newRelationship = invitedPartyEstablishesNewShoutRelationship(plaintext, threadId)
            return
        }

        if (shoutRelationship.weInitiatedHandshake) {
            invitingPartyStashesRemotePublicKeyAndSessionId(plaintext, shoutRelationship)
        }
        else {
            stashReciprocalPublicKey(plaintext, threadId)
        }

    }

    private fun invitedPartyEstablishesNewShoutRelationship(invitationHash: String, threadId: ThreadId): ShoutRelationship? {
        val newSessionId = UUID.randomUUID()
        val newRelationship = ShoutRelationship(
            threadId = threadId,
            createdAt = UtilMisc.timestamp().toInt(),
            weInitiatedHandshake = false,
            invitationHash = invitationHash,
            sessionUuid = newSessionId.toString()
        )
        shoutRelationshipsDb.insertOrUpdate(newRelationship)
    }

    private fun invitingPartyStashesRemotePublicKeyAndSessionId(plaintext: Plaintext, shoutRelationship: ShoutRelationship) {
        val uuid = plaintext.takeLast(32)
        val publicKeyString = plaintext.dropLast(32)

        if (shoutRelationship.sessionUuid != null) {
            if (shoutRelationship.sessionUuid != uuid) {
                throw Error("Tried to assign a session ID but there was a different one already")
            }
            print("Warning: The session ID was somehow assigned already but a repeated ID came in.")
        }
        shoutRelationship.sessionUuid = uuid

        // TODO: Stash key
        TODO("Key stashing not yet set up.")

    }

    private fun invitedPartyStashesReciprocalPublicKey(plaintext: Plaintext, shoutRelationship: ShoutRelationship) {
        TODO("Not yet implemented")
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

    }

    private fun buildHandshakeAcceptanceMessage(): String {
        TODO("Not yet implemented")
    }

    private fun buildReciprocatingPublicKeyMessage(): String {
        TODO("Not yet implemented")
    }


}
