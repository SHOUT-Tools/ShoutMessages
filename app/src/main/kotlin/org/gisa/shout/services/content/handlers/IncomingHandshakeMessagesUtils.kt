package org.gisa.shout.services.content.handlers

import android.content.Context
import android.content.Intent
import android.content.Intent.EXTRA_PHONE_NUMBER
import android.util.Base64
import android.util.Base64.NO_WRAP
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.activities.shout.NewHandshakeActivity
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.notificationUtils
import org.fossify.messages.extensions.securePrefs
import org.fossify.messages.extensions.shoutSessionsDb
import org.gisa.shout.Constants
import org.gisa.shout.Constants.EXTRA_IS_INVITING_PARTY
import org.gisa.shout.Constants.HANDSHAKE_EVENT_INCOMING_PUBLIC_KEY
import org.gisa.shout.UtilMisc
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.services.codec.models.ContentMeta
import org.gisa.shout.services.codec.models.ShoutEncodableHandshakeMessage
import java.security.PublicKey
import java.util.UUID


enum class ShoutHandshakeCode(val byteValue: Byte) {
    INVITE_TO_SHOUT(0x49),                          // "I", decimal 73
    ACCEPT_INVITATION_AND_OFFER_PUBLIC_KEY(0x41),   // "A", decimal 65
    RECIPROCATE_WITH_PUBLIC_KEY(0x52)               // "R", decimal 82
}


// TODO: Be sure that when someone agrees to an invitation, a session is created.
// TODO: Resync


class IncomingHandshakeMessagesUtils(val context: Context): IShoutDecryptHandler {

    val handshakeKeyUtils = context.keyAgreementUtils
    val notificationUtils = context.notificationUtils
    val shoutSessionsDb = context.shoutSessionsDb
    val securePrefs = context.securePrefs

    val isPrototypeMode = Constants.PROTOTYPE_MODE

    // Starting point for incoming handshake messages
    fun handleMessageBody(body: String, sessionId: ShoutSessionId, phoneNumber: String) {
        val bytes = Base64.decode(body, NO_WRAP)
        ensureBackgroundThread {
            val shoutSession = shoutSessionsDb.getShoutSession(sessionId)
            val handshakePayload = ContentMeta.unhitchFromPlainbytes(bytes)
            when (val message = ShoutEncodableHandshakeMessage.decode(handshakePayload)) {
                is ShoutEncodableHandshakeMessage.InvitationToShout -> handleIncomingInvitation(message, shoutSession, phoneNumber)
                is ShoutEncodableHandshakeMessage.AcceptShoutInvitationAndSharePublicKey -> handleAcceptanceFromOtherEnd(message, shoutSession, phoneNumber)
                is ShoutEncodableHandshakeMessage.CompleteHandshakeSharingOtherPublicKey -> handlePublicKeyFromInviter(message, shoutSession, phoneNumber)
                null -> throw Exception("Could not categorize incoming encoded handshake step")
            }
        }
    }

    // Begin: Handlers for different kinds of handshake strings that have just come in



    // They have sent us a hash of their public key that we will use later to authenticate the whole public key.
    private fun handleIncomingInvitation(message: ShoutEncodableHandshakeMessage.InvitationToShout, session: ShoutSession?, phoneNumber: String) {

        if (session != null) {
            handleRedundantHandshake(message, session, phoneNumber)
        }
        else {
            val newSession = invitedPartyEstablishesNewSession(
                invitationHash = message.invitationHash!!,
                phoneNumber = phoneNumber
            )
            val newId = newSession.id ?: throw Error("No session ID was available")
            notifyInvitee(message, phoneNumber, newId)

            // ^ This notification will handle the Intent, so we do not need to launch one here (unless we want the Activity to launch automatically)
        }
    }

    private fun handleRedundantHandshake(message: ShoutEncodableHandshakeMessage.InvitationToShout, session: ShoutSession, phoneNumber: String) {
        print("Warning: We received an invite to start a Shout relationship, but we already had one. It might be a repeat.")
        if (session.localUserIsInviter) {
            print("Warning: We initiated a handshake but now the other party is trying to initiate.")
            // TODO: Work out situation with both parties trying to be Alice. Do we defer to the other user?
            return
        }
        returnToExistingHandshakeUI(message, session, phoneNumber)
    }


    // They have sent us their public key and their session ID.
    private fun handleAcceptanceFromOtherEnd(message: ShoutEncodableHandshakeMessage.AcceptShoutInvitationAndSharePublicKey, shoutSession: ShoutSession?, phoneNumber: String) {
        if (shoutSession == null) {
            throw Exception("The other party accepted our invitation, but no Shout relationship was ready to manage this.")
        }
        if (shoutSession.localUserIsInviter) {
            stashRemoteKeyAndAgreeOnSecret(message.key, message.sessionId, shoutSession)

            // Remember, this intent is just to update the UI, not to worry about the data

            updateUIForPublicKeyArrival(phoneNumber, true)

        } else {
            throw Exception("The handshake is out of order. The Shout Relationship was not in a valid handshake state when the first public key came in.")
        }
        // queueReciprocatingWithOwnKey(shoutSession.id!!, shoutSession.phoneNumber)
    }


