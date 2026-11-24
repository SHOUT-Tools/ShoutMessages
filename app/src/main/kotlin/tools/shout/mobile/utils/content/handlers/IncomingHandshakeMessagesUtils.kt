package tools.shout.mobile.services.content.handlers

import android.content.Context
import android.util.Base64
import android.util.Base64.NO_WRAP
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.fossify.messages.extensions.config
import org.fossify.messages.extensions.encryptionUtils
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.keyDerivationUtils
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.outgoingHandshakeUtils
import org.fossify.messages.extensions.phoneNumberUtils
import org.fossify.messages.extensions.securePrefs
import org.fossify.messages.extensions.shoutSessionUtils
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.models.Message
import org.operatorfoundation.madh.Curve25519PrivateKey
import tools.shout.mobile.handshake.OOBImpl
import tools.shout.mobile.models.Session
import org.operatorfoundation.madh.Curve25519PublicKey
import org.operatorfoundation.madh.SessionIdentifier
import tools.shout.mobile.handshake.OOBVerificationCode
import tools.shout.mobile.utils.handshake.HANDSHAKE_DECLARATION_BYTE
import tools.shout.mobile.utils.handshake.HandshakeAcceptance
import tools.shout.mobile.utils.handshake.HandshakeCompletion
import tools.shout.mobile.utils.handshake.HandshakeInvitation
import tools.shout.mobile.utils.handshake.HandshakeMessage
import javax.crypto.spec.SecretKeySpec


enum class HandshakeStep(val byteValue: Byte) {
    INVITE(0x05),                          // ENQ
    ACCEPTANCE(0x06),                      // ACK
    COMPLETION(0x07)
}

// TODO: More zeroization and cleanup
// TODO: Instead of calculating the secret key when we send, calculate it ASAP and then clear it upon use.


class IncomingHandshakeMessagesUtils(val context: Context) {

    val secureSessionsDb = context.sessionsDb
    val securePrefs = context.securePrefs
    val phoneNumberUtils = context.phoneNumberUtils
    val shoutSessionUtils = context.shoutSessionUtils
    val keyAgreementUtils = context.keyAgreementUtils
    val keyDerivationUtils = context.keyDerivationUtils
    val outgoingHandshakeUtils = context.outgoingHandshakeUtils
    val encryptionUtils = context.encryptionUtils
    val loggingUtils = context.loggingUtils

    val coroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    val shouldUseEmojis: Boolean
        get() = context.config.useEmojiVerification


    // Starting point for incoming handshake messages

    suspend fun handleHandshakeSMS(message: Message, phoneNumber: String, senderName: String) {
        loggingUtils.secureLog("Received incoming handshake SMS from $phoneNumber")
        val standardizedPhoneNumber = phoneNumberUtils.standardizeIntoE164(phoneNumber)

        val bytes = Base64.decode(message.body, NO_WRAP)
        val category = HandshakeMessage.categorize(bytes) ?: throw Exception("Couldn't categorize handshake message")

//        deleteEncryptedSMSHandshakeMessage(message) // TODO: Enable gibberish cleanup

        var session: Session? = null
        session = secureSessionsDb.getSecureSessionWithPhoneNumber(standardizedPhoneNumber)

        when (category) {
            HandshakeStep.INVITE -> {
                val invitation = HandshakeInvitation.fromBytes(bytes) as HandshakeInvitation
                // No session yet.
                handleIncomingInvitation(invitation, standardizedPhoneNumber, senderName)
            }

            HandshakeStep.ACCEPTANCE -> {
                val acceptance = HandshakeAcceptance.fromBytes(bytes) as HandshakeAcceptance
                require(session != null) { "No session found for processing acceptance" }
                handleIncomingAcceptance(acceptance, session)
            }

            HandshakeStep.COMPLETION -> {
                val completion = HandshakeCompletion.fromBytes(bytes) as HandshakeCompletion
                require(session != null) { "No session found for processing completion" }
                handleIncomingCompletion(completion, session)
            }
        }
    }


    /**********************************************************************************
    // Begin: Handlers for different kinds of handshake strings that have just come in
     ***********************************************************************************/

