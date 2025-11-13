package org.gisa.shout.services.content.handlers

import android.content.Context
import org.fossify.messages.extensions.conversationsDB
import org.fossify.messages.extensions.encryptionUtils
import org.fossify.messages.extensions.handshakeUtils
import org.fossify.messages.extensions.securePrefs
import org.fossify.messages.extensions.outgoingShoutUtils
import org.fossify.messages.extensions.shoutRelationshipsDB
import org.fossify.messages.extensions.transportEncodingUtils
import org.fossify.messages.models.shout.ShoutOngoingStatus
import org.fossify.messages.models.shout.ShoutTransportMeta
import org.gisa.shout.UtilMisc
import org.gisa.shout.models.ShoutRelationship
import org.gisa.shout.services.codec.ThreadId
import org.gisa.shout.services.codec.models.ContentMeta
import org.gisa.shout.services.codec.models.ShoutEncodableHandshakeMessage
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
import java.security.KeyPair
import java.util.UUID
import kotlin.random.Random

val handshakeBus = EventBus()

interface EncodableShoutMessage {
    fun encode(): ByteArray
}


class OutgoingHandshakeEvent(val action: ShoutHandshakeCode, val threadId: ThreadId)

class OutgoingHandshakeUtils(val context: Context) {
    private val handshakeUtils = context.handshakeUtils
    private val outgoingShoutUtils = context.outgoingShoutUtils
    private val shoutRelationshipsDb = context.shoutRelationshipsDB
    private val conversationsDb = context.conversationsDB
    private val transportEncodingUtils = context.transportEncodingUtils
    private val securePrefs = context.securePrefs

    val encryptionUtils = context.encryptionUtils

    // Starting point for launching handshake

    @Subscribe(threadMode = ThreadMode.BACKGROUND)
    fun handshakeActionDispatcher(event: OutgoingHandshakeEvent) {
        val action = event.action
        when(action) {
            ShoutHandshakeCode.INVITE_TO_SHOUT -> {
                setupRelationshipAndKeys(event.threadId)
            }
            else -> { // Any prep needed for the other actions.
            }
        }
        dispatchHandshakeMessage(action, event.threadId)
    }

    // Setup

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

    // Setting up and dispatching typesafe encoded handshake messages.

    fun dispatchHandshakeMessage(action: ShoutHandshakeCode, threadId: ThreadId) {
        val destinationAddress = conversationsDb.getConversationWithThreadId(threadId)?.phoneNumber ?: throw Exception("Could not get destination phone number")

        val messageId = transportEncodingUtils.generateNewBufferId().toLong()

        val handshakeMessage = when(action) {
            ShoutHandshakeCode.INVITE_TO_SHOUT -> buildInvitationMessage(threadId)
            ShoutHandshakeCode.ACCEPT_INVITATION_AND_OFFER_PUBLIC_KEY -> buildInitialPublicKeyMessage(threadId)
            ShoutHandshakeCode.RECIPROCATE_WITH_PUBLIC_KEY -> getReciprocatingPublicKeyMessage(threadId)
        }

        val encodedHandshakeMessage = handshakeMessage.encode()
        val handshakeHitchedToContentMetadata = ContentMeta.hitchUpToPlainbytes(encodedHandshakeMessage, ShoutSMSCategory.HANDSHAKE)

        val encrypted = encryptionUtils.encryptWithCipher(handshakeHitchedToContentMetadata, threadId)
        val completeEncryptedString = encrypted.toString(Charsets.UTF_8)

        val completeEncryptedStringWithTransportMetadata = ShoutTransportMeta(
            ShoutOngoingStatus.CONCLUDING_SEGMENT,
            Random.nextInt(),
        ).hitchToEncryptedString(completeEncryptedString)

        outgoingShoutUtils.sendHandshakeMessage(
            completeEncryptedStringWithTransportMetadata,
            address = destinationAddress,
            messageId = messageId
        )
    }

    fun buildInvitationMessage(threadId: ThreadId): ShoutEncodableHandshakeMessage {
        val publicKey = securePrefs.getLongtermPublicKeyForConvo(threadId)
        val invitationHash = handshakeUtils.hashPublicKeyForSessionInvitation(publicKey)
        return ShoutEncodableHandshakeMessage.InvitationToShout(invitationHash)
    }

    fun buildInitialPublicKeyMessage(threadId: ThreadId): ShoutEncodableHandshakeMessage {
        val publicKey = securePrefs.getLongtermPublicKeyForConvo(threadId)
        val newSessionId = UUID.randomUUID()
        return ShoutEncodableHandshakeMessage.AcceptShoutInvitationAndSharePublicKey(publicKey, newSessionId)
    }

    fun getReciprocatingPublicKeyMessage(threadId: ThreadId): ShoutEncodableHandshakeMessage {
        val publicKey = securePrefs.getLongtermPublicKeyForConvo(threadId)
        return ShoutEncodableHandshakeMessage.CompleteHandshakeSharingOtherPublicKey(publicKey)
    }


}
