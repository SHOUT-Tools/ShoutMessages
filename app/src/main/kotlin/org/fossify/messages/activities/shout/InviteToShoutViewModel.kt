package org.fossify.messages.activities.shout

import android.app.Application
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.fossify.messages.extensions.shoutSessionsDb
import org.fossify.messages.interfaces.ShoutSessionsDao
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.services.content.handlers.HandshakeBus
import org.gisa.shout.services.content.handlers.ShoutHandshakeEvent

// TODO: Decide whether we actually need the UI state enums.
// I think we don't. It is just a series of transformations.
// The only case where we might want something like that is redos or resuming, which we can figure out how to do separately.

data class InviteToShoutUiState(
    var headline: String?,
    var blurb: String?,
    var buttonAction: ShoutHandshakeButtonAction?,
    var buttonIsVisible: Boolean = true,
    var isSending: Boolean = false,
)

// TODO: Ok so we start off with the first task being to have the button fire off invitation.
// TODO: Recall that we go in with a Shout session already inserted into the DB and ID comes in as extra

class InviteToShoutViewModel: ViewModel(), HandshakeViewModel {
    private val _uiState = MutableStateFlow(InviteToShoutUiState(
        headline=initialHeadline,
        blurb=initialBlurb,
        buttonAction=initialButtonAction
    ))
    override val uiState: StateFlow<InviteToShoutUiState> = _uiState.asStateFlow()

    override var stepIndex: Int = 0

    override var shoutSessionDb: ShoutSessionsDao? = null

    override var name: String? = null
//    override var context: Context? = null
    override var phoneNumber: String? = null
    override var session: ShoutSession? = null

    override var isSending: Boolean = false

    override var headlines: List<String> = emptyList()
    override var blurbs: List<String> = emptyList()
    override val buttonActions: List<ShoutHandshakeButtonAction>
        get() = getHandshakeButtonActions()
    override val initialHeadline: String
        get() = headlines[0]
    override val initialBlurb: String
        get() = blurbs[0]
    override val initialButtonAction: ShoutHandshakeButtonAction
        get() = buttonActions[0]

    override fun setupFromExtras(
        name: String?,
        phoneNumber: String,
        sessionId: ShoutSessionId,
        context: Context
    ) {
        this.name = name
        this.phoneNumber = phoneNumber
        this.shoutSessionDb = context.shoutSessionsDb

        viewModelScope.launch {
            session = getSession(sessionId) ?: throw Error("Could not retrieve Shout session for handshake")
        }

    }

    override fun registerForHandshakeEvents() {
        HandshakeBus.bus.register(this)
    }

    override fun reset() {
        TODO("Not yet implemented")
    }

    // TODO: Resume other partial state

    override fun getHandshakeButtonActions(): List<ShoutHandshakeButtonAction> {
        return listOf<ShoutHandshakeButtonAction>(
            buttonActionSendInvitation, buttonActionSendPublicKey, buttonActionConfirmVerification
        )
    }

    val buttonActionSendInvitation: ShoutHandshakeButtonAction = {
        // TODO: Fire off invitation hash.
    }

    val buttonActionSendPublicKey: ShoutHandshakeButtonAction = {
        // TODO: Send our public key.
    }

    val buttonActionConfirmVerification: ShoutHandshakeButtonAction = {
        // TODO: We have confirmed OOB and go to the next Activity.
    }

    override fun nextStep() {
        stepIndex += 1
        updateStateForIndex(stepIndex)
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
        if (stepIndex < 2) { return true } else { return false }
    }


    // TODO: Subscription hook
    override fun haveFinishedSending() {
        _uiState.value.isSending = false
    }

    override fun handleIncomingHandshakeStep(event: ShoutHandshakeEvent) {
        TODO("Not yet implemented")
    }


    override suspend fun getSession(sessionId: ShoutSessionId): ShoutSession? {
        return shoutSessionDb?.getShoutSession(sessionId)
    }


}
