package org.gisa.shout.services.content.handlers

import android.content.Context
import android.util.Base64
import android.util.Base64.NO_WRAP
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.notificationUtils
import org.fossify.messages.extensions.securePrefs
import org.fossify.messages.extensions.shoutSessionsDb
import org.gisa.shout.Constants
import org.gisa.shout.handshake.HandshakeUIEvent
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.services.codec.models.ContentMeta
import org.gisa.shout.services.codec.models.ShoutEncodableHandshakeMessage
import org.greenrobot.eventbus.EventBus
import java.security.PublicKey
import java.util.UUID


enum class ShoutHandshakeCode(val byteValue: Byte) {
    INVITE_TO_SHOUT(0x49),                          // "I", decimal 73
    ACCEPT_INVITATION_AND_OFFER_PUBLIC_KEY(0x41),   // "A", decimal 65
    RECIPROCATE_WITH_PUBLIC_KEY(0x52)               // "R", decimal 82
}


// TODO: Get contact name passed in, not just number. Or look up in DB
// TODO: Resync, retry


class IncomingHandshakeMessagesUtils(val context: Context): IShoutDecryptHandler {

    val handshakeKeyUtils = context.keyAgreementUtils
    val notificationUtils = context.notificationUtils
    val shoutSessionsDb = context.shoutSessionsDb
    val securePrefs = context.securePrefs
    val coroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob()) // Per https://stackoverflow.com/questions/68164790/how-to-get-coroutine-scope-in-lower-level-manager-class

    val isPrototypeMode = Constants.PROTOTYPE_MODE

    val handshakeEventBus: EventBus = EventBus
        .builder()
        .logNoSubscriberMessages(true)
        .sendNoSubscriberEvent(true)
        .build();

    // Starting point for incoming handshake messages
    // The sessionID is optional only if it is an initial invitation message
    fun handleMessageBody(body: String, sessionId: ShoutSessionId?, phoneNumber: String) {
        val bytes = Base64.decode(body, NO_WRAP)
        ensureBackgroundThread {
            val handshakePayload = ContentMeta.unhitchFromPlainbytes(bytes)
            val message = ShoutEncodableHandshakeMessage.decode(handshakePayload)
            var shoutSession: ShoutSession? = null

            if (!message is ShoutEncodableHandshakeMessage.InvitationToShout) {
                if (sessionId == null) { throw Error("Couldn't find the session ID needed to handle a handshake message") }
                runBlocking {
                    shoutSession = ShoutSession.attemptToFindExistingShoutSession(sessionId, phoneNumber, context)
                }
            }

            when (message) {
                is ShoutEncodableHandshakeMessage.InvitationToShout ->  handleIncomingInvitation(message, shoutSession, phoneNumber)
                is ShoutEncodableHandshakeMessage.AcceptShoutInvitationAndSharePublicKey -> handleAcceptanceFromOtherEnd(message, shoutSession, phoneNumber)
                is ShoutEncodableHandshakeMessage.CompleteHandshakeSharingOtherPublicKey -> handleCompletionOfHandshake(message, shoutSession, phoneNumber)
                null -> throw Exception("Could not categorize incoming encoded handshake step")
            }
        }
    }

    /**********************************************************************************
    // Begin: Handlers for different kinds of handshake strings that have just come in
    ***********************************************************************************/


    // They have sent us a hash of their public key that we will use later to authenticate the whole public key.
    private fun handleIncomingInvitation(message: ShoutEncodableHandshakeMessage.InvitationToShout, session: ShoutSession?, phoneNumber: String) {
        coroutineScope.launch {
            notifyInvitee(message, phoneNumber)
        }
    }


    /**
     * Handle the event in which a public key comes in
     */

    // For inviter: They have sent us their public key and their session ID.
    private fun handleAcceptanceFromOtherEnd(message: ShoutEncodableHandshakeMessage.AcceptShoutInvitationAndSharePublicKey, shoutSession: ShoutSession?, phoneNumber: String) {
        if (shoutSession == null) {
            throw Error("The other party accepted our invitation, but no Shout relationship was ready to manage this.")
        }

        coroutineScope.launch {
            if (shoutSession!!.localUserIsInviter) {
                stashRemoteKeyAndAgreeOnSecret(message.key, message.sessionId, shoutSession!!)
                postPublicKeyCameIn()
            } else {
                throw Exception("The handshake is out of order. The Shout Relationship was not in a valid handshake state when the first public key came in.")
            }
        }


    }

    // For invitee: They have sent us their public key
    private fun handleCompletionOfHandshake(message: ShoutEncodableHandshakeMessage.CompleteHandshakeSharingOtherPublicKey, shoutSession: ShoutSession?, phoneNumber: String) {
        if (shoutSession == null) {
            throw Exception("No Shout relationship was ready when the other party reciprocated with a public key.")
        }
        if (!shoutSession.localUserIsInviter) {
            stashReciprocalKeyAndAgreeOnSecret(message.key, shoutSession.id!!)
            postPublicKeyCameIn()
        } else {
            throw Exception("The handshake is out of order. A reciprocating public key message came in, but we as the inviters are supposed to be the ones sending that.")
        }
    }


    // TODO: Think about how to handle situations where there is already a handshake in progress.

    private fun notifyUserOfInvitation(message: ShoutEncodableHandshakeMessage.InvitationToShout, phoneNumber: String) {
        print("Notifying user of invitation to Shout")
        notificationUtils.notifyUserOfInvitationToShout(
            message,
            phoneNumber
        )

    }

    // Begin: Inform UI of updates

    private fun postInviteCameIn() {
        // TODO: Handle situation where you are already in some other handshake
        val newEvent = HandshakeUIEvent.InvitationCameIn()
        EventBus.getDefault().post(newEvent)
    }

    private fun postPublicKeyCameIn() {
        val newEvent = HandshakeUIEvent.PublicKeyCameIn()
        postToEventBus(newEvent)
    }


    // Begin: Notifications


    // TODO: Potentially take the user there automatically if they are not already in a handshake
    private fun notifyInvitee(message: ShoutEncodableHandshakeMessage.InvitationToShout, phoneNumber: String) {
        notifyUserOfInvitation(message, phoneNumber) // with notification action for entering handshake activity

    // TODO: And also, likewise, show in the main activity UI that this contact on our list is now trying to start Shout?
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

    // Begin: Edge cases

    private fun returnToExistingHandshakeUI(message: ShoutEncodableHandshakeMessage, session: ShoutSession, phoneNumber: String) {
        TODO("Return to existing handshake")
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

    private fun postToEventBus(event: HandshakeUIEvent) {
        handshakeEventBus.post(event)
    }
}
