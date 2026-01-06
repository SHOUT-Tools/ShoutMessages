package org.gisa.shout.services.content.handlers

import android.content.Context
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.outgoingShoutUtils
import org.fossify.messages.extensions.securePrefs
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.services.codec.models.ContentMeta
import org.gisa.shout.services.codec.models.ShoutEncodableHandshakeMessage
import org.gisa.shout.services.session.ShoutHandshakeMessage
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
import java.util.UUID


interface EncodableShoutMessage {
    fun encode(): ByteArray
}

sealed class ShoutHandshakeEvent {
    class IncomingHandshakeEvent(val action: ShoutHandshakeMessage, val sessionId: ShoutSessionId): ShoutHandshakeEvent()
    class OutgoingHandshakeEvent(val action: ShoutHandshakeCode, val sessionId: ShoutSessionId, val phoneNumber: String) : ShoutHandshakeEvent()
}

// TODO: Clarify event bus API

class OutgoingHandshakeUtils(val context: Context) {
    private val keyAgreementUtils = context.keyAgreementUtils
    private val outgoingShoutUtils = context.outgoingShoutUtils
    private val securePrefs = context.securePrefs


    // Starting point for launching handshake from UI
    suspend fun invite(phoneNumber: String) {
        val newSessionId = ShoutSession.establishWithContact(context, phoneNumber)


        // Do we want anything besides session IDs from new sessions
    }


    @Subscribe(threadMode = ThreadMode.BACKGROUND)
    fun dispatchHandshakeAction(event: ShoutHandshakeEvent) {

        if (event is ShoutHandshakeEvent.OutgoingHandshakeEvent) {
            dispatchHandshakeMessage(event)
        }
        else {
            // Incoming handshake event, handled elsewhere
            return
        }
    }


    // Setting up and dispatching typesafe encoded handshake messages.

    fun dispatchHandshakeMessage(event: ShoutHandshakeEvent.OutgoingHandshakeEvent) {

        val handshakeMessage = when(event.action) {
            ShoutHandshakeCode.INVITE_TO_SHOUT -> buildInvitationMessage(event.sessionId)
            ShoutHandshakeCode.ACCEPT_INVITATION_AND_OFFER_PUBLIC_KEY -> buildAcceptWithPublicKeyMessage(event.sessionId)
            ShoutHandshakeCode.RECIPROCATE_WITH_PUBLIC_KEY -> buildReciprocateWithOtherPublicKeyMessage(event.sessionId)
        }

        val encodedHandshakeMessage = handshakeMessage.encode()
        val handshakeHitchedToContentMetadata = ContentMeta.hitchUpToPlainbytes(encodedHandshakeMessage, ShoutSMSCategory.HANDSHAKE)
        val handshakeHitchedToContentMetadataAsText = handshakeHitchedToContentMetadata.toString(Charsets.UTF_8)

        val shoutPseudoPrefix = "]00000"    // So it is correctly detected as Shout-related

        val readytoSendWithShoutTransport = "$shoutPseudoPrefix$handshakeHitchedToContentMetadataAsText"

        // TODO: Any obfuscation here?

        ensureBackgroundThread {

            outgoingShoutUtils.sendHandshakeMessage(
                readytoSendWithShoutTransport,
                address = event.phoneNumber
            )

        }


    }

    fun buildInvitationMessage(sessionId: ShoutSessionId): ShoutEncodableHandshakeMessage {
        val publicKey = securePrefs.getLongtermPublicKeyForConvo(sessionId)
        val invitationHash = keyAgreementUtils.hashPublicKeyForSessionInvitation(publicKey)
        return ShoutEncodableHandshakeMessage.InvitationToShout(invitationHash)
    }

    fun buildAcceptWithPublicKeyMessage(sessionId: ShoutSessionId): ShoutEncodableHandshakeMessage {
        val publicKey = securePrefs.getLongtermPublicKeyForConvo(sessionId)
        val newSessionId = UUID.randomUUID()
        return ShoutEncodableHandshakeMessage.AcceptShoutInvitationAndSharePublicKey(publicKey, newSessionId)
    }

    fun buildReciprocateWithOtherPublicKeyMessage(sessionId: ShoutSessionId): ShoutEncodableHandshakeMessage {
        val publicKey = securePrefs.getLongtermPublicKeyForConvo(sessionId)
        return ShoutEncodableHandshakeMessage.CompleteHandshakeSharingOtherPublicKey(publicKey)
    }

}
