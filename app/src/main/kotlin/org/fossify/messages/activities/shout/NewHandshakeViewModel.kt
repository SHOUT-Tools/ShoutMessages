package org.fossify.messages.activities.shout

import android.content.Context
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
import org.gisa.shout.handshake.HandshakeUIEvent
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.services.content.handlers.IncomingHandshakeMessagesUtils
import org.gisa.shout.services.content.handlers.OutgoingHandshakeUtils
import org.gisa.shout.services.content.handlers.ShoutHandshakeCode
import org.gisa.shout.services.content.handlers.ShoutHandshakeAction
import org.gisa.shout.services.session.ShoutVerificationEvent
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
import kotlin.math.ceil
import org.greenrobot.eventbus.EventBus



typealias HandshakeButtonAction = (Context) -> Unit


data class HandshakeUiState (
    var headline: String? = null,
    var blurb: String? = null,

    var progress: Int = 0,
    var isWaitingForOtherUser: Boolean = false,

    var buttonIsVisible: Boolean = true,
    var buttonAction:HandshakeButtonAction? = null,
    var isSending: Boolean = false,
    var hasFinished: Boolean = false,
    var isVerifying: Boolean = false,
    var spinnyWheel: Boolean = false,
)


val USE_DEBUG_MESSAGES = false  // TODO: For debugging the handshake, show detailed Toasts of what is happening in the public key exchange.

// TODO: Retry button

// TODO: For better resumability, we need cleaner enum-based state. It should
// come directly from the Session. The stuff below is just confusing. The
// code should be something like
//
// refreshSession()
// get new UI state based on that session
//
// rather than making assumptions based on things like "message just sent"
//
// in fact we could start with just moving that SMS Sent responsibility into
// session parsing


class NewHandshakeViewModel: ViewModel() {
    private var _uiState: MutableStateFlow<HandshakeUiState> = MutableStateFlow(getLoadingUIState())
    val uiState: StateFlow<HandshakeUiState> = _uiState.asStateFlow()

    var shoutSessionDb: ShoutSessionsDao? = null
    var outgoingHandshakeUtils: OutgoingHandshakeUtils? = null
    var incomingHandshakeUtils: IncomingHandshakeMessagesUtils? = null

    var isInvitingParty: Boolean? = null
    var progressStep = 0


    val buttonInvitationAction: HandshakeButtonAction = { context: Context ->
        if (phoneNumber == null) { throw Error("No phone number was available when trying to send a handshake invitation") }

        viewModelScope.launch(Dispatchers.IO) {
            sendInvitation()
        }

    }

    val buttonAcceptingAction: HandshakeButtonAction = { context: Context ->
        if (phoneNumber == null) { throw Error("No phone number was available when trying to send a handshake invitation") }

        viewModelScope.launch(Dispatchers.IO) {
            sendPublicKey()
        }
    }

    val buttonRetrySendingPublicKeyAction: HandshakeButtonAction = { context: Context ->

        viewModelScope.launch(Dispatchers.IO) {
            sendPublicKey()
        }
    }

    private fun getLoadingUIState(): HandshakeUiState {
        val isInviter = true

        return HandshakeUiState(
            headline= (if (isInviter) { HEADLINE_INVITE } else { HEADLINE_ACCEPT_INVITE }),
            blurb = (if (isInviter) { BLURB_INVITE } else { BLURB_ACCEPT_INVITE }),
            progress = 0,                           // TODO: Make this resumable, it really ought to be state based
            isWaitingForOtherUser = false,          // TODO: Make this smart.
            buttonAction = (if (isInviter) { buttonInvitationAction} else { buttonAcceptingAction }),
            buttonIsVisible = true,
            isSending = false,
            hasFinished = false,
            spinnyWheel = false
        )
    }

    private fun getRoleBasedUIState(session: ShoutSession): HandshakeUiState {
        val state = session.getSessionState()
        return getNewUIState(state)
    }

    // TODO: Consolidate with session-based state below

