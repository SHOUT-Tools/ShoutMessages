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
import org.gisa.shout.Constants.HANDSHAKE_EVENT_INCOMING_INVITATION
import org.gisa.shout.Constants.HANDSHAKE_EVENT_INCOMING_PUBLIC_KEY
import org.gisa.shout.Constants.HANDSHAKE_EVENT_MESSAGE_FINISHED_SENDING
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.services.content.handlers.OutgoingHandshakeUtils
import org.gisa.shout.services.content.handlers.ShoutHandshakeCode
import org.gisa.shout.services.content.handlers.ShoutHandshakeEvent

typealias ShoutHandshakeButtonAction = (Context) -> Unit


data class ShoutHandshakeUiState (
    var headline: String? = null,
    var subheadline: String? = null,
    var blurb: String? = null,
    var progress: Int = 0,
    var isWaitingForOtherUser: Boolean = false,

    var buttonIsVisible: Boolean = true,
    var buttonAction:ShoutHandshakeButtonAction? = null,

    var isSending: Boolean = false,
    var isFinished: Boolean = false,
)

// The three steps before we are done.
data class InvitationState(
    var hasInvited: Boolean = false,
    var hasBeenAccepted: Boolean = false,
    var haveSentPublicKey: Boolean = false
)


class HandshakeViewModel: ViewModel(), ShoutHandshakeViewModel {
    override var shoutSessionDb: ShoutSessionsDao? = null
    override var outgoingHandshakeUtils: OutgoingHandshakeUtils? = null

    var isInvitingParty: Boolean? = null
    var progressStep = 0

    override val buttonProceedAction: (Context) -> Unit = { context: Context ->
        if (phoneNumber == null) { throw Error("No phone number was available when trying to send a handshake invitation") }

        viewModelScope.launch(Dispatchers.IO) {
            if (session != null) {
                val newSessionId = ShoutSession.establishWithContact(context, phoneNumber!!) ?: throw Error("Could not create new session ID for invitation")
                session = getSession(newSessionId) ?: throw Error("Could not retrieve Shout session for handshake")
                sendPublicKey()
            }
            else {
                TODO("Implement any attempt to resume pre-existing session")
            }

        }
    }

    override val buttonAllFinishedAction = { context: Context ->
        // TODO: Launch verification activity
    }

    private val initialUiStateForInviting = ShoutHandshakeUiState(
        headline="Invite someone to a private chat.",
        subheadline = "Invite",
        blurb="Press the button to invite to an encrypted Shout chat.",
        progress = 0,
        isWaitingForOtherUser = false,
        buttonAction = buttonProceedAction,
        buttonIsVisible = true,
        isSending = false,
        isFinished = false
    )

    private val initialUiStateForAccepting = ShoutHandshakeUiState(
        headline="You have been accepted to a private chat",
        subheadline = "Accept",
        blurb="Press the button accept an invitation to an encrypted Shout chat.",
        progress = 0,
        isWaitingForOtherUser = false,
        buttonIsVisible = true,
        isSending = false,
        isFinished = false
    )

    private val _uiState = MutableStateFlow(initialUiStateForInviting)

    override val uiState: StateFlow<ShoutHandshakeUiState> = _uiState.asStateFlow()

    val invitationState = InvitationState()

    // From extras
    override var name: String? = null
    override var phoneNumber: String? = null
    override var session: ShoutSession? = null

    override fun setupFromExtras(
        name: String?,
        phoneNumber: String,
        sessionId: ShoutSessionId?,
        isInvitingParty: Boolean,
        context: Context
    ) {
        this.name = name
        this.phoneNumber = phoneNumber
        this.outgoingHandshakeUtils = context.outgoingHandshakeUtils

        val isInvitingParty = this.isInvitingParty ?: throw Error("Did not receive inviting vs. accepting Bool")
        this.isInvitingParty = isInvitingParty
        shoutSessionDb = context.shoutSessionsDb

        if (sessionId != null) {
            print("Warning: Found pre-existing session and may attempt to resume")
        }

        if (!isInvitingParty) {
            _uiState.value = initialUiStateForAccepting
        }
    }

    override fun reset() {
        if (isInvitingParty!!) {
            _uiState.value = initialUiStateForInviting
        }
        else {
            _uiState.value = initialUiStateForAccepting
        }

        // TODO: Anything else needed here?
    }