    private suspend fun handleIncomingInvitation(invitation: HandshakeInvitation, phoneNumber: String, senderName: String) {
        var copyOfPrivateKey: ByteArray? = null
        var secret: ByteArray? = null
        var secretKey: ByteArray? = null

        try {
            loggingUtils.secureLog("Handling incoming invitation.")

            // Check for pre-existing session
            val session = secureSessionsDb.getSecureSessionWithPhoneNumber(phoneNumber)
            resetSessionIfExistsAlready(session)

            val sessionId = shoutSessionUtils.establishWithContact(false, phoneNumber, senderName)
            require(sessionId != null) { "We tried to create a shout session with $phoneNumber but no session came back" }

            copyOfPrivateKey = securePrefs.getLongtermLocalPrivateKey(sessionId).bytes.copyOf()
            secret = keyAgreementUtils.reachSecretAgreement(Curve25519PrivateKey(copyOfPrivateKey), invitation.publicKey)
            securePrefs.putSecret(secret, sessionId)
            // We keep the secret available for later OOB step.

            secretKey = keyDerivationUtils.deriveFromSecret(secret)
            securePrefs.putSecretHandshakeKey(secretKey, sessionId)

            session?.also {
                val updated = session.copy(

                    remoteSessionIdentifier = invitation.sessionIdentifier.bytes
                )
                secureSessionsDb.update(updated)
            }
        } catch (e: Exception) {
            throw e
        } finally {
            copyOfPrivateKey?.fill(0)
            secret?.fill(0)
            secretKey?.fill(0)
        }
    }

    private suspend fun handleIncomingAcceptance(acceptance: HandshakeAcceptance, session: Session) {
        var copyOfPrivateKey: Curve25519PrivateKey? = null
        var secret: ByteArray? = null
        var secretKey: ByteArray? = null

        try {
            require(session.id != null) { "Session ID was null" }
            loggingUtils.secureLog("Incoming acceptance: $acceptance")
            copyOfPrivateKey = Curve25519PrivateKey(securePrefs.getLongtermLocalPrivateKey(session.id).bytes.copyOf())

            secret = keyAgreementUtils.reachSecretAgreement(copyOfPrivateKey, acceptance.publicKey)
            secretKey = keyDerivationUtils.deriveFromSecret(secret)

            require(acceptance.encryptedKey != null) { "Could not find an encrypted ephemeral key in the acceptance that came in"}

            val decryptedKey = decryptEphemeralKey(acceptance.encryptedKey, secretKey)
            securePrefs.putRemoteEphemeralKey(decryptedKey.bytes, session.id)
            val updatedSession = updateSessionWithAcceptance(session, acceptance.sessionIdentifier)
            respondToAcceptanceByCompletingHandshake(updatedSession)  // TODO: Encrypt and send new ephemeral key.
        } catch (e: Exception) {
            throw e
        } finally {
            copyOfPrivateKey?.bytes?.fill(0)
            secret?.fill(0)
            // TODO: Clear secret handshake key
            // TODO: And how long do we need to hang on to the longterm keys before clearing?
        }
    }

    private suspend fun handleIncomingCompletion(completion: HandshakeCompletion, session: Session) {
        var copyOfPrivateKey: Curve25519PrivateKey? = null
        var secretKey: ByteArray? = null

        try {
            require(session.id != null) { "Session ID was null" }

            loggingUtils.secureLog("Incoming completion: $completion")
            copyOfPrivateKey = Curve25519PrivateKey(securePrefs.getLongtermLocalPrivateKey(session.id).bytes.copyOf())

            require(completion.encryptedKey != null) { "Couldn't find an encrypted remote ephemeral key in the completion that came in."}

            secretKey = securePrefs.getSharedHandshakeKey(session.id)
            val decryptedKey = decryptEphemeralKey(completion.encryptedKey, secretKey)
            securePrefs.putRemoteEphemeralKey(decryptedKey.bytes, session.id)
            session.also {
                val updated = session.copy(
                    remoteUserHasSentCompletion = true
                )
                secureSessionsDb.update(updated)
            }
        } catch (e: Exception) {
            throw e
        } finally {
            copyOfPrivateKey?.bytes?.fill(0)
            secretKey?.fill(0)
            // TODO: Clear secret handshake key
        }
    }

