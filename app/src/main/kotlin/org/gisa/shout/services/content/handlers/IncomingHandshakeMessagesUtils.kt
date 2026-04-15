package org.gisa.shout.services.content.handlers

import android.content.Context
import android.util.Base64
import android.util.Base64.NO_WRAP
import android.util.Log
import org.fossify.commons.extensions.toast
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.notificationUtils
import org.fossify.messages.extensions.phoneNumberUtils
import org.fossify.messages.extensions.securePrefs
import org.fossify.messages.extensions.shoutSessionUtils
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.helpers.refreshMessages
import org.gisa.shout.handshake.HandshakeEvent
import org.gisa.shout.handshake.OOBImpl
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.services.codec.models.ShoutEncodableHandshakeMessage
import org.greenrobot.eventbus.EventBus
import org.operatorfoundation.madh.Curve25519PublicKey
import org.operatorfoundation.madh.SessionIdentifier


enum class ShoutHandshakeCode(val byteValue: Byte) {
    INVITE_TO_SHOUT(0x49),                          // "I"
    OFFER_PUBLIC_KEY(0x50)                          // "P"
}

const val HANDSHAKE_DECLARATION_BYTE: Byte = 0x48              // "H"



// TODO: Resync, retry


class IncomingHandshakeMessagesUtils(val context: Context): IDecryptedContentHandler {

    val handshakeKeyUtils = context.keyAgreementUtils
    val notificationUtils = context.notificationUtils
    val shoutSessionsDb = context.sessionsDb
    val securePrefs = context.securePrefs
    val phoneNumberUtils = context.phoneNumberUtils
    val shoutSessionUtils = context.shoutSessionUtils
    val loggingUtils = context.loggingUtils
    val keyAgreementUtils = context.keyAgreementUtils

    // Starting point for incoming handshake messages

    suspend fun handleHandshakeSMS(body: String, phoneNumber: String) {
        val bytes = Base64.decode(body, NO_WRAP)
        val decoded = ShoutEncodableHandshakeMessage.decodeIncomingHandshakePayload(bytes)

        val shoutSession = shoutSessionsDb.getShoutSessionWithPhoneNumber(phoneNumber)

        if (decoded !is ShoutEncodableHandshakeMessage.InvitationToShout) {
            require(shoutSession?.id != null) { throw Error("Couldn't find the session ID needed to handle a handshake message") }
        }

        loggingUtils.logHandshake("Received incoming handshake event: $decoded")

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
        val invitationHash = message.invitationHash
        val standardizedPhoneNumber = phoneNumberUtils.standardizeIntoE164(phoneNumber) // TODO: Check if necessary
        val existingSession = shoutSessionsDb.getShoutSessionWithPhoneNumber(standardizedPhoneNumber)
        if (existingSession != null) {
            shoutSessionUtils.clearOldSessionAndBeginNewOne(false, phoneNumber, existingSession.id, invitationHash)
        }
        val newSessionId = shoutSessionUtils.establishWithContact(false, standardizedPhoneNumber, invitationHash)
        require(newSessionId != null) { "We tried to create a shout session with $phoneNumber but no session came back" }

        refreshMessages()

//        val name = standardizedPhoneNumber // TODO: Try to get actual name from Contacts
//        notifyUserOfInvitation(message, phoneNumber, newSessionId, name) // with notification action for entering handshake activity

        loggingUtils.logHandshake("Received invitation.")
    }

    /**
     * Handle the event in which a public key comes in, along with session identifier.
     */
    private suspend fun handleIncomingPublicKey(message: ShoutEncodableHandshakeMessage.OfferPublicKeyAndSessionIdentifier, shoutSession: ShoutSession) {
        stashRemoteKeyAndAgreeOnSecret(message.key, shoutSession)
        val updatedSession = updateSessionWithPublicKeyCameIn(shoutSession, message.sessionIdentifier)
        loggingUtils.logHandshake("Received public key and session identifier.")
        if (shoutSession.isInvitee()) {
            if (verifyInvitersPublicKeyMatchesInvitation(shoutSession.invitationHash, message.key)) {
                postPublicKeyCameIn(updatedSession)
            }
            else {
                postVerificationFailure(updatedSession)
            }
        }

        if (shoutSession.isInviter()) {
            postPublicKeyCameIn(updatedSession)
        }

    }

    private fun verifyInvitersPublicKeyMatchesInvitation(hash: String?, key: Curve25519PublicKey): Boolean {
        try {
            require(hash != null) { "We didn't have an invitation hash to verify against the public key"}

            val originalHash = Base64.decode(hash, Base64.NO_WRAP)
            val newHash = keyAgreementUtils.hashPublicKeyForVerification(key)

            return newHash.contentEquals(originalHash)
        }
        catch(e: Exception) {
            e.message?.also {
                Log.d("SHOUT", it)
            }
            return false
        }
    }

    private suspend fun updateSessionWithPublicKeyCameIn(shoutSession: ShoutSession, remoteIdentifier: SessionIdentifier): ShoutSession {
        val session = shoutSessionsDb.getShoutSession(shoutSession.id!!) ?: shoutSession
        val remoteIdentifierBase64 = Base64.encodeToString(remoteIdentifier.bytes, Base64.NO_WRAP)

        session.remoteUserHasSentPublicKey = true
        session.remoteSessionidentifier = remoteIdentifierBase64

        shoutSessionsDb.insertOrUpdate(session)
        return session
    }

