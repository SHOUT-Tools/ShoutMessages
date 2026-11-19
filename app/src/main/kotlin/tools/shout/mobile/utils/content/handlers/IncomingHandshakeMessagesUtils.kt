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
import tools.shout.mobile.models.SecureSession
import tools.shout.mobile.models.ShoutSessionId
import tools.shout.mobile.utils.codec.models.ShoutEncodableHandshakeMessage
import org.operatorfoundation.madh.Curve25519PublicKey
import org.operatorfoundation.madh.SessionIdentifier
import tools.shout.mobile.handshake.OOBVerificationCode
import tools.shout.mobile.utils.handshake.HANDSHAKE_DECLARATION_BYTE


enum class HandshakeStep(val byteValue: Byte) {
    INVITE(0x05),                          // "ENQ"
    ACCEPTANCE(0x06),                      // "ACK"
    COMPLETION(0x07)
}

class IncomingHandshakeMessagesUtils(val context: Context) {

    val notificationUtils = context.notificationUtils
    val shoutSessionsDb = context.sessionsDb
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
        val decoded = ShoutEncodableHandshakeMessage.decodeIncomingHandshakePayload(bytes)

        deleteEncryptedSMSHandshakeMessage(message)

        val shoutSession = shoutSessionsDb.getShoutSessionWithPhoneNumber(phoneNumber)

        if (decoded !is ShoutEncodableHandshakeMessage.InvitationToShout) {
            require(shoutSession?.id != null) {
                throw Error("Couldn't find the session ID needed to handle a handshake message")
            }
        }

        when (decoded) {
            is ShoutEncodableHandshakeMessage.InvitationToShout ->  handleIncomingInvitation(decoded, phoneNumber, shoutSession?.senderName ?: "Unknown sender")
            is ShoutEncodableHandshakeMessage.OfferPublicKeyAndSessionIdentifier -> handleIncomingPublicKey(decoded, shoutSession!!)
            null -> throw Exception("Could not categorize incoming encoded handshake step")
        }
    }


    /**********************************************************************************
    // Begin: Handlers for different kinds of handshake strings that have just come in
    ***********************************************************************************/

    private suspend fun handleIncomingInvitation(message: ShoutEncodableHandshakeMessage.InvitationToShout, phoneNumber: String, senderName: String) {
        loggingUtils.secureLog("Handling incoming invitation.")
        val invitationHash = message.invitationHash
        val standardizedPhoneNumber = phoneNumberUtils.standardizeIntoE164(phoneNumber)
        val existingSession = shoutSessionsDb.getShoutSessionWithPhoneNumber(standardizedPhoneNumber)
        if (existingSession != null) {
            loggingUtils.secureLog("There was an old invitation already.")
            shoutSessionUtils.clearOldSessionAndBeginNewOne(false, existingSession, invitationHash)
        }
        val newSessionId = shoutSessionUtils.establishWithContact(false, standardizedPhoneNumber, senderName, invitationHash)
        require(newSessionId != null) { "We tried to create a shout session with $phoneNumber but no session came back" }

//        notifyUserOfInvitation(message, phoneNumber, newSessionId, name) // with notification action for entering handshake activity

    }

    /**
     * Handle the event in which a public key comes in, along with session identifier.
     */
    private suspend fun handleIncomingPublicKey(message: ShoutEncodableHandshakeMessage.OfferPublicKeyAndSessionIdentifier, secureSession: SecureSession) {
        val bytes = message.key.bytes.contentToString()
        loggingUtils.secureLog("Incoming public key: $bytes")

        stashRemoteKey(message.key, secureSession)
        val updatedSession = updateSessionWithPublicKeyCameIn(secureSession, message.sessionIdentifier)
        onPublicKeyCameIn(updatedSession)

        if (secureSession.isInviter) {
            onPublicKeyCameIn(updatedSession)
        }

    }

    private fun updateSessionWithPublicKeyCameIn(secureSession: SecureSession, remoteSessionNonce: SessionIdentifier): SecureSession {
        val session = shoutSessionsDb.getShoutSession(secureSession.id!!) ?: secureSession

        session.remoteUserHasAccepted = true
        session.remoteSessionId = remoteSessionNonce.bytes

        shoutSessionsDb.update(session)
        return session
    }

    private fun notifyUserOfInvitation(message: ShoutEncodableHandshakeMessage.InvitationToShout, phoneNumber: String, sessionId: ShoutSessionId, name: String) {
        notificationUtils.notifyUserOfInvitationToShout(
            message,
            phoneNumber,
            name,
            sessionId
        )

    }

    // Begin: Inform UI of updates

    private fun onPublicKeyCameIn(session: SecureSession) {
        val newEvent = HandshakeEvent.PublicKeyCameIn(session)
        updateSessionForHandshakeMessageResult(newEvent)
        coroutineScope.launch(Dispatchers.IO) {
            outgoingHandshakeUtils.replyIfNeeded(session)
        }
    }

    private fun onVerificationFailure(session: SecureSession) {
        loggingUtils.secureLog("The public key failed authentication")
        val newEvent = HandshakeEvent.PublicKeyFailedVerification(session.id!!)
        updateSessionForHandshakeMessageResult(newEvent)
    }

    private fun updateSessionForHandshakeMessageResult(event: HandshakeEvent) {
        coroutineScope.launch(Dispatchers.IO) {
            shoutSessionUtils.updateSessionForEvent(event)
        }

    }

    // Begin: Notifications

    // Begin: Bookkeeping of keys

    private fun stashRemoteKey(key: Curve25519PublicKey, secureSession: SecureSession) {
        val sessionId = secureSession.id
        require(sessionId != null) { "Missing session ID while trying to stash remote key"}

        securePrefs.putLongtermRemotePublicKeyForConvo(key, sessionId)
    }


    // Begin verification code

    suspend fun getVerificationCode(session: SecureSession, isInviter: Boolean): OOBVerificationCode {
        require(session.id != null) { "We need a session ID to work with"}
        val localPublicKey = securePrefs.getLongtermLocalPublicKeyForConvo(session.id)
        val remotePublicKey = securePrefs.getLongtermRemotePublicKeyForConvo(session.id)

        val localSessionNonce = session.localSessionId
        val remoteSessionNonce = session.remoteSessionId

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
