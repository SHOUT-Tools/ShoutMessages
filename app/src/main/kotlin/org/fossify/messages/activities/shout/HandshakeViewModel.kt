package org.fossify.messages.activities.shout

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.fossify.messages.extensions.outgoingHandshakeUtils
import org.fossify.messages.extensions.shoutSessionsDb
import org.fossify.messages.interfaces.ShoutSessionsDao
import org.fossify.messages.messaging.MessagingUtils
import org.gisa.shout.Constants.HANDSHAKE_EVENT_INCOMING_INVITATION
import org.gisa.shout.Constants.HANDSHAKE_EVENT_INCOMING_PUBLIC_KEY
import org.gisa.shout.Constants.HANDSHAKE_EVENT_MESSAGE_FINISHED_SENDING
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.services.codec.models.HandshakeUIEvent
import org.gisa.shout.services.content.handlers.OutgoingHandshakeUtils
import org.gisa.shout.services.content.handlers.ShoutHandshakeCode
import org.gisa.shout.services.content.handlers.ShoutHandshakeEvent
import kotlin.math.ceil


typealias HandshakeButtonAction = (Context) -> Unit


data class HandshakeUiState (
    var headline: String? = null,
    var subheadline: String? = null,
    var blurb: String? = null,

    var progress: Int = 0,
    var isWaitingForOtherUser: Boolean = false,

    var buttonIsVisible: Boolean = true,
    var buttonAction:HandshakeButtonAction? = null,
    var isSending: Boolean = false,

    var hasFinishedHandshake: Boolean = false,
    var isVerifying: Boolean = false
)

// The three steps before we are done.
data class InvitationState(
    var haveInvited: Boolean = false,
    var haveBeenAccepted: Boolean = false,
    var haveSentPublicKey: Boolean = false
)

data class AcceptanceState(
    var haveSentPublicKey: Boolean = false,
    var haveAcceptedInvitation: Boolean = false
)

class HandshakeViewModel: ViewModel() {
    val MAX_RETRIES = 3     // TODO: #lowpriority implement

    var shoutSessionDb: ShoutSessionsDao? = null
    var outgoingHandshakeUtils: OutgoingHandshakeUtils? = null

    var isInvitingParty: Boolean? = null
    var progressStep = 0


    val buttonInvitationAction: (Context) -> Unit = { context: Context ->
        if (phoneNumber == null) { throw Error("No phone number was available when trying to send a handshake invitation") }

        viewModelScope.launch(Dispatchers.IO) {
            if (session != null) {
                deletePreexistingSession(session)  // TODO: Later we can resume and all of that jazz
            }

            if (session == null) {
                val newSessionId = ShoutSession.establishWithContact(context, phoneNumber!!) ?: throw Error("Could not create new session ID for invitation")
                session = getSession(newSessionId) ?: throw Error("Could not retrieve Shout session for handshake")
                sendInvitation()
                invitationState.haveInvited = true
            }
        }
    }

    val buttonAcceptingAction: (Context) -> Unit = { context: Context ->
        if (phoneNumber == null) { throw Error("No phone number was available when trying to send a handshake invitation") }

        acceptanceState.haveAcceptedInvitation = true

        viewModelScope.launch(Dispatchers.IO) {
            val newSessionId = ShoutSession.establishWithContact(context, phoneNumber!!) ?: throw Error("Could not create new session ID for invitation")
            session = getSession(newSessionId) ?: throw Error("Could not retrieve freshly created Shout session for handshake")
            sendPublicKey()
                acceptanceState.haveAcceptedInvitation = true
            }
    }

    private val initialUiStateForInviting = HandshakeUiState(
        headline="Invite someone to a private chat.",
        subheadline = "Invite",
        blurb="Press the button to invite to an encrypted Shout chat.",
        progress = 0,
        isWaitingForOtherUser = false,
        buttonAction = buttonInvitationAction,
        buttonIsVisible = true,
        isSending = false,
        hasFinishedHandshake = false
    )

    private val initialUiStateForAccepting = HandshakeUiState(
        headline="You have been invited to a private chat",
        subheadline = "Accept",
        blurb="Press the button to accept this invitation to an encrypted Shout chat.",
        progress = 0,
        isWaitingForOtherUser = false,
        buttonAction = buttonAcceptingAction,
        buttonIsVisible = true,
        isSending = false,
        hasFinishedHandshake = false
    )

