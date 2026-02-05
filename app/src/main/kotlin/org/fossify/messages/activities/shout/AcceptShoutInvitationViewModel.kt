package org.fossify.messages.activities.shout

import android.content.Context
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.fossify.messages.extensions.shoutSessionsDb
import org.fossify.messages.interfaces.ShoutSessionsDao
import org.gisa.shout.models.ShoutInviteAcceptanceState
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.services.content.handlers.HandshakeBus
import org.gisa.shout.services.content.handlers.OutgoingHandshakeUtils
import org.gisa.shout.services.content.handlers.ShoutHandshakeEvent
import org.gisa.shout.services.session.ShoutHandshakeMessage

data class InviteeUIState(
    val phoneNumber: String? = null,
    val name: String? = null,
    val session: ShoutSession? = null,
    val sendingInProgress: Boolean = false,
    val invitationHash: String? = null,
)



class AcceptShoutInvitationViewModel: ViewModel(), HandshakeViewModel {
    private val _uiState = MutableStateFlow(InviteeUIState())
    override var shoutSessionDb: ShoutSessionsDao? = null
    override var outgoingHandshakeUtils: OutgoingHandshakeUtils?
        get() = TODO("Not yet implemented")
        set(value) {}
    override val uiState: StateFlow<InviteeUIState> = _uiState.asStateFlow()

    override var stepIndex: Int = 0
    override var name: String? = null
    override var phoneNumber: String? = null
    override var session: ShoutSession? = null
    override var isSending: Boolean
        get() = TODO("Not yet implemented")
        set(value) {}

    override val headlines: List<String>
    override val blurbs: List<String>
        get() = TODO("Not yet implemented")
    override val buttonActions: List<ShoutHandshakeButtonAction>
        get() = TODO("Not yet implemented")
    override val initialHeadline: String
        get() = TODO("Not yet implemented")
    override val initialBlurb: String
        get() = TODO("Not yet implemented")
    override val initialButtonAction: ShoutHandshakeButtonAction
        get() = TODO("Not yet implemented")

    override fun getHeadlines(): List<String> {
        TODO("Not yet implemented")
    }

    override fun getBlurbs(): List<String> {
        TODO("Not yet implemented")
    }

    override fun setupFromExtras(
        name: String?,
        phoneNumber: String,
        sessionId: ShoutSessionId,
        context: Context
    ) {
        val sessionFromExtra = context.shoutSessionsDb.getShoutSession(sessionId) ?: throw Error("Could not find Shout session ID")

        _uiState.update { currentState ->
            currentState.copy(
                name = name,
                phoneNumber = phoneNumber,
                session = sessionFromExtra,
            )
        }
    }

    override fun registerForHandshakeEvents() {
        HandshakeBus.bus.register(this)
    }

    override fun handleIncomingHandshakeStep(event: ShoutHandshakeEvent) {
    }

    override suspend fun getSession(sessionId: ShoutSessionId) {
        TODO("Not yet implemented")
    }

    override fun getSessionId(): ShoutSessionId {
        TODO("Not yet implemented")
    }

    override fun getPhoneNumber(): String {
        TODO("Not yet implemented")
    }

    override fun haveFinishedSending() {
        TODO("Not yet implemented")
    }

    override fun reset() {
        TODO("Not yet implemented")
    }

    override fun getHandshakeButtonActions(): List<ShoutHandshakeButtonAction> {
        return listOf<ShoutHandshakeButtonAction>(
            ::buttonActionAcceptInvitationAndSendPublicKey, ::buttonActionConfirmVerification
        )
    }

    fun buttonActionAcceptInvitationAndSendPublicKey() {
        // TODO: Fire off invitation hash.
    }

    fun buttonActionConfirmVerification() {
        // TODO: We have confirmed OOB and go to the next Activity.
    }

    override fun nextStep() {
        stepIndex += 1
    }

    override fun updateStateForIndex(newIndex: Int) {
        TODO("Not yet implemented")
    }

    override fun updateStepIndex(earlierStep: Int) {
        TODO("Not yet implemented")
    }
}