    // Button actions

    fun sendPublicKey() {
        progressStep += 1

        _uiState.update { currentState ->

            currentState.copy(
                subheadline = "Setting up",
                blurb = "Sending your secret code.",
                buttonIsVisible = false,
                progress = getProgressPercentage(),
                isSending = true
            )
        }

        val sessionId = session?.id ?: throw Exception("No session ID was available when sending an invitation")
        val phone = phoneNumber ?: throw Exception("No phone number was available when sending an invitation")

        var handshakeEvent: ShoutHandshakeEvent?

        if (isInvitingParty!!) {
            handshakeEvent = ShoutHandshakeEvent.OutgoingHandshakeEvent(ShoutHandshakeCode.RECIPROCATE_WITH_PUBLIC_KEY, sessionId, phone)
        }
        else {
            handshakeEvent = ShoutHandshakeEvent.OutgoingHandshakeEvent(ShoutHandshakeCode.ACCEPT_INVITATION_AND_OFFER_PUBLIC_KEY, sessionId, phone)
        }
        outgoingHandshakeUtils?.dispatchHandshakeAction(handshakeEvent)
    }

    override fun handleIncomingEvent(action: String?, phoneNumber: String) {
        if (action == null) { return }

        if (isInvitingParty!!) {
            when(action) {
                HANDSHAKE_EVENT_INCOMING_INVITATION -> handleYouAreInvitingThemButTheyInvitedYou()
                HANDSHAKE_EVENT_INCOMING_PUBLIC_KEY -> handleIncomingAcceptanceOfInvite()
                HANDSHAKE_EVENT_MESSAGE_FINISHED_SENDING -> handleSMSMessageFinishedSending()
                else -> throw Exception("Inappropriate handshake event came in")
            }
        }
        else {
            when(action) {
                HANDSHAKE_EVENT_INCOMING_INVITATION -> handleIncomingReinvitation()
                HANDSHAKE_EVENT_INCOMING_PUBLIC_KEY -> handleIncomingReciprocalPublicKey()
                HANDSHAKE_EVENT_MESSAGE_FINISHED_SENDING -> handleSMSMessageFinishedSending()
                else -> throw Exception("Inappropriate handshake event came in")
            }
        }

    }


    // TODO: Handle the race condition between two users racing to invite one another!
    private fun handleYouAreInvitingThemButTheyInvitedYou() {
        TODO("Handle situation where the other side invited you first, before you could fire off your invitation.")
        TODO("Handle situation where the other side invited you but you fired yours off first and won the race.")
    }

    private fun handleIncomingAcceptanceOfInvite() {
        // We have received their public key and stashed it elsewhere in Utils. Now we are sending our public key.

        progressStep += 1

        if (!invitationState.hasBeenAccepted) {
            invitationState.hasBeenAccepted = true

            _uiState.update { currentState ->
                currentState.copy(
                    headline = "Setting up",
                    progress = getProgressPercentage(),
                    isFinished = false,
                    isSending = true,
                    isWaitingForOtherUser = false
                )
            }
        }
        sendPublicKey()
    }

    private fun handleIncomingReciprocalPublicKey() {
        progressStep += 1

        _uiState.update { currentState ->
            currentState.copy(
                isFinished = true,
                isWaitingForOtherUser = false
            )
        }
    }

    private fun handleSMSMessageFinishedSending() {
        val isFinishedBool = invitationState.haveSentPublicKey
        val isWaitingBool = !invitationState.haveSentPublicKey
        progressStep += 1

        _uiState.update { currentState ->
            currentState.copy(
                progress = getProgressPercentage(),
                isFinished = isFinishedBool,
                isSending = false,
                isWaitingForOtherUser = isWaitingBool
            )
        }
    }

    private fun handleIncomingReinvitation() {
        // TODO: Handle situation where a redundant invitation has come in. Do the keys change? They shouldn't.
    }

    override suspend fun getSession(sessionId: ShoutSessionId): ShoutSession? {
        return shoutSessionDb?.getShoutSession(sessionId)
    }

    override fun getProgressPercentage(): Int {
        val maxSteps = 5
        return (progressStep / maxSteps) * 100
    }


}
