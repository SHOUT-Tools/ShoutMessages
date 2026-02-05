package org.fossify.messages.activities.shout

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.fossify.messages.extensions.outgoingHandshakeUtils
import org.fossify.messages.extensions.shoutSessionsDb
import org.fossify.messages.interfaces.ShoutSessionsDao
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.services.content.handlers.HandshakeBus
import org.gisa.shout.services.content.handlers.OutgoingHandshakeUtils
import org.gisa.shout.services.content.handlers.ShoutHandshakeCode
import org.gisa.shout.services.content.handlers.ShoutHandshakeEvent



data class ShoutHandshakeUiState (
    var headline: String? = null,
    var blurb: String? = null,
    var isWaitingForOtherUser: Boolean = false,
    var buttonIsVisible: Boolean = true,
    var isSending: Boolean = false,
    var isFinished: Boolean = false,
)

// The three steps before we are done.
data class InvitationState(
    var hasInvited: Boolean = false,
    var hasBeenAccepted: Boolean = false,
    var haveSentPublicKey: Boolean = false
)

// TODO: Think about resuming and retrying

class InviteToShoutViewModel: ViewModel(), HandshakeViewModel {

    private val _uiState = MutableStateFlow(ShoutHandshakeUiState(
        headline=initialHeadline,
        blurb=initialBlurb,
        isWaitingForOtherUser = false,
        buttonIsVisible = true,
        isSending = false,
        isFinished = false
    ))

    override val uiState: StateFlow<ShoutHandshakeUiState> = _uiState.asStateFlow()


    override var shoutSessionDb: ShoutSessionsDao? = null
    override var outgoingHandshakeUtils: OutgoingHandshakeUtils? = null

    override var name: String? = null
    override var phoneNumber: String? = null
    override var session: ShoutSession? = null

    override var isSending: Boolean = false

    override val headlines: List<String> = getHeadlines()

    override val blurbs: List<String> = getBlurbs()
    override val buttonActions: List<ShoutHandshakeButtonAction>
        get() = getHandshakeButtonActions()
    override val initialHeadline: String
        get() = "Invite someone to Shout"

    override val initialBlurb: String
        get() = blurbs[STEP_INDEX_START_BY_SENDING_INVITATION]

    override val initialButtonAction: ShoutHandshakeButtonAction
        get() = buttonActions[STEP_INDEX_START_BY_SENDING_INVITATION]

    override fun setupFromExtras(
        name: String?,
        phoneNumber: String,
        sessionId: ShoutSessionId,
        context: Context
    ) {
        this.name = name
        this.phoneNumber = phoneNumber
        this.shoutSessionDb = context.shoutSessionsDb
        this.outgoingHandshakeUtils = context.outgoingHandshakeUtils

        viewModelScope.launch {
            session = getSession(sessionId) ?: throw Error("Could not retrieve Shout session for handshake")
        }
    }

    override fun registerForHandshakeEvents() {
        HandshakeBus.bus.register(this)
    }

    override fun updateStepIndex(newIndex: Int) {
        _uiState.update { currentState ->
            currentState.copy(
                index = newIndex
            )
        }
        updateStateForIndex(newIndex)
    }

    override fun reset() {
        updateStepIndex(STEP_INDEX_START_BY_SENDING_INVITATION)
        // TODO: Do we need to do anything else?
    }

    // TODO: Resume other partial state

    val blurbSendInvitation = "To get started, press the button below"
    val blurbSendPublicKey = "Next, begin your encrypted session by exchanging secret keys."
    val blurbCompleteVerification = "Get in touch with your contact some other way and find out if they can see the same code."


    override fun getHeadlines(): List<String> {
        return listOf(
            headlineSendInvitation, headlineSendPublicKey, headlineCompleteVerification
        )
    }


    override fun getBlurbs(): List<String> {
        return listOf (
            blurbSendInvitation, blurbSendPublicKey, blurbCompleteVerification
        )
    }

    override fun getHandshakeButtonActions(): List<ShoutHandshakeButtonAction> {
        return listOf (
            buttonActionSendInvitation, buttonActionSendPublicKey, buttonActionConfirmVerification
        )
    }

    val buttonActionSendInvitation: ShoutHandshakeButtonAction = {
        val handshakeEvent = ShoutHandshakeEvent.OutgoingHandshakeEvent(ShoutHandshakeCode.INVITE_TO_SHOUT, getSessionId(), getPhoneNumber())
        outgoingHandshakeUtils?.dispatchHandshakeAction(handshakeEvent)
    }

    val buttonActionSendPublicKey: ShoutHandshakeButtonAction = {
        val handshakeEvent = ShoutHandshakeEvent.OutgoingHandshakeEvent(ShoutHandshakeCode.RECIPROCATE_WITH_PUBLIC_KEY, getSessionId(), getPhoneNumber())
        outgoingHandshakeUtils?.dispatchHandshakeAction(handshakeEvent)
    }

    val buttonActionConfirmVerification: ShoutHandshakeButtonAction = {
        TODO("Button action for confirming verification")
    }

    override fun nextStep() {
        updateStepIndex(uiState.value.index + 1)
    }

    override fun updateStateForIndex(newIndex: Int) {
        _uiState.value.apply {
            headline = headlines[newIndex]
            blurb = blurbs[newIndex]
            buttonAction = buttonActions[newIndex]
            buttonIsVisible = isButtonVisible(newIndex)
        }
    }

    private fun isButtonVisible(index: Int): Boolean {
        if (index < STEP_INDEX_VERIFY_HANDSHAKE) { return true } else { return false }
    }


    override fun handleIncomingHandshakeStep(event: ShoutHandshakeEvent) {
        TODO("Not yet implemented")

    }

    override suspend fun getSession(sessionId: ShoutSessionId): ShoutSession? {
        return shoutSessionDb?.getShoutSession(sessionId)
    }

    override fun getSessionId(): ShoutSessionId {
        return session?.id ?: throw Error("No session ID was available")
    }

    override fun getPhoneNumber(): String {
        return phoneNumber ?: throw Error("No phone number was available")
    }

    override fun handleIncomingEvent(action: String) {
        when(action) {

        }
    }


}