    private fun handlePublicKeyFromInviter(message: ShoutEncodableHandshakeMessage.CompleteHandshakeSharingOtherPublicKey, shoutSession: ShoutSession?, phoneNumber: String) {
        if (shoutSession == null) {
            throw Exception("No Shout relationship was ready when the other party reciprocated with a public key.")
        }
        if (!shoutSession.localUserIsInviter) {
            stashReciprocalKeyAndAgreeOnSecret(message.key, shoutSession.id!!)

            updateUIForPublicKeyArrival(phoneNumber, false)

        } else {
            throw Exception("The handshake is out of order. A reciprocating public key message came in, but we as the inviters are supposed to be the ones sending that.")
        }
    }

    // TODO: Have this happen after you click the intent
    private fun invitedPartyEstablishesNewSession(invitationHash: ByteArray, phoneNumber: String): ShoutSession {
        val publicKeyHashForAuthenticationLater = Base64.encodeToString(invitationHash, NO_WRAP)

        val newSessionUuid = UUID.randomUUID().toString()

        val newSession = ShoutSession(
            id = null,
            createdAt = UtilMisc.timestamp().toInt(),
            localUserIsInviter = false,
            invitationHash = publicKeyHashForAuthenticationLater,
            localSessionUuid = newSessionUuid,
            remoteSessionUuid = null,
            messageNumber = 0,
            phoneNumber = phoneNumber
        )
        return newSession
    }



    private fun notifyUserOfInvitation(message: ShoutEncodableHandshakeMessage.InvitationToShout, phoneNumber: String, sessionId: ShoutSessionId) {

        notificationUtils.notifyUserOfInvitationToShout(
            message,
            phoneNumber,
            sessionId
        )
    }

    // Begin: Inform UI of updates

    private fun updateUIForPublicKeyArrival(phoneNumber: String, isInvitingParty: Boolean) {
        startAcceptanceActivityWithIntent(HANDSHAKE_EVENT_INCOMING_PUBLIC_KEY, phoneNumber, isInvitingParty)
    }

    private fun startAcceptanceActivityWithIntent(newAction: String, phoneNumber: String, isInvitingParty: Boolean) {
        val newIntent = Intent(context, NewHandshakeActivity::class.java).apply {
            putExtra(EXTRA_IS_INVITING_PARTY, isInvitingParty)
            putExtra(EXTRA_PHONE_NUMBER, phoneNumber)
            action = newAction
        }
        context.startActivity(newIntent)
    }

    // Begin: Edge cases

    private fun returnToExistingHandshakeUI(message: ShoutEncodableHandshakeMessage, session: ShoutSession, phoneNumber: String) {
        TODO("Return to existing handshake")
    }

    // Begin: Notifications

    private fun notifyInvitee(message: ShoutEncodableHandshakeMessage.InvitationToShout, phoneNumber: String, sessionId: ShoutSessionId) {
        notifyUserOfInvitation(message, phoneNumber, sessionId) // with notification action for entering handshake activity
        // TODO: And also, likewise, show in the main activity UI that this contact on our list is now trying to start Shout?
    }

    // Begin: Establish new Shout session


    fun establishNewShoutSession(phoneNumber: String): ShoutSessionId {
        val newSessionId: ShoutSessionId?

        runBlocking(Dispatchers.IO) {
            newSessionId = ShoutSession.establishWithContact(context, phoneNumber)
        }

        return newSessionId ?: throw Error("Could not establish new shout session")
    }

    // Begin: Bookkeeping of keys

    private fun stashRemoteKeyAndAgreeOnSecret(key: PublicKey, incomingSessionId: UUID, shoutSession: ShoutSession) {
        if (shoutSession.remoteSessionUuid != null) {
            if (shoutSession.remoteSessionUuid != incomingSessionId.toString()) {
                throw Error("Tried to assign a session ID but there was a different one already")
            }
            print("Warning: The session ID was somehow assigned already but a repeated ID came in.")
        }
        combineRemoteAndLocalKeysIntoSharedSecret(key, shoutSession.id!!)
    }

    private fun stashReciprocalKeyAndAgreeOnSecret(remotePublicKey: PublicKey, ShoutSessionId: ShoutSessionId) {
        combineRemoteAndLocalKeysIntoSharedSecret(remotePublicKey, ShoutSessionId)
    }

    private fun combineRemoteAndLocalKeysIntoSharedSecret(remotePublicKey: PublicKey, ShoutSessionId: ShoutSessionId) {
        val localPrivateKey = securePrefs.getLongtermPrivatekeyForConvo(ShoutSessionId)
        val messageKey = handshakeKeyUtils.combineKeysIntoSharedSecret(localPrivateKey, remotePublicKey)
        if (messageKey == null) {
            throw Error("Trouble combining keys into shared secret")
        } else {
            securePrefs.putLatestMessageKey(messageKey, ShoutSessionId)
        }
    }



}