    private fun getNewUIState(state: ShoutSession.SessionState): HandshakeUiState {

        return HandshakeUiState(
            headline = getHeadlineForState(state),
            blurb = getBlurbForState(state),
            progress = getProgressForState(state),
            isWaitingForOtherUser = session.isWaitingForOtherUser(),
            buttonAction = getButtonActionForState(state),
            buttonIsVisible = getButtonVisibilityForState(state),
            isSending = false,  // TODO: Needed?
            hasFinished = session.isVerified,
            spinnyWheel = getSpinnyWheelState(state),
            isVerifying = (session.isVerifying())
        )
    }

    // TODO: Consolidate with session-based state below

    private fun getInviteeUIState(session: ShoutSession): HandshakeUiState {
        return HandshakeUiState(
            headline=HEADLINE_ACCEPT_INVITE,
            blurb=BLURB_ACCEPT_INVITE,
            progress = 0,
            isWaitingForOtherUser = false,
            buttonAction = buttonAcceptingAction,
            buttonIsVisible = !session.localUserHasSentPublicKey,
            isSending = false,
            hasFinished = false,
            spinnyWheel = false,
            isVerifying = (session.remoteUserHasSentPublicKey && !session.isVerified)
        )
    }


    // From extras
    var name = "User"
    var phoneNumber: String? = null
    lateinit var session: ShoutSession

    val HEADLINE_INVITE = "Invite"
    val HEADLINE_INVITE_SENT = "Invite Sent"
    val HEADLINE_ACCEPT_INVITE = "Accept Invite"
    val HEADLINE_PROCESSING = "Processing..."
    val HEADLINE_VERIFY = "Verify"

    val BLURB_INVITE get() = "Invite $name to a private chat."
    val BLURB_ACCEPT_INVITE = "Press the button to accept this invitation to a secure Shout chat."
    val BLURB_INVITE_SENT get() = "You've started a secure chat with $name. Waiting for them to accept the invite."

    val BLURB_PROCESSING_INVITER get() = "$name accepted your invite. This won't take long..."
    val BLURB_PROCESSING_INVITEE get() = "You've accepted $name's invite. This won't take long..."
    val BLURB_VERIFY get() = "Check to see if the emojis match the emojis shown to $name."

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
        incomingHandshakeUtils = context.incomingHandshakeMessagesUtils
        outgoingHandshakeUtils = context.outgoingHandshakeUtils

        this.isInvitingParty = isInvitingParty
        shoutSessionDb = context.shoutSessionsDb

