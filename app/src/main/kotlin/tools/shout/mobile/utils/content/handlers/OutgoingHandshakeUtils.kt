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
        updateHandshakeStateInDb(step, session)
        setupAndSendOutgoingHandshakeMessage(step, session)
    }

    fun updateHandshakeStateInDb(step: HandshakeStep, session: SecureSession) {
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


    // Setting up and dispatching typesafe encoded handshake messages.

    private suspend fun setupAndSendOutgoingHandshakeMessage(step: HandshakeStep, session: SecureSession) {
        val sessionIdentifier = getSessionIdentifier(session)
        val longtermPublicKey = getLongtermPublicKey()
        val encryptedEphemeralPublicKey = getEncryptedEphemeralPublicKey()

        if (step != HandshakeStep.INVITE) {
            require(encryptedEphemeralPublicKey != null) { "Couldn't find an encrypted ephemeral key for the handshake"}
        }

        val handshakeMessage = when(step) {
            HandshakeStep.INVITE -> HandshakeInvitation(sessionIdentifier, longtermPublicKey)
            HandshakeStep.ACCEPTANCE -> HandshakeAcceptance(sessionIdentifier, longtermPublicKey, encryptedEphemeralPublicKey)
            HandshakeStep.COMPLETION -> HandshakeCompletion(encryptedEphemeralPublicKey)
        }
        val serialized = handshakeMessage.toBytes()
        val readyToSend = Base64.encodeToString(serialized, Base64.NO_WRAP)

        outgoingSecureMessageUtils.sendHandshakeMessage(
            readyToSend,
            address = session.phoneNumber
        )
    }


    suspend fun replyIfNeeded(session: SecureSession) {
        if (session.isInviter && !session.localUserHasSentCompletion) {
            performHandshakeStep(HandshakeStep.COMPLETION, session)
        }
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

}
