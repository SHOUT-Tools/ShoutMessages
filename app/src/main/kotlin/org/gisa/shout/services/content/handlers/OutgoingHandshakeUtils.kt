package org.gisa.shout.services.content.handlers

import android.content.Context
import org.fossify.messages.extensions.conversationsDB
import org.fossify.messages.extensions.encryptionUtils
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.outgoingHandshakeUtils
import org.fossify.messages.extensions.outgoingShoutUtils
import org.fossify.messages.extensions.securePrefs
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
    private val handshakeUtils = context.outgoingHandshakeUtils
    private val shoutRelationshipsDb = context.shoutRelationshipsDB
    private val conversationsDb = context.conversationsDB
    private val transportEncodingUtils = context.transportEncodingUtils
    private val keyAgreementUtils = context.keyAgreementUtils
    private val outgoingShoutUtils = context.outgoingShoutUtils
    private val securePrefs = context.securePrefs

    val encryptionUtils = context.encryptionUtils

    // Starting point for launching handshake

    @Subscribe(threadMode = ThreadMode.BACKGROUND)
    fun dispatchHandshakeAction(event: OutgoingHandshakeEvent) {
        val action = event.action
        dispatchHandshakeMessage(action, event.threadId)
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
            ShoutOngoingStatus.MESSAGE_CONCLUDES,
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
        val invitationHash = keyAgreementUtils.hashPublicKeyForSessionInvitation(publicKey)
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
