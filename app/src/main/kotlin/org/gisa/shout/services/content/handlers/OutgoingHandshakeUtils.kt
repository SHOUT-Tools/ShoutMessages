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
import java.security.PublicKey
import java.util.UUID

val handshakeBus = EventBus()

interface EncodableShoutMessage {
    fun encode(): ByteArray
}

sealed class ShoutOutgoingHandshakeAction: EncodableShoutMessage {
    class INVITE_TO_SHOUT(var invitationHash: ByteArray): EncodableShoutMessage, ShoutOutgoingHandshakeAction() {

        override fun encode(): ByteArray {
            val categoryByte = ShoutHandshakeCode.INVITE_TO_SHOUT.byteValue
            val data = invitationHash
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

    class RECIPROCATE_WITH_SECOND_PUBLIC_KEY(val key: PublicKey, val threadId: ThreadId): EncodableShoutMessage, ShoutOutgoingHandshakeAction() {
        override fun encode(): ByteArray {
            val categoryByte = ShoutHandshakeCode.RECIPROCATE_WITH_PUBLIC_KEY.byteValue
            val encodedKeyBytes = key.encoded
            return byteArrayOf(categoryByte) + encodedKeyBytes
        }
    }
}

class OutgoingHandshakeEvent(val action: ShoutOutgoingHandshakeAction)

class OutgoingHandshakeUtils(val context: Context) {
    val handshakeUtils = context.handshakeUtils
    val keyUtils = context.keyUtils
    val shoutRelationshipsDb = context.shoutRelationshipsDB
    val securePrefs = context.securePrefs

    // Starting point for launching handshake

    @Subscribe(threadMode = ThreadMode.BACKGROUND)
    fun handshakeActionDispatcher(event: OutgoingHandshakeEvent) {
        when(val action = event.action) {
            is ShoutOutgoingHandshakeAction.INVITE_TO_SHOUT -> setupRelationshipAndKeys(action.threadId)
            else -> { // Any prep needed for the others.
            }
        }
        dispatchHandshakeMessage(event.action)
    }

    private fun setupRelationshipAndKeys(threadId: ThreadId) {
        handshakeUtils.issuePublicAndPrivateKeysForHandshake()?.let {
            securePrefs.putLongtermKeypairForConvo(it, threadId)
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
    }

    fun dispatchHandshakeMessage(action: ShoutOutgoingHandshakeAction) {
        val encodedHandshakeMessage = action.encode()
        // TODO: Content-level encoding. We need a flexible Shout-wide dispatcher for all kinds of messages.
        // TODO: Route to encryption
        // TODO: Send.
    }

    fun encodeHandshakeMessage(action: ShoutOutgoingHandshakeAction): String {

        val encodedMessage = when(action) {
            is ShoutOutgoingHandshakeAction.INVITE_TO_SHOUT -> encodeInvitation(action.keyToBeHashed)
            is ShoutOutgoingHandshakeAction.ACCEPT_INVITATION_WITH_FIRST_PUBLIC_KEY -> encodeAcceptInvitation(action.key, action.sessionId)
            is ShoutOutgoingHandshakeAction.RECIPROCATE_WITH_SECOND_PUBLIC_KEY -> encodeReciprocatingPublicKey(action.key)
        }
    }

    // MARK: Encode outgoing
    fun acceptInvitation(newRelationship: ShoutRelationship) {
        // "Thanks for the invite, here's my public key and session ID."
        val newMessage = buildHandshakeAcceptanceMessage()
        val completeMessage = encodeHandshakeMessage(newMessage)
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



}
