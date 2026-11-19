package tools.shout.mobile.utils.content.handlers

import android.content.Context
import android.util.Base64
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.outgoingSecureMessageUtils
import org.fossify.messages.extensions.securePrefs
import org.fossify.messages.extensions.sessionsDb
import org.operatorfoundation.madh.Curve25519PublicKey
import org.operatorfoundation.madh.SessionIdentifier
import tools.shout.mobile.models.Session
import tools.shout.mobile.services.content.handlers.HandshakeStep
import tools.shout.mobile.utils.handshake.HandshakeAcceptance
import tools.shout.mobile.utils.handshake.HandshakeCompletion
import tools.shout.mobile.utils.handshake.HandshakeInvitation


interface EncodableShoutMessage {
    fun toBytesForSending(): ByteArray
}


class OutgoingHandshakeUtils(val context: Context) {
    private val keyAgreementUtils = context.keyAgreementUtils
    private val outgoingSecureMessageUtils = context.outgoingSecureMessageUtils
    private val securePrefs = context.securePrefs
    private val sessionsDb = context.sessionsDb
    private val loggingUtils = context.loggingUtils



    suspend fun performHandshakeStep(step: HandshakeStep, session: Session) {
        updateHandshakeForStepUndertaken(step, session)
        setupAndSendOutgoingHandshakeMessage(step, session)
    }

    fun updateHandshakeForStepUndertaken(step: HandshakeStep, session: Session) {
        when(step) {
            HandshakeStep.INVITE -> loggingUtils.secureLog("Sending an invitation to Shout.")
            HandshakeStep.ACCEPTANCE -> loggingUtils.secureLog("Accepting an invitation to Shout.")
            HandshakeStep.COMPLETION -> loggingUtils.secureLog("Completing a Shout handshake.")
        }

        val updatedSession = when(step) {
            HandshakeStep.INVITE, HandshakeStep.ACCEPTANCE -> {
                session.copy(
                    localUserHasJoinedHandshake = true
                )
            }
            HandshakeStep.COMPLETION -> {
                session.copy(
                    localUserHasSentCompletion = true
                )
            }
        }
        sessionsDb.update(updatedSession)
    }

    private fun establishSharedKeyForExchangingEphemeralKeys() {

    }


    // Setting up and dispatching typesafe encoded handshake messages.

    private fun setupAndSendOutgoingHandshakeMessage(step: HandshakeStep, session: Session) {
        val sessionIdentifier = getSessionIdentifier(session)
        val longtermPublicKey = getLongtermPublicKey(session)

        var localEncryptedEphemeralPublicKey: ByteArray? = null

        if (step != HandshakeStep.INVITE) {
            setupEncryptedKeyExchange(session)
            localEncryptedEphemeralPublicKey = getLocalEphemeralEncryptedPublicKey(session)
        }

        val handshakeMessage = when(step) {
            HandshakeStep.INVITE -> HandshakeInvitation(sessionIdentifier, longtermPublicKey)
            HandshakeStep.ACCEPTANCE -> HandshakeAcceptance(sessionIdentifier, longtermPublicKey, localEncryptedEphemeralPublicKey)
            HandshakeStep.COMPLETION -> HandshakeCompletion(localEncryptedEphemeralPublicKey)
        }
        val serialized = handshakeMessage.toBytes()
        val readyToSend = Base64.encodeToString(serialized, Base64.NO_WRAP)

        outgoingSecureMessageUtils.sendHandshakeMessage(
            readyToSend,
            address = session.phoneNumber
        )
    }

    suspend fun replyWithCompletionOfHandshake(session: Session) {
        performHandshakeStep(HandshakeStep.COMPLETION, session)
    }

    private fun getSessionIdentifier(session: Session): SessionIdentifier {
        val bytes = session.localSessionIdentifier ?: throw Exception("Could not get local session ID for handshake")
        return SessionIdentifier(bytes)
    }

    private fun getLongtermPublicKey(session: Session): Curve25519PublicKey {
        require(session.id != null) { "No session Id" }
        return securePrefs.getLongtermLocalPublicKey(session.id)
    }

    private fun getLocalEphemeralEncryptedPublicKey(session: Session): ByteArray {
        require(session.id != null) { "No session Id" }
        return securePrefs.getEncryptedEphemeralLocalPublicKey(session.id)
    }

    private fun setupEncryptedKeyExchange(session: Session) {
        // TODO: Try to agree on secret S from the two public keys.
        // TODO: Extract this into a deterministic AES key.
        // TODO: Encrypt local ephemeral public key (making it available for secure prefs retrieval)
        // TODO: Create and store local ephemeral keypair.
        // TODO: Decrypt logic should be elsewhere, in Incoming. Our outgoing step has set this up.
    }

}
