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
    override var shoutSessionDb: ShoutSessionsDao? = null
    override var outgoingHandshakeUtils: OutgoingHandshakeUtils? = null

    private val initialUiState = ShoutHandshakeUiState(
        headline="Invite someone to a private chat.",
        blurb="Press the button to invite to an encrypted Shout chat.",
        isWaitingForOtherUser = false,
        buttonIsVisible = true,
        isSending = false,
        isFinished = false
    )

    private val _uiState = MutableStateFlow(initialUiState)

    override val uiState: StateFlow<ShoutHandshakeUiState> = _uiState.asStateFlow()

    // From extras
    override var name: String? = null
    override var phoneNumber: String? = null
    override var session: ShoutSession? = null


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

    override fun reset() {
        _uiState.value = initialUiState
        // TODO: Anything else needed here?
    }

    val buttonActionSendInvitation: ShoutHandshakeButtonAction = {
        val handshakeEvent = ShoutHandshakeEvent.OutgoingHandshakeEvent(ShoutHandshakeCode.INVITE_TO_SHOUT, getSessionId(), getPhoneNumber())
        outgoingHandshakeUtils?.dispatchHandshakeAction(handshakeEvent)
    }

    val buttonActionSendPublicKey: ShoutHandshakeButtonAction = {
        val handshakeEvent = ShoutHandshakeEvent.OutgoingHandshakeEvent(ShoutHandshakeCode.RECIPROCATE_WITH_PUBLIC_KEY, getSessionId(), getPhoneNumber())
        outgoingHandshakeUtils?.dispatchHandshakeAction(handshakeEvent)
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

    override fun handleIncomingEvent(action: String, phoneNumber: String) {
        when(action) {

        }
    }


}