        viewModelScope.launch {
            sessionId.also {
                val fetchedSession = withContext(Dispatchers.IO) {
                    shoutSessionDb?.getShoutSession(sessionId)
                } ?: throw Error("Could not fetch session from DB")
                session = fetchedSession
                _uiState.value = getRoleBasedUIState(fetchedSession)
            }
        }

    }

    suspend fun reset() {
        _uiState.value = getRoleBasedUIState(session)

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

        val sessionId = session.id ?: throw Exception("No session ID was available when sending an invitation")
        val phone = phoneNumber ?: throw Exception("No phone number was available when sending an invitation")

        val handshakeEvent = ShoutHandshakeAction.OutgoingHandshakeEvent(ShoutHandshakeCode.INVITE_TO_SHOUT, sessionId, phone)
        outgoingHandshakeUtils!!.performHandshakeAction(handshakeEvent, isInvitingParty!!)

        session.localUserHasSentInvitation = true
        shoutSessionDb!!.insertOrUpdate(session)
    }

    suspend fun sendPublicKey() {
        // The invitee sends a public key via a button press, but the inviter does it passively
        // and may not necessarily be on this screen. See IncomingHandshakeUtils

        if (isInvitingParty!!) {
            return
        }
        else {
            sendPublicKeyFromButton()
        }
    }

    // The inviter will do this automatically from the incoming util.
    private suspend fun sendPublicKeyFromButton() {
        val sessionId = session.id ?: throw Exception("No session ID was available when sending a public key")
        val phone = phoneNumber ?: throw Exception("No phone number was available when sending a public key")

        val handshakeEvent = ShoutHandshakeAction.OutgoingHandshakeEvent(ShoutHandshakeCode.OFFER_PUBLIC_KEY, sessionId, phone)

        if (!isInvitingParty!!) {
            outgoingHandshakeUtils!!.performHandshakeAction(handshakeEvent, isInvitingParty!!)
            session.localUserHasSentPublicKey = true
            shoutSessionDb!!.insertOrUpdate(session)
        }

    }


    fun beginVerificationModeUI() {
        _uiState.update { currentState ->
            currentState.copy(
                headline = HEADLINE_VERIFY,
                blurb = BLURB_VERIFY,
                progress = getProgressPercentage(),
                hasFinished = true,
                spinnyWheel = false,
                isSending = false,
                isWaitingForOtherUser = false,
                isVerifying = true
            )
        }
    }

    // Called from @Subscribe in activity
    fun handleSMSMessageFinishedSending() {
        incrementProgress()
        refreshSessionAndUI()

        if (!session.haveFinishedExchangingKeys(isInvitingParty!!)) {
            return
        }

        beginVerificationModeUI()
    }

    // Potentially called from @Subscribe in activity
    fun handleSMSMessageWasRead() {

    }

    // Potentially called from @Subscribe in activity
    fun handleSMSMessageError() {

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


    // TODO: Support error state
    suspend fun handleSmsFailedSending(text: String?, address: String?) {
        // TODO: Crashlytics report
        Log.d("SHOUT", "SMS failed to send, resending")
        if (text != null && address != null) {
            outgoingHandshakeUtils!!.resend(text, address)
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    fun handleIncomingUIEvent(event: HandshakeUIEvent) {
        refreshSessionAndUI()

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
                    handleSMSMessageFinishedSending()
                }

                is HandshakeUIEvent.SmsRead -> {
                    handleSMSMessageWasRead()
                }

                is HandshakeUIEvent.SmsFailedToSend -> {
                    handleSmsFailedSending(event.text, event.phoneNumber)
                }

                else -> {
                    TODO("Not supported yet")
                }
            }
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
        val verifyChatEvent = ShoutVerificationEvent(session.id!!, phoneNumber!!)
        EventBus.getDefault().post(verifyChatEvent)

        _uiState.update { currentState ->
            currentState.copy(
                hasFinished = true
            )
        }
    }

    // Begin: Verification

    fun getOobConfirmationCode(context: Context): String {
        val sessionId = session.id
        require(sessionId != null) { "Missing session ID needed to get confirmation code" }
        return incomingHandshakeUtils!!.getVerificationCode(sessionId, isInvitingParty!!)
    }

    private fun refreshSessionAndUI() {
        viewModelScope.launch(Dispatchers.IO) {
            val sessionId = session.id
            if (sessionId != null) {
                val updatedSession = shoutSessionDb!!.getShoutSession(sessionId)
                if (updatedSession != null) {
                    session = updatedSession
                }
            }
        }

        _uiState.update { currentState ->
            getNewUIStateForSession(session, currentState)
        }

    }

    // TODO: Just handle all UI State here eventually
    private fun getNewUIStateForSession(session: ShoutSession, currentState: HandshakeUiState): HandshakeUiState {

        session.also {

            return currentState.copy(
                isVerifying = session.isVerifying(),
                hasFinished = session.haveFinishedExchangingKeys(isInvitingParty!!)
            )
        }
    }

    private fun getHeadlineForState(state: ShoutSession.SessionState): String {
        return when(state) {
            ShoutSession.SessionState.INVITER_NEEDS_TO_SEND_INVITE -> TODO()
            ShoutSession.SessionState.INVITEE_NEEDS_TO_ACCEPT_INVITE -> TODO()
            ShoutSession.SessionState.INVITER_WAITING_FOR_ACCEPTANCE -> TODO()
            ShoutSession.SessionState.INVITEE_WAITING_FOR_PUBLIC_KEY -> TODO()
            ShoutSession.SessionState.INVITER_NEEDS_TO_SEND_PUBLIC_KEY -> TODO()
            ShoutSession.SessionState.NEEDS_VERIFICATION -> TODO()
            ShoutSession.SessionState.VERIFIED -> TODO()
            ShoutSession.SessionState.RETRY_SENDING_PUBLIC_KEY -> TODO()
        }
    }

    private fun getBlurbForState(state: ShoutSession.SessionState): String {
        return when(state) {
            ShoutSession.SessionState.INVITER_NEEDS_TO_SEND_INVITE -> TODO()
            ShoutSession.SessionState.INVITEE_NEEDS_TO_ACCEPT_INVITE -> TODO()
            ShoutSession.SessionState.INVITER_WAITING_FOR_ACCEPTANCE -> TODO()
            ShoutSession.SessionState.INVITEE_WAITING_FOR_PUBLIC_KEY -> TODO()
            ShoutSession.SessionState.INVITER_NEEDS_TO_SEND_PUBLIC_KEY -> TODO()
            ShoutSession.SessionState.NEEDS_VERIFICATION -> TODO()
            ShoutSession.SessionState.VERIFIED -> TODO()
            ShoutSession.SessionState.RETRY_SENDING_PUBLIC_KEY -> TODO()
        }
    }

    private fun getProgressForState(state: ShoutSession.SessionState): Int {
        when(state) {
            ShoutSession.SessionState.INVITER_NEEDS_TO_SEND_INVITE -> TODO()
            ShoutSession.SessionState.INVITEE_NEEDS_TO_ACCEPT_INVITE -> TODO()
            ShoutSession.SessionState.INVITER_WAITING_FOR_ACCEPTANCE -> TODO()
            ShoutSession.SessionState.INVITEE_WAITING_FOR_PUBLIC_KEY -> TODO()
            ShoutSession.SessionState.INVITER_NEEDS_TO_SEND_PUBLIC_KEY -> TODO()
            ShoutSession.SessionState.NEEDS_VERIFICATION -> TODO()
            ShoutSession.SessionState.VERIFIED -> TODO()
            ShoutSession.SessionState.RETRY_SENDING_PUBLIC_KEY -> TODO()
        }
    }

    private fun getButtonVisibilityForState(state: ShoutSession.SessionState): Boolean {
        when(state) {
            ShoutSession.SessionState.INVITER_NEEDS_TO_SEND_INVITE -> TODO()
            ShoutSession.SessionState.INVITEE_NEEDS_TO_ACCEPT_INVITE -> TODO()
            ShoutSession.SessionState.INVITER_WAITING_FOR_ACCEPTANCE -> TODO()
            ShoutSession.SessionState.INVITEE_WAITING_FOR_PUBLIC_KEY -> TODO()
            ShoutSession.SessionState.INVITER_NEEDS_TO_SEND_PUBLIC_KEY -> TODO()
            ShoutSession.SessionState.NEEDS_VERIFICATION -> TODO()
            ShoutSession.SessionState.VERIFIED -> TODO()
            ShoutSession.SessionState.RETRY_SENDING_PUBLIC_KEY -> TODO()
        }
    }

    private fun getButtonActionForState(state: ShoutSession.SessionState): HandshakeButtonAction {
        when(state) {
            ShoutSession.SessionState.INVITER_NEEDS_TO_SEND_INVITE -> TODO()
            ShoutSession.SessionState.INVITEE_NEEDS_TO_ACCEPT_INVITE -> TODO()
            ShoutSession.SessionState.INVITER_WAITING_FOR_ACCEPTANCE -> TODO()
            ShoutSession.SessionState.INVITEE_WAITING_FOR_PUBLIC_KEY -> TODO()
            ShoutSession.SessionState.INVITER_NEEDS_TO_SEND_PUBLIC_KEY -> TODO()
            ShoutSession.SessionState.NEEDS_VERIFICATION -> TODO()
            ShoutSession.SessionState.VERIFIED -> TODO()
            ShoutSession.SessionState.RETRY_SENDING_PUBLIC_KEY -> TODO()
        }
    }


}
