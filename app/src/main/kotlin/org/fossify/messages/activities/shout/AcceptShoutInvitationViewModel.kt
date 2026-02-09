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



class AcceptShoutInvitationViewModel: ViewModel(), HandshakeViewModel {
    override var shoutSessionDb: ShoutSessionsDao? = null
    override var outgoingHandshakeUtils: OutgoingHandshakeUtils? = null

    private val initialUiState = ShoutHandshakeUiState(
        headline="You have been accepted to a private chat",
        blurb="Press the button accept an invitation to an encrypted Shout chat.",
        isWaitingForOtherUser = false,
        buttonIsVisible = true,
        isSending = false,
        isFinished = false
    )

    private val _uiState = MutableStateFlow(initialUiState)
    override val uiState: StateFlow<ShoutHandshakeUiState> = _uiState.asStateFlow()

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

        viewModelScope.launch(Dispatchers.IO) {
            session = getSession(sessionId) ?: throw Error("Could not retrieve Shout session for handshake")
        }
    }

    override fun reset() {
        _uiState.value = initialUiState
        // TODO: Anything else needed here?
    }

    // Button actions

    private fun sendPublicKey() {
        _uiState.update { currentState ->
            currentState.copy(
                isSending = true,
                isWaitingForOtherUser = true
            )
        }
        val sessionId = session?.id ?: throw Error("Could not get session ID needed for sending a public key")
        val phone = session?.phoneNumber ?: throw Error("Could not get phone number needed for sending a public key")

        val handshakeEvent = ShoutHandshakeEvent.OutgoingHandshakeEvent(ShoutHandshakeCode.ACCEPT_INVITATION_AND_OFFER_PUBLIC_KEY, sessionId, phone)
        outgoingHandshakeUtils?.dispatchHandshakeAction(handshakeEvent)
    }

    override fun handleIncomingEvent(action: String?, phoneNumber: String) {
        when(action) {
            HANDSHAKE_EVENT_INCOMING_INVITATION -> handleIncomingInvitation()
            HANDSHAKE_EVENT_INCOMING_PUBLIC_KEY -> handleIncomingPublicKey()
            HANDSHAKE_EVENT_MESSAGE_FINISHED_SENDING -> handleSMSMessageFinishedSending()
        }
    }

    override val buttonProceedAction: ShoutHandshakeButtonAction = { context ->
        // TODO: So -- we should already have a Shout session ID passed in when the handshake came in, and it should be passed into the activity etc.
        sendPublicKey()
    }

    override val buttonAllFinishedAction: ShoutHandshakeButtonAction = { context ->
        TODO("All finished.")
    }

    private fun handleIncomingPublicKey() {
        _uiState.update { currentState ->
            currentState.copy(
                isFinished = true,
                isWaitingForOtherUser = false
            )
        }
    }

    private fun handleSMSMessageFinishedSending() {
        _uiState.update { currentState ->
            currentState.copy(
                isSending = false
            )
        }
    }

    private fun handleIncomingInvitation() {
        // TODO: Handle situation where a redundant invitation has come in. Do the keys change? They shouldn't.
    }

    override suspend fun getSession(sessionId: ShoutSessionId): ShoutSession? {
        return shoutSessionDb?.getShoutSession(sessionId)
    }

    private fun getProgressPercentage(): Int {
        val maxSteps = 5
        return (progressStep / 5) * 100
    }

//
//    private fun stashSessionId(remoteSessionId: String, sessionId: ShoutSessionId) {
//        ensureBackgroundThread {
//            val recentlyCreatedShoutRelationship =
//                this.shoutSessionsDb.getShoutSessionWithThreadId(sessionId)
//                    ?: throw Exception("Couldn't look up Shout relationship we needed to store remote session ID in")
//            if (recentlyCreatedShoutRelationship.remoteSessionUuid != null) {
//                print("Warning: There was already a remote session ID in place when we went to stash one. Something's not right")
//            }
//
//            recentlyCreatedShoutRelationship.remoteSessionUuid == remoteSessionId
//            this@InviteToShoutActivity.shoutSessionsDb.insertOrUpdate(
//                recentlyCreatedShoutRelationship
//            )
//        }
}
