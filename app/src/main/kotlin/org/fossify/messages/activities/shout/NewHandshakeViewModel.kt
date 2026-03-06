package org.fossify.messages.activities.shout

import android.content.Context
import android.os.Debug
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.fossify.messages.extensions.incomingHandshakeMessagesUtils
import org.fossify.messages.extensions.outgoingHandshakeUtils
import org.fossify.messages.extensions.shoutSessionsDb
import org.fossify.messages.interfaces.ShoutSessionsDao
import org.fossify.messages.models.shout.ThreadId
import org.gisa.shout.handshake.HandshakeUIEvent
import org.gisa.shout.handshake.OOBImpl
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.services.content.handlers.IncomingHandshakeMessagesUtils
import org.gisa.shout.services.content.handlers.OutgoingHandshakeUtils
import org.gisa.shout.services.content.handlers.ShoutHandshakeCode
import org.gisa.shout.services.content.handlers.ShoutHandshakeAction
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
import kotlin.math.ceil


typealias HandshakeButtonAction = (Context) -> Unit


data class HandshakeUiState (
    var headline: String? = null,
    var blurb: String? = null,

    var progress: Int = 0,
    var isWaitingForOtherUser: Boolean = false,

    var buttonIsVisible: Boolean = true,
    var buttonAction:HandshakeButtonAction? = null,
    var isSending: Boolean = false,
    var hasFinishedHandshake: Boolean = false,
    var isVerifying: Boolean = false,
    var spinnyWheel: Boolean = false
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

val USE_DEBUG_MESSAGES = false  // TODO: For debugging the handshake, show detailed Toasts of what is happening in the public key exchange.

// TODO: For better resumability, we need cleaner enum-based state
// TODO: DRY
// TODO: We might want to just stash progress in Prefs


class NewHandshakeViewModel: ViewModel() {
    val MAX_RETRIES = 3     // TODO: #lowpriority implement

    var shoutSessionDb: ShoutSessionsDao? = null
    var outgoingHandshakeUtils: OutgoingHandshakeUtils? = null
    var incomingHandshakeUtils: IncomingHandshakeMessagesUtils? = null

    var isInvitingParty: Boolean? = null
    var progressStep = 0


    val buttonInvitationAction: (Context) -> Unit = { context: Context ->
        if (phoneNumber == null) { throw Error("No phone number was available when trying to send a handshake invitation") }

        viewModelScope.launch(Dispatchers.IO) {
            sendInvitation()
            invitationState.haveInvited = true
        }

    }

    val buttonAcceptingAction: (Context) -> Unit = { context: Context ->
        if (phoneNumber == null) { throw Error("No phone number was available when trying to send a handshake invitation") }

        acceptanceState.haveAcceptedInvitation = true

        viewModelScope.launch(Dispatchers.IO) {
            sendPublicKey()
            acceptanceState.haveAcceptedInvitation = true
            updateSessionAsAcceptedInDB()
            updateHandshakeUIAsAccepted()
        }
    }

    private fun getInitialUiState(): HandshakeUiState {
        val isInviter = true

        return HandshakeUiState(
            headline= (if (isInviter) { HEADLINE_INVITE } else { HEADLINE_ACCEPT_INVITE }),
            blurb = (if (isInviter) { BLURB_INVITE } else { BLURB_ACCEPT_INVITE }),
            progress = 0,                           // TODO: Make this resumable, it really ought to be state based
            isWaitingForOtherUser = false,          // TODO: Make this smart.
            buttonAction = (if (isInviter) { buttonInvitationAction} else { buttonAcceptingAction }),
            buttonIsVisible = true,
            isSending = false,
            hasFinishedHandshake = false,
            spinnyWheel = false
        )
    }

    private fun getUIState(session: ShoutSession): HandshakeUiState {
        return if (isInvitingParty!!) {
            getInvitingUIState(session)
        } else {
            getInviteeUIState(session)
        }
    }

    private fun getInvitingUIState(session: ShoutSession): HandshakeUiState {
        return HandshakeUiState(
            headline=HEADLINE_INVITE,
            blurb=BLURB_INVITE,
            progress = 0,                           // TODO: Resume this.
            isWaitingForOtherUser = session.isWaitingForOtherUser(),          // TODO: Make this smart.
            buttonAction = buttonInvitationAction,
            buttonIsVisible = !session.localUserHasSentInvitation,
            isSending = false,
            hasFinishedHandshake = session.isVerified,
            spinnyWheel = false,
            isVerifying = (session.localUserHasSentPublicKey && !session.isVerified)
        )
    }

    private fun getInviteeUIState(session: ShoutSession): HandshakeUiState {
        return HandshakeUiState(
            headline=HEADLINE_ACCEPT_INVITE,
            blurb=BLURB_ACCEPT_INVITE,
            progress = 0,
            isWaitingForOtherUser = false,
            buttonAction = buttonAcceptingAction,
            buttonIsVisible = !session.localUserHasAcceptedInvitation,
            isSending = false,
            hasFinishedHandshake = false,
            spinnyWheel = false,
            isVerifying = (session.remoteUserHasSentPublicKey && !session.isVerified)
        )
    }

    private var _uiState: MutableStateFlow<HandshakeUiState> = MutableStateFlow(getInitialUiState())
    val uiState: StateFlow<HandshakeUiState> = _uiState.asStateFlow()

    val invitationState = InvitationState()
    val acceptanceState = AcceptanceState()

    // From extras
    var name = "User"
    var phoneNumber: String? = null
    lateinit var session: ShoutSession

    val HEADLINE_INVITE = "Invite"
    val HEADLINE_INVITE_SENT = "Invite Sent"
    val HEADLINE_ACCEPT_INVITE = "Accept Invite"
    val HEADLINE_PROCESSING = "Processing..."
    val HEADLINE_VERIFY = "Verify"

    val BLURB_INVITE = "Invite $name to a private chat."
    val BLURB_ACCEPT_INVITE = "Press the button to accept this invitation to a secure Shout chat."
    val BLURB_INVITE_SENT = "You've started a secure chat with $name. Waiting for $name to accept the invite."

    val BLURB_PROCESSING_INVITER = "$name accepted your invite. This won't take long..."
    val BLURB_PROCESSING_INVITEE = "You've accepted $name's invite. This won't take long..."
    val BLURB_VERIFY = "Check to see if the emojis match the emojis shown to $name."

    fun setupFromExtras(
        name: String?,
        phoneNumber: String,
        sessionId: ShoutSessionId,
        isInvitingParty: Boolean,
        context: Context
    ) {
        name?.also {
            this.name = it
        }
        this.phoneNumber = phoneNumber
        this.incomingHandshakeUtils = context.incomingHandshakeMessagesUtils
        this.outgoingHandshakeUtils = context.outgoingHandshakeUtils

        this.isInvitingParty = isInvitingParty
        shoutSessionDb = context.shoutSessionsDb

        viewModelScope.launch {
            sessionId.also {
                val fetchedSession = withContext(Dispatchers.IO) {
                    shoutSessionDb?.getShoutSession(sessionId)
                } ?: throw Error("Could not fetch session from DB")
                session = fetchedSession
                _uiState.value = getUIState(fetchedSession)
            }
        }

    }

    suspend fun reset() {
        _uiState.value = getUIState(session!!)

        // TODO: Any needed viewModel resets
    }

    // Button actions
    suspend fun sendInvitation() {
        incrementProgress()

        _uiState.update { currentState ->

            currentState.copy(
                headline = HEADLINE_INVITE_SENT,
                blurb = BLURB_INVITE_SENT,
                buttonIsVisible = false,
                progress = getProgressPercentage(),
                isSending = true
            )
        }

        val sessionId = session?.id ?: throw Exception("No session ID was available when sending an invitation")
        val phone = phoneNumber ?: throw Exception("No phone number was available when sending an invitation")

        updateLocalUserHasSentInviteInDB()

        val handshakeEvent = ShoutHandshakeAction.OutgoingHandshakeEvent(ShoutHandshakeCode.INVITE_TO_SHOUT, sessionId, phone)
        outgoingHandshakeUtils!!.performHandshakeAction(handshakeEvent)
    }

    suspend fun sendPublicKey() {
        incrementProgress()

        _uiState.update { currentState ->

            currentState.copy(
                spinnyWheel = true,
                buttonIsVisible = false,
                progress = getProgressPercentage(),
                isSending = true
            )
        }

        val sessionId = session?.id ?: throw Exception("No session ID was available when sending a public key")
        val phone = phoneNumber ?: throw Exception("No phone number was available when sending a public key")

        var handshakeEvent: ShoutHandshakeAction?

        if (isInvitingParty!!) {
            handshakeEvent = ShoutHandshakeAction.OutgoingHandshakeEvent(ShoutHandshakeCode.RECIPROCATE_WITH_PUBLIC_KEY, sessionId, phone)
            invitationState.haveSentPublicKey = true
        }
        else {
            handshakeEvent = ShoutHandshakeAction.OutgoingHandshakeEvent(ShoutHandshakeCode.ACCEPT_INVITATION_AND_OFFER_PUBLIC_KEY, sessionId, phone)
            acceptanceState.haveSentPublicKey = true
        }
        updatePublicKeyAsSentInDB()
        outgoingHandshakeUtils!!.performHandshakeAction(handshakeEvent)
    }


    private suspend fun handleIncomingAcceptanceOfInvite() {
        // We have received their public key and stashed it elsewhere in Utils. Now we are sending our public key.

        incrementProgress()

        if (!invitationState.haveBeenAccepted) {
            invitationState.haveBeenAccepted = true

            _uiState.update { currentState ->
                currentState.copy(
                    headline = HEADLINE_PROCESSING,
                    blurb = BLURB_PROCESSING_INVITER,
                    progress = getProgressPercentage(),
                    hasFinishedHandshake = false,
                    isSending = true,
                    isWaitingForOtherUser = false
                )
            }
            updateRemoteUserHasSentPublicKeyInDB()
            sendPublicKey()
        }
    }

    private suspend fun handleIncomingReciprocalPublicKey() {
        incrementProgress()

        updateRemoteUserHasSentPublicKeyInDB()

        _uiState.update { currentState ->
            currentState.copy(
                headline = HEADLINE_PROCESSING,
                blurb = BLURB_PROCESSING_INVITEE,
                hasFinishedHandshake = true,
                isWaitingForOtherUser = false,
                isVerifying = true
            )
        }
    }

    // Called from @Subscribe in activity
    fun handleSMSMessageFinishedSending(threadId: ThreadId?) {
        threadId?.also {
            bindThreadIdToSession(it)
        } ?: {
            Log.d("SHOUT", "Did not have a thread ID handy for binding in the activity")
        }

        incrementProgress()

        if (!isInvitingParty!! || !invitationState.haveSentPublicKey) {
            return
        }

        _uiState.update { currentState ->
            currentState.copy(
                headline = HEADLINE_VERIFY,
                blurb = BLURB_VERIFY,
                progress = getProgressPercentage(),
                hasFinishedHandshake = true,
                spinnyWheel = false,
                isSending = false,
                isWaitingForOtherUser = false,
                isVerifying = true
            )
        }
    }

    // The SMS threadID is not available reliably until after the first message has been sent.
    // TODO: Is this the place to set the invited / accepted vars? It seems to undo those.
    fun bindThreadIdToSession(newThreadId: ThreadId) {
        val updatedSession = session.copy(
            threadId = newThreadId
        )
        updateSession(updatedSession)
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


    private fun incrementProgress() {
        progressStep += 1
    }


    suspend fun handleSmsFailedSending(text: String?, address: String?) {
        if (text != null && address != null) {
            outgoingHandshakeUtils!!.resend(text, address)
        }
    }

    // TODO: Invitation wheels?
    suspend fun handleSmsWasRead() {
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

    @Subscribe(threadMode = ThreadMode.MAIN)
    fun handleIncomingUIEvent(event: HandshakeUIEvent) {
        viewModelScope.launch(Dispatchers.IO) {
            when (event) {
                is HandshakeUIEvent.PublicKeyCameIn -> {
                    if (isInvitingParty!!) {
                        handleIncomingAcceptanceOfInvite()
                    } else {
                        handleIncomingReciprocalPublicKey()
                    }
                }

                is HandshakeUIEvent.SmsSent -> {
                    handleSMSMessageFinishedSending(event.threadId)
                }

                is HandshakeUIEvent.SmsRead -> {
                    handleSMSMessageWasRead()
                }

                is HandshakeUIEvent.SmsFailedToSend -> {
                    handleSmsFailedSending(event.text, event.address)
                }

                else -> {
                    TODO("Not supported yet")
                }
            }
        }
    }


    // Begin: DB updates.

    private fun updateSessionAsAcceptedInDB() {
        val updatedSession = session.copy(
            localUserHasAcceptedInvitation = true
        )
        updateSession(updatedSession)
    }

    private fun updatePublicKeyAsSentInDB() {
        val updatedSession = session.copy(
            localUserHasSentPublicKey = true
        )
        updateSession(updatedSession)
    }

    private fun updateRemoteUserHasSentPublicKeyInDB() {
        val updatedSession = session.copy(
            remoteUserHasSentPublicKey = true
        )
        updateSession(updatedSession)
    }

    private fun updateLocalUserHasSentInviteInDB() {
        val updatedSession = session.copy(
            localUserHasSentInvitation = true
        )
        updateSession(updatedSession)
    }

    private fun updateSession(updatedSession: ShoutSession) {
        this.session = updatedSession

        viewModelScope.launch(Dispatchers.IO) {
            shoutSessionDb!!.insertOrUpdate(updatedSession)
            Log.d("SHOUT", "DB Updated. Snippet: ${updatedSession.getSnippetMessage()}")
        }
    }

    // End of DB status updates

    private fun updateHandshakeUIAsAccepted() {
        _uiState.update { currentState ->
            currentState.copy(
                headline = HEADLINE_PROCESSING,
                blurb = BLURB_PROCESSING_INVITEE
            )
        }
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

    // TODO: Localize

    fun markSessionAsReadyToChat() {
        val updatedSession = session.copy(isVerified = true)
        updateSession(updatedSession)
    }

    // Begin: Verification

    fun getOobConfirmationCode(context: Context): String {
        val sessionId = session.id
        require(sessionId != null) { "Missing session ID needed to get confirmation code" }
        return incomingHandshakeUtils!!.getVerificationCode(sessionId)
    }

}
