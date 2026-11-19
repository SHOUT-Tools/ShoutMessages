package tools.shout.mobile.services.content.handlers

import android.content.Context
import android.util.Base64
import android.util.Base64.NO_WRAP
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.fossify.messages.extensions.config
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.notificationUtils
import org.fossify.messages.extensions.outgoingHandshakeUtils
import org.fossify.messages.extensions.phoneNumberUtils
import org.fossify.messages.extensions.securePrefs
import org.fossify.messages.extensions.shoutSessionUtils
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.models.Message
import tools.shout.mobile.handshake.HandshakeEvent
import tools.shout.mobile.handshake.OOBImpl
import tools.shout.mobile.models.Session
import tools.shout.mobile.models.ShoutSessionId
import org.operatorfoundation.madh.Curve25519PublicKey
import org.operatorfoundation.madh.SessionIdentifier
import tools.shout.mobile.handshake.OOBVerificationCode
import tools.shout.mobile.utils.handshake.HANDSHAKE_DECLARATION_BYTE
import tools.shout.mobile.utils.handshake.HandshakeAcceptance
import tools.shout.mobile.utils.handshake.HandshakeCompletion
import tools.shout.mobile.utils.handshake.HandshakeInvitation
import tools.shout.mobile.utils.handshake.HandshakeMessage


enum class HandshakeStep(val byteValue: Byte) {
    INVITE(0x05),                          // ENQ
    ACCEPTANCE(0x06),                      // ACK
    COMPLETION(0x07)
}

class IncomingHandshakeMessagesUtils(val context: Context) {

    val notificationUtils = context.notificationUtils
    val secureSessionsDb = context.sessionsDb
    val securePrefs = context.securePrefs
    val phoneNumberUtils = context.phoneNumberUtils
    val shoutSessionUtils = context.shoutSessionUtils
    val keyAgreementUtils = context.keyAgreementUtils
    val outgoingHandshakeUtils = context.outgoingHandshakeUtils
    val loggingUtils = context.loggingUtils

    val coroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    val shouldUseEmojis: Boolean
        get() = context.config.useEmojiVerification


    // Starting point for incoming handshake messages