    // TODO: Think about how to handle situations where there is already a handshake in progress.

    private fun notifyUserOfInvitation(message: ShoutEncodableHandshakeMessage.InvitationToShout, phoneNumber: String, sessionId: ShoutSessionId, name: String) {
        loggingUtils.logHandshake("Notifying user of invitation to Shout")
        notificationUtils.notifyUserOfInvitationToShout(
            message,
            phoneNumber,
            name,
            sessionId
        )

    }

    // Begin: Inform UI of updates

    private fun postPublicKeyCameIn(session: ShoutSession) {
        val newEvent = HandshakeEvent.PublicKeyCameIn(session)
        context.toast("A public key came in.")
        postToEventBus(newEvent)
    }

    private fun postVerificationFailure(session: ShoutSession) {
        val newEvent = HandshakeEvent.PublicKeyFailedVerification(session.id!!)
        loggingUtils.logHandshake("The public key failed authentication")
        context.toast("The public key failed authentication")
        postToEventBus(newEvent)
    }

    private fun postToEventBus(event: HandshakeEvent) {
        EventBus.getDefault().post(event)
    }


    // Begin: Notifications


    // Begin: Bookkeeping of keys

    private fun stashRemoteKeyAndAgreeOnSecret(key: Curve25519PublicKey, shoutSession: ShoutSession) {
        val sessionId = shoutSession.id
        require(sessionId != null) { "Missing session ID while trying to stash remote key"}

        securePrefs.putLongtermRemotePublicKeyForConvo(key, sessionId)
        combineRemoteAndLocalKeysIntoSharedSecret(key, sessionId)
    }


    private fun combineRemoteAndLocalKeysIntoSharedSecret(
        remotePublicKey: Curve25519PublicKey,
        shoutSessionId: ShoutSessionId,
    ) {
        val messageKey = handshakeKeyUtils.combineKeysIntoSharedSecret(
            remotePublicKey, shoutSessionId)
        if (messageKey == null) {
            throw Error("Trouble combining keys into shared secret")
        } else {
            securePrefs.putLatestMessageKey(messageKey, shoutSessionId)
        }
    }

    // Begin: Edge cases

    private fun returnToExistingHandshakeUI(message: ShoutEncodableHandshakeMessage, session: ShoutSession, phoneNumber: String) {
        TODO("Return to existing handshake")
    }


    private fun handleRedundantHandshake(message: ShoutEncodableHandshakeMessage.InvitationToShout, session: ShoutSession, phoneNumber: String) {
        loggingUtils.logHandshake("Warning: We received an invite to start a Shout relationship, but we already had one. It might be a repeat.")
        if (session.localUserIsInviter) {
            loggingUtils.logHandshake("Warning: We initiated a handshake but now the other party is trying to initiate.")
            // TODO: Work out situation with both parties trying to be Alice. Do we defer to the other user?
            return
        }
        returnToExistingHandshakeUI(message, session, phoneNumber)
    }

    // Begin verification code

    fun getVerificationCode(session: ShoutSession, isInviter: Boolean): String {
        require(session.id != null) { "We need a session ID to work with"}
        val localPublicKey = securePrefs.getLongtermLocalPublicKeyForConvo(session.id)
        val remotePublicKey = securePrefs.getLongtermRemotePublicKeyForConvo(session.id)

        val localSessionIdentifierBase64 = session.localSessionIdentifier
        val remoteSessionIdentifierBase64 = session.remoteSessionidentifier

        require(localSessionIdentifierBase64 != null) { "Missing the local session identifier" }
        require(remoteSessionIdentifierBase64 != null) { "Missing the remote session identifier" }

        val localSessionIdentifier = Base64.decode(localSessionIdentifierBase64, Base64.NO_WRAP)
        val remoteSessionIdentifier = Base64.decode(remoteSessionIdentifierBase64, Base64.NO_WRAP)

        val aliceSessionIdentifier = if (isInviter) { localSessionIdentifier } else { remoteSessionIdentifier }
        val bobSessionIdentifier = if (isInviter) { remoteSessionIdentifier } else { localSessionIdentifier }

        val calculation = OOBImpl.getOobCalculation(
            context = context,
            isInviter = isInviter,
            aliceSessionIdentifier = aliceSessionIdentifier,
            bobSessionIdentifier = bobSessionIdentifier,
            longTermIdentificationPublicKey = localPublicKey,
            incomingLongTermIdentificationPublicKey = remotePublicKey
        )

        return OOBImpl.getEmojis(calculation)
    }

    fun isShoutHandshake(rawSmsText: String): Boolean {
        try {
            val potentialIdentifierBytes = Base64.decode(rawSmsText, Base64.NO_WRAP)
            if (potentialIdentifierBytes.first() != HANDSHAKE_DECLARATION_BYTE) {
                return false
            }
            val potentialHandshakeCategoryByte = potentialIdentifierBytes.get(1)
            return potentialHandshakeCategoryByte == ShoutHandshakeCode.INVITE_TO_SHOUT.byteValue || potentialHandshakeCategoryByte == ShoutHandshakeCode.OFFER_PUBLIC_KEY.byteValue
        }
        catch(e: Exception) {
            return false
        }
    }

}
