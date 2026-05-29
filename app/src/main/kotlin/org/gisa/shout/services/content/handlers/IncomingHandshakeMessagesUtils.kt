package org.gisa.shout.services.content.handlers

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
import org.fossify.messages.helpers.refreshMessages
import org.fossify.messages.models.Message
import org.gisa.shout.handshake.HandshakeEvent
import org.gisa.shout.handshake.OOBImpl
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.services.codec.models.ShoutEncodableHandshakeMessage
import org.operatorfoundation.madh.Curve25519PublicKey
import org.operatorfoundation.madh.SessionIdentifier
import kotlin.math.log


enum class ShoutHandshakeCode(val byteValue: Byte) {
    INVITE_TO_SHOUT(0x49),                          // "I"
    OFFER_PUBLIC_KEY(0x50)                          // "P"
}

const val HANDSHAKE_DECLARATION_BYTE: Byte = 0x48              // "H"


const val SHOULD_VERIFY_INVITATION_HASH = true

// TODO: Resync, retry


class IncomingHandshakeMessagesUtils(val context: Context): IDecryptedContentHandler {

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

    suspend fun handleHandshakeSMS(message: Message, phoneNumber: String) {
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
            is ShoutEncodableHandshakeMessage.InvitationToShout ->  handleIncomingInvitation(decoded, phoneNumber)
            is ShoutEncodableHandshakeMessage.OfferPublicKeyAndSessionIdentifier -> handleIncomingPublicKey(decoded, shoutSession!!)
            null -> throw Exception("Could not categorize incoming encoded handshake step")
        }
    }


    /**********************************************************************************
    // Begin: Handlers for different kinds of handshake strings that have just come in
    ***********************************************************************************/

    // They have sent us a hash of their public key that we will use later to authenticate the whole public key.
    private suspend fun handleIncomingInvitation(message: ShoutEncodableHandshakeMessage.InvitationToShout, phoneNumber: String) {
        loggingUtils.log("Handling incoming invitation.")
        val invitationHash = message.invitationHash
        val standardizedPhoneNumber = phoneNumberUtils.standardizeIntoE164(phoneNumber) // TODO: Check if necessary
        val existingSession = shoutSessionsDb.getShoutSessionWithPhoneNumber(standardizedPhoneNumber)
        if (existingSession != null) {
            loggingUtils.log("There was an old invitation already.")
            shoutSessionUtils.clearOldSessionAndBeginNewOne(false, existingSession, invitationHash)
        }
        val newSessionId = shoutSessionUtils.establishWithContact(false, standardizedPhoneNumber, invitationHash)
        require(newSessionId != null) { "We tried to create a shout session with $phoneNumber but no session came back" }

//        val name = standardizedPhoneNumber // TODO: Try to get actual name from Contacts
//        notifyUserOfInvitation(message, phoneNumber, newSessionId, name) // with notification action for entering handshake activity

    }

    /**
     * Handle the event in which a public key comes in, along with session identifier.
     */
    private suspend fun handleIncomingPublicKey(message: ShoutEncodableHandshakeMessage.OfferPublicKeyAndSessionIdentifier, shoutSession: ShoutSession) {
        val bytes = message.key.bytes.contentToString()
        loggingUtils.log("Incoming public key: $bytes")

        stashRemoteKey(message.key, shoutSession)
        val updatedSession = updateSessionWithPublicKeyCameIn(shoutSession, message.sessionIdentifier)
        if (shoutSession.isInvitee) {
            if (SHOULD_VERIFY_INVITATION_HASH) {
                if (verifyInvitersPublicKeyMatchesInvitation(shoutSession.invitationHash, message.key)) {
                    onPublicKeyCameIn(updatedSession)
                }
                else {
                    loggingUtils.log("The public key failed to match the initial invitation hash.")
                    onVerificationFailure(updatedSession)
                }
            }
            else {
                onPublicKeyCameIn(updatedSession)
            }

        }

        if (shoutSession.isInviter) {
            onPublicKeyCameIn(updatedSession)
        }

    }

    private fun verifyInvitersPublicKeyMatchesInvitation(originalHash: ByteArray?, key: Curve25519PublicKey): Boolean {
        try {
            require(originalHash != null) { "We didn't have an invitation hash to verify against the public key"}

            val newHash = keyAgreementUtils.hashPublicKeyForVerification(key)
            return newHash.contentEquals(originalHash)
        }
        catch(e: Exception) {
            throw e
        }
    }

    private suspend fun updateSessionWithPublicKeyCameIn(shoutSession: ShoutSession, remoteSessionNonce: SessionIdentifier): ShoutSession {
        val session = shoutSessionsDb.getShoutSession(shoutSession.id!!) ?: shoutSession

        session.remoteUserHasSentPublicKey = true
        session.remoteSessionNonce = remoteSessionNonce.bytes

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

    private fun onPublicKeyCameIn(session: ShoutSession) {
        val newEvent = HandshakeEvent.PublicKeyCameIn(session)
        updateSessionForHandshakeMessageResult(newEvent)
        coroutineScope.launch(Dispatchers.IO) {
            outgoingHandshakeUtils.replyIfNeeded(session)
        }
    }

    private fun onVerificationFailure(session: ShoutSession) {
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

    private fun stashRemoteKey(key: Curve25519PublicKey, shoutSession: ShoutSession) {
        val sessionId = shoutSession.id
        require(sessionId != null) { "Missing session ID while trying to stash remote key"}

        securePrefs.putLongtermRemotePublicKeyForConvo(key, sessionId)
    }


    // Begin verification code

    fun getVerificationCode(session: ShoutSession, isInviter: Boolean): String {
        require(session.id != null) { "We need a session ID to work with"}
        val localPublicKey = securePrefs.getLongtermLocalPublicKeyForConvo(session.id)
        val remotePublicKey = securePrefs.getLongtermRemotePublicKeyForConvo(session.id)

        val localSessionNonce = session.localSessionNonce
        val remoteSessionNonce = session.remoteSessionNonce

        val aliceSessionNonce = if (isInviter) { localSessionNonce } else { remoteSessionNonce }
        val bobSessionNonce = if (isInviter) { remoteSessionNonce } else { localSessionNonce }

        require(aliceSessionNonce != null) { "Alice's session nonce could not be found for OOB calculation"}
        require(bobSessionNonce != null) { "Bob's session nonce could not be found for OOB calculation"}

//        val alicePublicKey = if (isInviter) { localPublicKey } else { remotePublicKey }
//        val bobPublicKey = if (isInviter) { remotePublicKey } else { localPublicKey }

        val oobCalculation = OOBImpl.getOobCalculation(
            context = context,
            isInviter = isInviter,
            aliceSessionNonce = aliceSessionNonce,
            bobSessionNonce = bobSessionNonce,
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
            val potentialIdentifierBytes = Base64.decode(rawSmsText, Base64.NO_WRAP)
            if (potentialIdentifierBytes.first() != HANDSHAKE_DECLARATION_BYTE) {
                loggingUtils.log("This can't be a handshake because it has no handshake declaration byte")
                return false
            }
            val potentialHandshakeCategoryByte = potentialIdentifierBytes.get(1)
            val correctlyHasHandshakeCategoryByte = potentialHandshakeCategoryByte == ShoutHandshakeCode.INVITE_TO_SHOUT.byteValue || potentialHandshakeCategoryByte == ShoutHandshakeCode.OFFER_PUBLIC_KEY.byteValue
            if (correctlyHasHandshakeCategoryByte) {
                loggingUtils.log("Valid Shout handshake with identifier and category")
            }
            else {
                loggingUtils.log("Not identified as a handshake, because no category byte.")
            }
            return correctlyHasHandshakeCategoryByte
        }
        catch(e: Exception) {
            loggingUtils.log("Not recognized as Shout handshake")
            return false
        }
    }

    suspend fun deleteEncryptedSMSHandshakeMessage(message: Message) {
//        context.deleteMessage(message.id, false)
    }

}
