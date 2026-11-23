package tools.shout.mobile.utils.content.handlers

import android.content.Context
import android.util.Base64
import org.fossify.messages.extensions.encryptionUtils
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

// TODO: Add some zeroizing and stuff

class OutgoingHandshakeUtils(val context: Context) {
    private val encryptionUtils = context.encryptionUtils
    private val outgoingSecureMessageUtils = context.outgoingSecureMessageUtils
    private val securePrefs = context.securePrefs
    private val sessionsDb = context.sessionsDb
    private val loggingUtils = context.loggingUtils



    fun performHandshakeStep(step: HandshakeStep, session: Session) {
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


    // Setting up and dispatching typesafe encoded handshake messages.

    fun setupAndSendOutgoingHandshakeMessage(step: HandshakeStep, session: Session) {
        var localEphemeralPublicKey: Curve25519PublicKey? = null
        var encryptedKey: ByteArray? = null
        var handshakeKey: ByteArray? = null

        try {
            val sessionIdentifier = getSessionIdentifier(session)
            val longtermPublicKey = getLongtermPublicKey(session)

            if (step != HandshakeStep.INVITE) {
                // In the invite, we haven't set up a shared handshake key yet so we wait until the next step
                require(session.id != null) { "Session ID was null "}
                localEphemeralPublicKey = securePrefs.getEphemeralLocalPublicKey(session.id)
                handshakeKey = securePrefs.getSharedHandshakeKey(session.id)
                encryptedKey = encryptEphemeralKey(localEphemeralPublicKey, handshakeKey)             // We can't share this until an exchange has set up a shared secret key
            }

            val handshakeMessage = when (step) {
                HandshakeStep.INVITE -> HandshakeInvitation(sessionIdentifier, longtermPublicKey)
                HandshakeStep.ACCEPTANCE -> HandshakeAcceptance(sessionIdentifier, longtermPublicKey, encryptedKey)
                HandshakeStep.COMPLETION -> HandshakeCompletion(encryptedKey)
            }
            val serialized = handshakeMessage.toBytes()
            val encodedHandshakeMessage = Base64.encodeToString(serialized, Base64.NO_WRAP)

            outgoingSecureMessageUtils.sendHandshakeMessage(
                encodedHandshakeMessage,
                address = session.phoneNumber
            )
        }
        catch(e: Exception) {
            throw e
        }
        finally {
            localEphemeralPublicKey?.bytes?.fill(0)
            // TODO: And clear from storage
        }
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

    private fun getLocalEphemeralPublicKey(session: Session): Curve25519PublicKey {
        require(session.id != null) { "No session Id" }
        return securePrefs.getEphemeralLocalPublicKey(session.id)
    }

    private fun getSecret(session: Session): ByteArray {
        require(session.id != null) { "No session Id" }
        return securePrefs.getSecret(session.id)
    }

    private fun deriveHandshakeKey(session: Session) {
        require(session.id != null) { "No session Id" }
        TODO("Derive a deterministic AES key here")
    }

    private fun encryptEphemeralKey(rawKey: Curve25519PublicKey, encryptionKey: ByteArray): ByteArray {
        TODO("")
    }

//    private fun setupEncryptedKeyExchange(session: Session) {
//        val secret = getSecret(session) // TODO: secret has already been created at time of stashing.
//        val handshakeKey = deriveHandshakeKey(session)
//        val encryptedEphemeralKey = encryptionUtils.encryptEphemeralKey(handshakeKey)
//        stashEncryptedEphemeralKey(encryptedEphemeralKey)
//    }

}
