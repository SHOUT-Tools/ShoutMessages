package org.gisa.shout.services.content.handlers

import android.content.Context
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.fossify.commons.extensions.toast
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.outgoingHandshakeUtils
import org.fossify.messages.extensions.outgoingShoutUtils
import org.fossify.messages.extensions.securePrefs
import org.fossify.messages.extensions.shoutSessionsDb
import org.gisa.shout.handshake.HandshakeUIEvent
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.services.codec.models.ContentMeta
import org.gisa.shout.services.codec.models.ShoutEncodableHandshakeMessage
import org.gisa.shout.services.session.ShoutHandshakeMessage
import org.greenrobot.eventbus.EventBus
import java.util.Base64
import java.util.UUID


interface EncodableShoutMessage {
    fun toBytes(): ByteArray
}

sealed class ShoutHandshakeAction {
    class IncomingHandshakeEvent(val message: ShoutHandshakeMessage, val sessionId: ShoutSessionId, val phoneNumber: String): ShoutHandshakeAction()
    class OutgoingHandshakeEvent(val action: ShoutHandshakeCode, val sessionId: ShoutSessionId, val phoneNumber: String) : ShoutHandshakeAction()
}



// TODO: Do away with Shout pseudo-prefix
// TODO: Cleaner API for encoding to base 64

class OutgoingHandshakeUtils(val context: Context) {
    private val keyAgreementUtils = context.keyAgreementUtils
    private val outgoingShoutUtils = context.outgoingShoutUtils
    private val securePrefs = context.securePrefs
    private val sessionsDb = context.shoutSessionsDb


    suspend fun performHandshakeAction(event: ShoutHandshakeAction, isInviter: Boolean) {

        if (event is ShoutHandshakeAction.OutgoingHandshakeEvent) {
            sendHandshakeMessage(event, isInviter)
            updateShoutSession(event)
        }
        else {
            // Incoming handshake event, handled elsewhere
            return
        }
    }


    // Setting up and dispatching typesafe encoded handshake messages.

    private suspend fun sendHandshakeMessage(event: ShoutHandshakeAction.OutgoingHandshakeEvent, isInviter: Boolean) {
        val action = event.action
        val handshakeMessage = when(action) {
            ShoutHandshakeCode.INVITE_TO_SHOUT -> buildInvitationMessage(event.sessionId)
            ShoutHandshakeCode.OFFER_PUBLIC_KEY -> buildPublicKeyMessage(event.sessionId)
        }

        val encodedHandshakeMessage = handshakeMessage.toBytes()

        // Prepends bytes with length, category (here it is "handshake"). Later this will be more sophisticated

        val handshakeHitchedToContentMetadata = ContentMeta.hitchUpToPlainbytes(encodedHandshakeMessage, ShoutSMSCategory.HANDSHAKE)
        val handshakeHitchedToContentMetadataAsSendableBase64Text = Base64.getEncoder().encodeToString(handshakeHitchedToContentMetadata)

        // TODO: Hide pseudo-prefix in production for security and entropy
        val shoutPseudoPrefix = "]00000"    // So it is correctly detected as Shout-related.

        val readyToSendWithShoutTransport = "$shoutPseudoPrefix$handshakeHitchedToContentMetadataAsSendableBase64Text"

        // TODO: Any obfuscation

        outgoingShoutUtils.sendHandshakeMessage(
            readyToSendWithShoutTransport,
            address = event.phoneNumber
        )

        context.toast(when(action) {
            ShoutHandshakeCode.INVITE_TO_SHOUT -> "You sent an invite to Shout."
            ShoutHandshakeCode.OFFER_PUBLIC_KEY -> {
                if (!isInviter) {
                    "You accepted the invite and sent your public key."
                }
                else {
                    "You completed the public key exchange."
                }
            }
        })

        EventBus.getDefault().post(event)


    }

    fun buildInvitationMessage(sessionId: ShoutSessionId): ShoutEncodableHandshakeMessage {
        val publicKeyForHash = securePrefs.getLongtermLocalPublicKeyForConvo(sessionId)
        val invitationHash = keyAgreementUtils.hashPublicKeyForSessionInvitation(publicKeyForHash)
        return ShoutEncodableHandshakeMessage.InvitationToShout(invitationHash)
    }

    fun buildPublicKeyMessage(sessionId: ShoutSessionId): ShoutEncodableHandshakeMessage {
        val publicKey = securePrefs.getLongtermLocalPublicKeyForConvo(sessionId)
        val newSessionId = UUID.randomUUID()
        return ShoutEncodableHandshakeMessage.OfferPublicKeyAndSessionUUID(publicKey, newSessionId)
    }

    suspend fun resend(text: String, address: String) {
        outgoingShoutUtils.sendHandshakeMessage(text, address)
    }

    private fun updateShoutSession(event: ShoutHandshakeAction.OutgoingHandshakeEvent) {
        val oldSession = sessionsDb.getShoutSession(event.sessionId) ?: throw Error("Could not retrieve session for updating")

        val updatedSession = when(event.action) {
            ShoutHandshakeCode.INVITE_TO_SHOUT -> {
                oldSession.copy(
                    localUserHasSentInvitation = true
                )
            }
            ShoutHandshakeCode.OFFER_PUBLIC_KEY -> {
                oldSession.copy(
                    localUserHasSentPublicKey = true
                )
            }
        }

        sessionsDb.insertOrUpdate(updatedSession)
    }

    suspend fun inviterSendsPublicKey(phoneNumber: String) {
        val session = sessionsDb.getShoutSessionWithPhoneNumber(phoneNumber) ?: throw Exception("Public key came in but could not find a session for it")
        if (session.isInviter()) {
            require(session.id != null) { "No session ID for sending public key out" }
            val handshakeEvent = ShoutHandshakeAction.OutgoingHandshakeEvent(ShoutHandshakeCode.OFFER_PUBLIC_KEY, session.id, phoneNumber)
            performHandshakeAction(handshakeEvent, isInviter = true)
        }
    }

    suspend fun handleHandshakeEvent(event: HandshakeUIEvent) {
        when(event) {
            is HandshakeUIEvent.PublicKeyCameIn -> {
                context.toast("They sent their public key so we are sending ours")
                inviterSendsPublicKey(event.phoneNumber)
            }
            else -> { //

            }
        }
    }
}