    private val _uiState = MutableStateFlow(initialUiStateForInviting)

    val uiState: StateFlow<HandshakeUiState> = _uiState.asStateFlow()

    val invitationState = InvitationState()
    val acceptanceState = AcceptanceState()

    // From extras
    var name: String? = null
    var phoneNumber: String? = null
    var session: ShoutSession? = null

    fun setupFromExtras(
        name: String?,
        phoneNumber: String,
        sessionId: ShoutSessionId?,
        isInvitingParty: Boolean,
        context: Context
    ) {
        this.name = name
        this.phoneNumber = phoneNumber
        this.outgoingHandshakeUtils = context.outgoingHandshakeUtils

        this.isInvitingParty = isInvitingParty
        shoutSessionDb = context.shoutSessionsDb

        if (!isInvitingParty) {
            _uiState.value = initialUiStateForAccepting
        }
    }

    fun reset() {
        if (isInvitingParty!!) {
            _uiState.value = initialUiStateForInviting
        }
        else {
            _uiState.value = initialUiStateForAccepting
        }

        // TODO: Any needed viewModel resets
    }

    // Button actions
    fun sendInvitation() {
        incrementProgress()

        _uiState.update { currentState ->

            currentState.copy(
                subheadline = "Inviting",
                blurb = "Sending invite to Shout",
                buttonIsVisible = false,
                progress = getProgressPercentage(),
                isSending = true
            )
        }

        val sessionId = session?.id ?: throw Exception("No session ID was available when sending an invitation")
        val phone = phoneNumber ?: throw Exception("No phone number was available when sending an invitation")

        val handshakeEvent = ShoutHandshakeEvent.OutgoingHandshakeEvent(ShoutHandshakeCode.INVITE_TO_SHOUT, sessionId, phone)
        outgoingHandshakeUtils!!.dispatchHandshakeAction(handshakeEvent)
    }

    fun sendPublicKey() {
        incrementProgress()

        _uiState.update { currentState ->

            currentState.copy(
                subheadline = "Setting up",
                blurb = "Sharing your secret code.",
                buttonIsVisible = false,
                progress = getProgressPercentage(),
                isSending = true
            )
        }

        val sessionId = session?.id ?: throw Exception("No session ID was available when sending a public key")
        val phone = phoneNumber ?: throw Exception("No phone number was available when sending a public key")

        var handshakeEvent: ShoutHandshakeEvent?

        if (isInvitingParty!!) {
            handshakeEvent = ShoutHandshakeEvent.OutgoingHandshakeEvent(ShoutHandshakeCode.RECIPROCATE_WITH_PUBLIC_KEY, sessionId, phone)
        }
        else {
            handshakeEvent = ShoutHandshakeEvent.OutgoingHandshakeEvent(ShoutHandshakeCode.ACCEPT_INVITATION_AND_OFFER_PUBLIC_KEY, sessionId, phone)
        }
        outgoingHandshakeUtils!!.dispatchHandshakeAction(handshakeEvent)
    }

    fun handleIncomingEvent(action: String?, phoneNumber: String) {
        if (action == null) { return }

        if (isInvitingParty!!) {
            when(action) {
                HANDSHAKE_EVENT_INCOMING_INVITATION -> handleYouAreInvitingThemButTheyInvitedYou()
                HANDSHAKE_EVENT_MESSAGE_FINISHED_SENDING -> handleSMSMessageFinishedSending()
                else -> throw Exception("Inappropriate handshake event came in")
            }
        }
        else {
            when(action) {
                HANDSHAKE_EVENT_INCOMING_INVITATION -> handleIncomingRepeatInvitation()
                HANDSHAKE_EVENT_INCOMING_PUBLIC_KEY -> handleIncomingReciprocalPublicKey()
                HANDSHAKE_EVENT_MESSAGE_FINISHED_SENDING -> handleSMSMessageFinishedSending()
                else -> throw Exception("Inappropriate handshake event came in")
            }
        }

    }


    private fun handleIncomingAcceptanceOfInvite() {
        // We have received their public key and stashed it elsewhere in Utils. Now we are sending our public key.

        incrementProgress()

        if (!invitationState.haveBeenAccepted) {
            invitationState.haveBeenAccepted = true

            _uiState.update { currentState ->
                currentState.copy(
                    headline = "Setting up",
                    blurb = "We have their secret code and are sharing ours",
                    progress = getProgressPercentage(),
                    hasFinishedHandshake = false,
                    isSending = true,
                    isWaitingForOtherUser = false
                )
            }
            sendPublicKey()
        }
    }