    private suspend fun updateSessionWithAcceptance(session: Session, remoteSessionIdentifier: SessionIdentifier): Session {
        session.remoteUserHasAccepted = true
        session.remoteSessionIdentifier = remoteSessionIdentifier.bytes
        updateSession(session)
        return session
    }

    private fun updateSessionWithCompletion(session: Session): Session {
        session.remoteUserHasSentCompletion = true
        updateSession(session)
        return session
    }

    // Begin: Inform UI of updates

    // TODO: Make sure there were not session updates that needed to wait until now
    // were handled in updateSessionForHandshakeMessageResult

    private fun respondToAcceptanceByCompletingHandshake(session: Session) {
        coroutineScope.launch(Dispatchers.IO) {
            outgoingHandshakeUtils.replyByCompletingHandshake(session)
        }
    }

    private fun onVerificationFailure(session: Session) {
        loggingUtils.secureLog("The public key failed authentication")
        val updatedSession = session.copy(
            hasFailedVerification = true
        )
        updateSession(updatedSession)
    }

    // Begin verification code

    suspend fun getVerificationCode(session: Session, isInviter: Boolean): OOBVerificationCode {
        require(session.id != null) { "We need a session ID to work with" }
        val localPublicKey = securePrefs.getLongtermLocalPublicKey(session.id)
        val remotePublicKey = securePrefs.getLongtermLocalPublicKey(session.id)

        val localSessionNonce = session.localSessionIdentifier
        val remoteSessionNonce = session.remoteSessionIdentifier

        val aliceSessionId = if (isInviter) {
            localSessionNonce
        } else {
            remoteSessionNonce
        }
        val bobSessionId = if (isInviter) {
            remoteSessionNonce
        } else {
            localSessionNonce
        }

        require(aliceSessionId != null) { "Alice's session nonce could not be found for OOB calculation" }
        require(bobSessionId != null) { "Bob's session nonce could not be found for OOB calculation" }

        val oobCalculation = OOBImpl.getOobCalculation(
            context = context,
            isInviter = isInviter,
            aliceSessionId = aliceSessionId,
            bobSessionId = bobSessionId,
            longTermIdentificationPublicKey = localPublicKey,
            incomingLongTermIdentificationPublicKey = remotePublicKey
        )

        if (shouldUseEmojis) {
            return OOBImpl.getVerificationCodeAsEmoji(oobCalculation, context)
        } else {
            return OOBImpl.getVerificationCodeAsDecimals(oobCalculation, context)
        }
    }

    fun isShoutHandshake(rawSmsText: String): Boolean {
        try {
            val potentialIdentifierBytes = Base64.decode(rawSmsText, NO_WRAP)
            if (potentialIdentifierBytes.first() != HANDSHAKE_DECLARATION_BYTE) {
                return false
            }
            val potentialHandshakeCategoryByte = potentialIdentifierBytes.get(1)
            val correctlyHasHandshakeCategoryByte =
                potentialHandshakeCategoryByte == HandshakeStep.INVITE.byteValue || potentialHandshakeCategoryByte == HandshakeStep.ACCEPTANCE.byteValue || potentialHandshakeCategoryByte == HandshakeStep.COMPLETION.byteValue
            return correctlyHasHandshakeCategoryByte
        } catch (e: Exception) {
            return false
        }
    }


    private fun updateSession(updated: Session) {
        secureSessionsDb.update(updated)
    }

    private suspend fun resetSessionIfExistsAlready(session: Session?) {
        if (session != null) {
            loggingUtils.secureLog("There was an old invitation already. Clearing it")
            shoutSessionUtils.clearOldSession(session)  // Simpler logic than before. TODO: Check for issues with this
        }
    }

    private fun decryptEphemeralKey(encrypted: ByteArray, key: ByteArray): Curve25519PublicKey {
        val aesKey = SecretKeySpec(key, "AES")
        return encryptionUtils.decryptEphemeralKey(encrypted, aesKey)
    }

}