    suspend fun handleHandshakeSMS(message: Message, phoneNumber: String, senderName: String) {
        loggingUtils.secureLog("Received incoming handshake SMS from $phoneNumber")
        val bytes = Base64.decode(message.body, NO_WRAP)
        val category = HandshakeMessage.categorize(bytes) ?: throw Exception("Couldn't categorize handshake message")

        deleteEncryptedSMSHandshakeMessage(message) // TODO: Enable gibberish cleanup

        var session: Session? = null
        var sessionIdentifier: SessionIdentifier? = null

        session = secureSessionsDb.getSecureSessionWithPhoneNumber(phoneNumber)
        session?.localSessionIdentifier?.also {
            sessionIdentifier = SessionIdentifier(it)
        }

        when (category) {
            HandshakeStep.INVITE -> {
                val invitation = HandshakeInvitation.fromBytes(bytes) as HandshakeInvitation
                // No session yet.
                handleIncomingInvitation(invitation, phoneNumber, senderName)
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

        loggingUtils.secureLog("Handling incoming invitation.")
        val standardizedPhoneNumber = phoneNumberUtils.standardizeIntoE164(phoneNumber)
        val existingSession = secureSessionsDb.getSecureSessionWithPhoneNumber(standardizedPhoneNumber)
        if (existingSession != null) {
            loggingUtils.secureLog("There was an old invitation already.")
            shoutSessionUtils.clearOldSessionAndBeginNewOne(false, existingSession)
        }
        val newSessionId = shoutSessionUtils.establishWithContact(false, standardizedPhoneNumber, senderName)
        require(newSessionId != null) { "We tried to create a shout session with $phoneNumber but no session came back" }
//        notifyUserOfInvitation(message, phoneNumber, newSessionId, name) // with notification action for entering handshake activity

    }

    /**
     * Handle the event in which a public key comes in, along with session identifier.
     */
    private suspend fun handleIncomingAcceptance(acceptance: HandshakeAcceptance, session: Session) {
        loggingUtils.secureLog("Incoming acceptance: $acceptance")
        stashRemoteKey(acceptance.publicKey, session)
        decryptAndStashIncomingEphemeralKey(acceptance.publicKey, acceptance.encryptedEphemeralKey, session)

        // TODO: Cleaner format for session updates.

        val updatedSession = updateSessionWithAcceptance(session, acceptance.sessionIdentifier)

        onAcceptanceCameIn(updatedSession)
    }

    private suspend fun handleIncomingCompletion(completion: HandshakeCompletion, session: Session) {
        TODO("Implement completion...vaguely based on the above")
    }

    private fun updateSessionWithAcceptance(session: Session, remoteSessionIdentifier: SessionIdentifier): Session {
        session.remoteUserHasAccepted = true
        session.remoteSessionIdentifier = remoteSessionIdentifier.bytes
        secureSessionsDb.update(session)
        return session
    }

    private fun updateSessionWithCompletion(session: Session): Session {

    }

    private fun notifyUserOfInvitation(message: HandshakeInvitation, phoneNumber: String, sessionId: ShoutSessionId, name: String) {
        notificationUtils.notifyUserOfInvitationToShout(
            message,
            phoneNumber,
            name,
            sessionId
        )

    }

    // Begin: Inform UI of updates

    private fun onAcceptanceCameIn(session: Session) {
        val newEvent = HandshakeEvent.PublicKeyCameIn(session)
        updateSessionForHandshakeMessageResult(newEvent)
        coroutineScope.launch(Dispatchers.IO) {
            outgoingHandshakeUtils.replyWithCompletionOfHandshake(session)
        }
    }

    private fun onVerificationFailure(session: Session) {
        loggingUtils.secureLog("The public key failed authentication")
        val newEvent = HandshakeEvent.PublicKeyFailedVerification(session.id!!)
        updateSessionForHandshakeMessageResult(newEvent)
    }

    private fun updateSessionForHandshakeMessageResult(event: HandshakeEvent) {
        coroutineScope.launch(Dispatchers.IO) {
            shoutSessionUtils.updateDbForHandshakeThatCameIn(event)
        }

    }

    // Begin: Notifications

    // Begin: Bookkeeping of keys

    private fun stashRemoteKey(key: Curve25519PublicKey, session: Session) {
        val sessionId = session.id
        require(sessionId != null) { "Missing session ID while trying to stash remote key"}

        securePrefs.putLongtermRemotePublicKeyForConvo(key, sessionId)
    }

    private fun decryptAndStashIncomingEphemeralKey(remoteLongtermPublicKey: Curve25519PublicKey, encryptedKey: ByteArray?, session: Session) {
        require(encryptedKey != null) { "Encrypted key we expected was null" }

        // TODO: Do we pre-cache the shared secret that is then later used for OOB? It's ready to use, right?

    }

    // Begin verification code

    suspend fun getVerificationCode(session: Session, isInviter: Boolean): OOBVerificationCode {
        require(session.id != null) { "We need a session ID to work with"}
        val localPublicKey = securePrefs.getLongtermLocalPublicKey(session.id)
        val remotePublicKey = securePrefs.getLongtermRemotePublicKeyForConvo(session.id)

        val localSessionNonce = session.localSessionIdentifier
        val remoteSessionNonce = session.remoteSessionIdentifier

        val aliceSessionId = if (isInviter) { localSessionNonce } else { remoteSessionNonce }
        val bobSessionId = if (isInviter) { remoteSessionNonce } else { localSessionNonce }

        require(aliceSessionId != null) { "Alice's session nonce could not be found for OOB calculation"}
        require(bobSessionId != null) { "Bob's session nonce could not be found for OOB calculation"}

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
        }
        else {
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
            val correctlyHasHandshakeCategoryByte = potentialHandshakeCategoryByte == HandshakeStep.INVITE.byteValue || potentialHandshakeCategoryByte == HandshakeStep.ACCEPTANCE.byteValue || potentialHandshakeCategoryByte == HandshakeStep.COMPLETION.byteValue
            return correctlyHasHandshakeCategoryByte
        }
        catch(e: Exception) {
            return false
        }
    }

    suspend fun deleteEncryptedSMSHandshakeMessage(message: Message) {
//        context.deleteMessage(message.id, false)
    }

}
