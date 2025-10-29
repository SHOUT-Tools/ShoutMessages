package org.gisa.shout.services.content.handlers

import android.content.Context
import org.fossify.messages.extensions.shoutRelationshipsDB
import org.gisa.shout.UtilMisc
import org.gisa.shout.models.ShoutRelationship
import org.gisa.shout.services.codec.ThreadId
import org.gisa.shout.services.content.Plaintext
import org.gisa.shout.services.session.HandshakeMessage
import java.util.UUID

// TODO: Initiating party first creates Shout relationship.

class HandshakeMessageUtils(context: Context): IShoutDecryptHandler {

    val shoutRelationshipsDb = context.shoutRelationshipsDB

    override fun handleDecryptedMessage(plaintext: String, threadId: ThreadId) {
        val shoutRelationship = shoutRelationshipsDb.getShoutRelationshipForConversation(threadId)
        if (shoutRelationship == null) {
            val newRelationship = attemptToEstablishShoutRelationship(plaintext, threadId)
            if (newRelationship != null) {
                acceptInvitation(newRelationship)
            }
            else {
                throw Error("Could not establish new Shout relationship")
            }
            return
        }

        if (shoutRelationship.weInitiatedHandshake) {
            decodeAcceptanceWithPublicKeyAndNewSessionId(plaintext, threadId)
        }
        else {
            decodeReciprocalPublicKey(plaintext, threadId)
        }

    }

    private fun attemptToEstablishShoutRelationship(plaintext: String, threadId: ThreadId): ShoutRelationship? {
        decodeInvitationToHandshake(plaintext)?.let {
            establishShoutRelationship(it, threadId)
        }
    }

    private fun establishShoutRelationship(invitationHash: String, threadId: ThreadId): ShoutRelationship? {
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

    private fun acceptInvitation(newRelationship: ShoutRelationship) {
        // "Thanks for the invite, here's my public key and session ID."
        val newMessage = buildHandshakeAcceptanceMessage()
//        newMessage.send()
    }


    private fun decodeInvitationToHandshake(plaintext: String): HandshakeMessage.InitiatingSession? {
        if (isValidSha256Digest(plaintext)) {
            
        }
    }


    // MARK: Build messages to send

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
