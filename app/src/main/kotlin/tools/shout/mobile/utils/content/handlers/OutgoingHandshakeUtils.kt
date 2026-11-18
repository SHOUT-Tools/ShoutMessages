package tools.shout.mobile.utils.content.handlers

import android.content.Context
import android.util.Base64
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.outgoingSecureMessageUtils
import org.fossify.messages.extensions.securePrefs
import org.fossify.messages.extensions.sessionsDb
import tools.shout.mobile.models.ShoutSession
import tools.shout.mobile.models.ShoutSessionId
import tools.shout.mobile.services.content.handlers.HandshakeStep
import tools.shout.mobile.utils.codec.models.ShoutEncodableHandshakeMessage
import org.operatorfoundation.madh.SessionIdentifier
import tools.shout.mobile.utils.handshake.HandshakeMessage


interface EncodableShoutMessage {
    fun toBytesForSending(): ByteArray
}



sealed class ShoutHandshakeAction {
    class OutgoingHandshakeEvent(val action: HandshakeStep, val sessionId: ShoutSessionId, val phoneNumber: String) : ShoutHandshakeAction()
}



class OutgoingHandshakeUtils(val context: Context) {
    private val keyAgreementUtils = context.keyAgreementUtils
    private val outgoingSecureMessageUtils = context.outgoingSecureMessageUtils
    private val securePrefs = context.securePrefs
    private val sessionsDb = context.sessionsDb
    private val loggingUtils = context.loggingUtils


    // TODO: Simplify this action enum!!! Just use the gosh darned handshake step.

    suspend fun performHandshakeAction(step: ShoutHandshakeAction, isInviter: Boolean) {
        if (step is ShoutHandshakeAction.OutgoingHandshakeEvent) {
            when(step.action) {
                HandshakeStep.INVITE -> loggingUtils.secureLog("Sending an invitation to Shout.")
                HandshakeStep.ACCEPTANCE -> loggingUtils.secureLog("Accepting an invitation to Shout.")
                HandshakeStep.COMPLETION -> loggingUtils.secureLog("Completing a Shout handshake.")
            }
            updateShoutSessionToRememberOutgoingHandshakeEvent(step)
            sendHandshakeMessage(step)
        }
        else {
            // Incoming handshake event, handled elsewhere
            return
        }
    }

    fun updateShoutSessionToRememberOutgoingHandshakeEvent(event: ShoutHandshakeAction.OutgoingHandshakeEvent) {
        val oldSession = sessionsDb.getShoutSession(event.sessionId) ?: throw Error("Could not retrieve session for updating")

        val updatedSession = when(event.action) {
            HandshakeStep.INVITE -> {
                oldSession.copy(
                    localUserHasSentInvitation = true
                )
            }
            HandshakeStep.COMPLETION -> {
                oldSession.copy(
                    localUserHasAccepted = true
                )
            }
            HandshakeStep.COMPLETION -> {
                oldSession.copy(
                    localUserHasSentCompletion = true
                )
            }
        }
        sessionsDb.update(updatedSession)
    }


    // Setting up and dispatching typesafe encoded handshake messages.

    private suspend fun sendHandshakeMessage(event: ShoutHandshakeAction.OutgoingHandshakeEvent) {
        val action = event.action
        val session = sessionsDb.getShoutSession(event.sessionId)

        require(session != null) { "Need valid session to send handshake message" }

        TODO("Housekeeping around storage of keys and creation of encrypted keypair")

        val handshakeMessage = when(action) {
            HandshakeStep.INVITE -> buildInvitationMessage(event.sessionId)
            HandshakeStep.ACKNOWLEDGE -> buildPublicKeyMessage(session)
        }

        val encodedHandshakeMessage = handshakeMessage.toBytesForSending()
        val readyToSend = Base64.encodeToString(encodedHandshakeMessage, Base64.NO_WRAP)

        outgoingSecureMessageUtils.sendHandshakeMessage(
            readyToSend,
            address = event.phoneNumber
        )

        when(action) {
            HandshakeStep.ACKNOWLEDGE -> {
                val latest = sessionsDb.getShoutSession(event.sessionId)
                latest!!.localUserHasSentCompletion = true
                sessionsDb.update(latest)

            }
            else -> {

            }
        }

    }

    fun buildInvitationMessage(sessionId: ShoutSessionId): HandshakeMessage {
        val publicKeyForHash = securePrefs.getLongtermLocalPublicKeyForConvo(sessionId)
        return ShoutEncodableHandshakeMessage.InvitationToShout(invitationHash)
    }

    fun buildAcceptanceMessage(session: ShoutSession): HandshakeMessage {
        require(session.id != null) { "We need a valid session ID to build a public key message "}
        require(session.localSessionId != null) { "We couldn't find a local session identifier" }

        val publicKey = securePrefs.getLongtermLocalPublicKeyForConvo(session.id)


    }

    fun buildCompletionMessage(session: ShoutSession): HandshakeMessage {
        require(session.id != null) { "We need a valid session ID to build a public key message "}
        require(session.localSessionId != null) { "We couldn't find a local session identifier" }

        val publicKey = securePrefs.getLongtermLocalPublicKeyForConvo(session.id)


    }

    fun buildPublicKeyMessage(session: ShoutSession): ShoutEncodableHandshakeMessage {


        loggingUtils.secureLog("Our public key is $publicKey")

        val localSessionIdentifier = SessionIdentifier(session.localSessionId!!)
        loggingUtils.secureLog("Our session nonce is $localSessionIdentifier")

        return ShoutEncodableHandshakeMessage.OfferPublicKeyAndSessionIdentifier(publicKey, localSessionIdentifier)
    }



    // TODO: If this is for automated response, it should be Send Completion..
    suspend fun sendCompletionMessage(session: ShoutSession) {
        require(session.id != null) { "Session ID was null "}

        val handshakeEvent = ShoutHandshakeAction.OutgoingHandshakeEvent(HandshakeStep.ACKNOWLEDGE, session.id, session.phoneNumber)
        performHandshakeAction(handshakeEvent, true)
    }

    suspend fun replyIfNeeded(session: ShoutSession) {
        if (session.isInviter && !session.localUserHasSentCompletion) {
            sendCompletionMessage(session)
        }
    }

}
