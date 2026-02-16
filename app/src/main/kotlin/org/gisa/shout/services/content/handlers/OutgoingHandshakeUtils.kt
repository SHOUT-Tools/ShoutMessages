package org.gisa.shout.services.content.handlers

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.outgoingShoutUtils
import org.fossify.messages.extensions.securePrefs
import org.fossify.messages.extensions.shoutSessionsDb
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.services.codec.models.ContentMeta
import org.gisa.shout.services.codec.models.ShoutEncodableHandshakeMessage
import org.gisa.shout.services.session.ShoutHandshakeMessage
import java.util.Base64
import java.util.UUID


interface EncodableShoutMessage {
    fun toBytes(): ByteArray
}

sealed class ShoutHandshakeEvent {
    class IncomingHandshakeEvent(val message: ShoutHandshakeMessage, val sessionId: ShoutSessionId, val phoneNumber: String): ShoutHandshakeEvent()
    class OutgoingHandshakeEvent(val action: ShoutHandshakeCode, val sessionId: ShoutSessionId, val phoneNumber: String) : ShoutHandshakeEvent()
}



// TODO: Do away with Shout pseudo-prefix
// TODO: Cleaner API for encoding to base 64

class OutgoingHandshakeUtils(val context: Context) {
    private val keyAgreementUtils = context.keyAgreementUtils
    private val outgoingShoutUtils = context.outgoingShoutUtils
    private val securePrefs = context.securePrefs
    private val sessionDb = context.shoutSessionsDb



    fun dispatchHandshakeAction(event: ShoutHandshakeEvent) {

        if (event is ShoutHandshakeEvent.OutgoingHandshakeEvent) {
            sendHandshakeMessage(event)
        }
        else {
            // Incoming handshake event, handled elsewhere
            return
        }
    }


    // Setting up and dispatching typesafe encoded handshake messages.

    private fun sendHandshakeMessage(event: ShoutHandshakeEvent.OutgoingHandshakeEvent) {
        if (event.phoneNumber == null) { throw Error("Needed phone number to send handshake SMS to but it was missing") }

        val action = event.action
        val handshakeMessage = when(action) {
            ShoutHandshakeCode.INVITE_TO_SHOUT -> buildInvitationMessage(event.sessionId)
            ShoutHandshakeCode.ACCEPT_INVITATION_AND_OFFER_PUBLIC_KEY -> buildAcceptWithPublicKeyMessage(event.sessionId)
            ShoutHandshakeCode.RECIPROCATE_WITH_PUBLIC_KEY -> buildReciprocateWithOtherPublicKeyMessage(event.sessionId)
        }

        val encodedHandshakeMessage = handshakeMessage.toBytes()

        // Prepends bytes with length, category (here it is "handshake"). Later this will be more sophisticated

        val handshakeHitchedToContentMetadata = ContentMeta.hitchUpToPlainbytes(encodedHandshakeMessage, ShoutSMSCategory.HANDSHAKE)
        val handshakeHitchedToContentMetadataAsSendableBase64Text = Base64.getEncoder().encodeToString(handshakeHitchedToContentMetadata)

        val shoutPseudoPrefix = "]00000"    // So it is correctly detected as Shout-related. TODO: Handle this in a more sophisticated way.

        val readytoSendWithShoutTransport = "$shoutPseudoPrefix$handshakeHitchedToContentMetadataAsSendableBase64Text"

        // TODO: Any obfuscation

        // TODO: Consistent coroutine use
        ensureBackgroundThread {

            outgoingShoutUtils.sendHandshakeMessage(
                readytoSendWithShoutTransport,
                address = event.phoneNumber
            )
        }


    }

    fun buildInvitationMessage(sessionId: ShoutSessionId): ShoutEncodableHandshakeMessage {
        val publicKeyForHash = securePrefs.getLongtermPublicKeyForConvo(sessionId)
        val invitationHash = keyAgreementUtils.hashPublicKeyForSessionInvitation(publicKeyForHash)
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


    fun resend(text: String, address: String) {
        outgoingShoutUtils.sendHandshakeMessage(text, address)
    }

}
