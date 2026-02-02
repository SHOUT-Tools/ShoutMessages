package org.fossify.messages.activities.shout

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.services.content.handlers.HandshakeBus
import org.gisa.shout.services.content.handlers.ShoutHandshakeEvent

// TODO: Decide whether we actually need the UI state enums.
// I think we don't. It is just a series of transformations.
// The only case where we might want something like that is redos or resuming, which we can figure out how to do separately.

data class InviteToShoutUiState(
    val phoneNumber: String? = null,
    val name: String? = null,
    val session: ShoutSession? = null,
    val sendingInProgress: Boolean = false,
)

// TODO: Ok so we start off with the first task being to have the button fire off invitation.
// TODO: Recall that we go in with a Shout session already inserted into the DB and ID comes in as extra

class InviteToShoutViewModel: HandshakeViewModel {
    private val _uiState = MutableStateFlow(InviteToShoutUiState())
    override val uiState: StateFlow<InviteToShoutUiState> = _uiState.asStateFlow()

    override var stepIndex: Int = 0

    override var name: String? = null
    override var context: Context? = null
    override var phoneNumber: String? = null
    override var session: ShoutSession? = null

    override var headlines: List<String> = emptyList()
    override var blurbs: List<String> = emptyList()
    override val buttonActions: List<ShoutHandshakeButtonAction>
        get() = getHandshakeButtonActions()


    override fun setupFromExtras(
        name: String?,
        phoneNumber: String,
        sessionId: ShoutSessionId,
        context: Context
    ) {
        TODO("Not yet implemented")
    }

    override fun registerForHandshakeEvents() {
        HandshakeBus.bus.register(this)
    }

    override fun handleIncomingHandshakeStep(event: ShoutHandshakeEvent) {
        TODO("Not yet implemented")
    }

    override suspend fun getSession(sessionId: ShoutSessionId) {
        TODO("Not yet implemented")
    }

    override fun reset() {
        TODO("Not yet implemented")
    }

    // TODO: Resume other partial state

    override fun getHandshakeButtonActions(): List<ShoutHandshakeButtonAction> {
        return listOf<ShoutHandshakeButtonAction>(
            ::buttonActionSendInvitation, ::buttonActionSendPublicKey, ::buttonActionConfirmVerification
        )
    }

    fun buttonActionSendInvitation() {
        // TODO: Fire off invitation hash.
    }

    fun buttonActionSendPublicKey() {
        // TODO: Send our public key.
    }

    fun buttonActionConfirmVerification() {
        // TODO: We have confirmed OOB and go to the next Activity.
    }

}
