package org.gisa.shout.services.content.handlers

import android.content.Context
import org.fossify.messages.extensions.handshakeUtils
import org.fossify.messages.extensions.keyUtils
import org.fossify.messages.extensions.securePrefs
import org.fossify.messages.extensions.shoutRelationshipsDB
import org.gisa.shout.UtilMisc
import org.gisa.shout.models.ShoutRelationship
import org.gisa.shout.services.codec.ThreadId
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
import java.security.KeyPair
import java.security.PublicKey
import java.util.UUID

val handshakeBus = EventBus()

interface EncodableShoutMessage {
    fun encode(): ByteArray
}

sealed class ShoutOutgoingHandshakeAction(): EncodableShoutMessage {
    class INVITE_TO_SHOUT(var invitationHash: ByteArray?): EncodableShoutMessage, ShoutOutgoingHandshakeAction() {

        override fun encode(): ByteArray {
            val categoryByte = ShoutHandshakeCode.INVITE_TO_SHOUT.byteValue
            val data = invitationHash ?: throw Exception("Tried to encode a Shout invitation but it was missing the hash payload.")
            return byteArrayOf(categoryByte) + data
        }

    }

    class ACCEPT_INVITATION_WITH_INITIAL_PUBLIC_KEY(val key: PublicKey, val sessionId: UUID): EncodableShoutMessage, ShoutOutgoingHandshakeAction() {

        override fun encode(): ByteArray {
            val categoryByte = ShoutHandshakeCode.ACCEPT_INVITATION_AND_OFFER_PUBLIC_KEY.byteValue
            val encodedKeyBytes = key.encoded
            val sessionIdBytes = sessionId.toString().encodeToByteArray()   // TODO: Correct?
            return byteArrayOf(categoryByte) + encodedKeyBytes + sessionIdBytes
        }
    }

    class RECIPROCATE_WITH_SECOND_PUBLIC_KEY(val key: PublicKey): EncodableShoutMessage, ShoutOutgoingHandshakeAction() {

        override fun encode(): ByteArray {
            val categoryByte = ShoutHandshakeCode.RECIPROCATE_WITH_PUBLIC_KEY.byteValue
            val encodedKeyBytes = key.encoded
            return byteArrayOf(categoryByte) + encodedKeyBytes
        }
    }
}

class OutgoingHandshakeEvent(val action: ShoutOutgoingHandshakeAction, val threadId: ThreadId)

class OutgoingHandshakeUtils(val context: Context) {
    val handshakeUtils = context.handshakeUtils
    val keyUtils = context.keyUtils
    val shoutRelationshipsDb = context.shoutRelationshipsDB
    val securePrefs = context.securePrefs

    // Starting point for launching handshake

    @Subscribe(threadMode = ThreadMode.BACKGROUND)
    fun handshakeActionDispatcher(event: OutgoingHandshakeEvent) {
        when(val action = event.action) {
            is ShoutOutgoingHandshakeAction.INVITE_TO_SHOUT -> {
                val newKeyPair = setupRelationshipAndKeys(event.threadId)
                val invitationHash = handshakeUtils.hashPublicKeyForSessionInvitation(newKeyPair.public)
                action.invitationHash = invitationHash
            }
            else -> { // Any prep needed for the others.
            }
        }
        dispatchHandshakeMessage(event.action, threadId)
    }

    private fun setupRelationshipAndKeys(threadId: ThreadId): KeyPair {
        val newKeyPair = handshakeUtils.issuePublicAndPrivateKeysForHandshake()
        newKeyPair?.let {
            securePrefs.putLongtermKeypairForConvo(it, threadId)
        } ?: {
            throw Error("Failed to issue a new keypair for thread ${threadId}")
        }

        val newRelationship = ShoutRelationship(
            threadId = threadId,
            createdAt = UtilMisc.timestamp().toInt(),
            weInitiatedHandshake = true,
            invitationHash = null,
            localSessionId = UUID.randomUUID().toString(),
            remoteSessionId = null,
            messageNumber = 0
        )
        shoutRelationshipsDb.insertOrUpdate(newRelationship)
        return newKeyPair!!
    }

    fun dispatchHandshakeMessage(action: ShoutOutgoingHandshakeAction, threadId: ThreadId) {

        val encodedHandshakeMessage = action.encode()
        // TODO: Content-level encoding. We need a flexible Shout-wide dispatcher for all kinds of messages.
        // TODO: Route to encryption
        // TODO: Send with transport-level encoding
    }

}
