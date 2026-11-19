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
import tools.shout.mobile.models.SecureSession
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



    suspend fun performHandshakeStep(step: HandshakeStep, session: SecureSession) {
        updateHandshakeForStepUndertaken(step, session)
        setupAndSendOutgoingHandshakeMessage(step, session)
    }

    fun updateHandshakeForStepUndertaken(step: HandshakeStep, session: SecureSession) {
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

    private fun setupAndSendOutgoingHandshakeMessage(step: HandshakeStep, session: SecureSession) {
        val sessionIdentifier = getSessionIdentifier(session)
        val longtermPublicKey = getLongtermPublicKey()

        var localEncryptedEphemeralPublicKey: ByteArray? = null

        if (step != HandshakeStep.INVITE) {
            require(localEncryptedEphemeralPublicKey != null) { "Couldn't find an encrypted ephemeral key for the handshake"}

            setupEncryptedKeyExchange(session)
            localEncryptedEphemeralPublicKey = getLocalEncryptedEphemeralPublicKey()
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


    suspend fun replyWithCompletionOfHandshake(session: SecureSession) {
        performHandshakeStep(HandshakeStep.COMPLETION, session)
    }

    private fun getSessionIdentifier(session: SecureSession): SessionIdentifier {
        val bytes = session.localSessionId ?: throw Exception("Could not get local session ID for handshake")
        return SessionIdentifier(bytes)
    }

    private fun getLongtermPublicKey(): Curve25519PublicKey {
        return
    }

    private fun getEncryptedEphemeralPublicKey(): ByteArray? {
        return
    }

    private fun setupEncryptedKeyExchange() {
        // TODO: Try to agree on secret S from the two public keys.
        // TODO: Extract this into a deterministic AES key.
        // TODO: Create and store local ephemeral keypair.
        // TODO: Encrypt local ephemeral public key so that it becomes available.
        // TODO: Decrypt logic should be elsewhere, in Incoming. Our outgoing step has set this up.
    }

}
