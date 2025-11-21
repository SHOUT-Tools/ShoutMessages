package org.gisa.shout.services.content.handlers

import android.content.Context
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.extensions.conversationsDB
import org.fossify.messages.extensions.encryptionUtils
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.outgoingShoutUtils
import org.fossify.messages.extensions.securePrefs
import org.fossify.messages.extensions.transportEncodingUtils
import org.fossify.messages.models.shout.ShoutOngoingStatus
import org.fossify.messages.models.shout.ShoutTransportMeta
import org.gisa.shout.services.codec.ThreadId
import org.gisa.shout.services.codec.models.ContentMeta
import org.gisa.shout.services.codec.models.ShoutEncodableHandshakeMessage
import org.gisa.shout.services.session.ShoutHandshakeMessage
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
import java.util.UUID
import kotlin.random.Random

val handshakeBus = EventBus()

interface EncodableShoutMessage {
    fun encode(): ByteArray
}

sealed class ShoutHandshakeEvent {
    class IncomingHandshakeEvent(val action: ShoutHandshakeMessage, val threadId: ThreadId): ShoutHandshakeEvent()
    class OutgoingHandshakeEvent(val action: ShoutHandshakeCode, val threadId: ThreadId) : ShoutHandshakeEvent()
}


class OutgoingHandshakeUtils(val context: Context) {
    private val conversationsDb = context.conversationsDB
    private val transportEncodingUtils = context.transportEncodingUtils
    private val keyAgreementUtils = context.keyAgreementUtils
    private val outgoingShoutUtils = context.outgoingShoutUtils
    private val securePrefs = context.securePrefs

    val encryptionUtils = context.encryptionUtils

    // Starting point for launching handshake

    @Subscribe(threadMode = ThreadMode.BACKGROUND)
    fun dispatchHandshakeAction(event: ShoutHandshakeEvent) {

        if (event is ShoutHandshakeEvent.OutgoingHandshakeEvent) {
            val action = event.action
            dispatchHandshakeMessage(action, event.threadId)
        }
        else {
            // Incoming handshake event, handled elsewhere
            return
        }
    }


    // Setting up and dispatching typesafe encoded handshake messages.

    fun dispatchHandshakeMessage(action: ShoutHandshakeCode, threadId: ThreadId) {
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

        ensureBackgroundThread {
            val phoneNumber =
                conversationsDb.getConversationWithThreadId(threadId)?.phoneNumber ?: throw Exception("Could not retrieve phone number from database")

            outgoingShoutUtils.sendHandshakeMessage(
                completeEncryptedStringWithTransportMetadata,
                address = phoneNumber,
                messageId = messageId
            )
        }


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