    private fun handleIncomingReciprocalPublicKey() {
        incrementProgress()

        _uiState.update { currentState ->
            currentState.copy(
                hasFinishedHandshake = true,
                isWaitingForOtherUser = false
            )
        }
    }

    // Called from @Subscribe in activity
    fun handleSMSMessageFinishedSending() {
        // TODO: Do appropriate stuff here.

        incrementProgress()

        var isFinishedBool: Boolean? = null
        var isWaitingBool: Boolean? = null

        var newSubheadline: String = "New subheadline"
        var newBlurb: String = "New blurb"

        if (isInvitingParty!!) {
            if (invitationState.haveInvited && !invitationState.haveSentPublicKey) {
                newSubheadline = "Invitation Sent"
                newBlurb = "Waiting for them to reply."

                isFinishedBool = false
                isWaitingBool = true
            } else {
                newSubheadline = "All set."
                newBlurb = "Your secret code has been sent."
                isFinishedBool = true
                isWaitingBool = false
            }
        }
        else {
            newSubheadline = "Just one more thing"
            newBlurb = "You shared your secret code, now we just need theirs."
            // You have sent your public key. That is the only situation here
            isFinishedBool = true
            isWaitingBool = false
        }

        _uiState.update { currentState ->
            currentState.copy(
                subheadline = newSubheadline,
                blurb = newBlurb,
                progress = getProgressPercentage(),
                hasFinishedHandshake = isFinishedBool,
                isSending = false,
                isWaitingForOtherUser = isWaitingBool
            )
        }
    }

    // Potentially called from @Subscribe in activity
    fun handleSMSMessageWasRead() {

    }

    // Potentially called from @Subscribe in activity
    fun handleSMSMessageError() {

    }

    suspend fun getSession(sessionId: ShoutSessionId): ShoutSession? {
        return shoutSessionDb?.getShoutSession(sessionId)
    }

    fun getProgressPercentage(): Int {
        val maxSteps = 4.0
        val steps = progressStep.toFloat()
        val fraction = steps / maxSteps
        val percentageNumber = fraction * 100
        return ceil(percentageNumber).toInt()
    }

    private fun launchVerification() {
        _uiState.update { currentState ->
            currentState.copy(
                isVerifying = true
            )
        }
    }

    private fun incrementProgress() {
        progressStep += 1
    }

    // Begin: Edge cases


    // TODO: Handle the race condition between two users racing to invite one another!
    private fun handleYouAreInvitingThemButTheyInvitedYou() {
        TODO("Handle situation where the other side invited you first, before you could fire off your invitation.")
        TODO("Handle situation where the other side invited you but you fired yours off first and won the race.")
    }

    private fun handleIncomingRepeatInvitation() {
        // TODO: Handle situation where a redundant invitation has come in. Do the keys change? They shouldn't.
    }

    fun handleSmsFailedSending(event: MessagingUtils.Companion.SmsFailedToSendEvent) {
        outgoingHandshakeUtils!!.resend(event.smsText, event.address)
    }

    fun handleSmsWasRead() {
        val newBlurb = if (isInvitingParty!!) {
            if (invitationState.haveSentPublicKey) {
                "They have received your secret code"
            } else {
                "They have received your invitation"
            }
        } else {
            "They have received your secret code"
        }

        _uiState.update { currentState ->
            currentState.copy(
                blurb = newBlurb
            )
        }
    }

    fun handleIncomingUIEvent(event: HandshakeUIEvent) {
        when(event) {
            HandshakeUIEvent.INVITATION_CAME_IN -> {
                // TODO: Not yet supported, we're still doing this through the old Intent technique
                // TODO: Retire the newIntent thing and handle everything here
            }
            HandshakeUIEvent.PUBLIC_KEY_CAME_IN -> {
                if (isInvitingParty!!) {
                    handleIncomingAcceptanceOfInvite()
                }
                else {
                    handleIncomingReciprocalPublicKey()
                }
            }
        }

    }

    private suspend fun deletePreexistingSession(oldSession: ShoutSession?) {
        oldSession?.id?.also {
            shoutSessionDb?.deleteShoutSession(it)
        }
    }

}
