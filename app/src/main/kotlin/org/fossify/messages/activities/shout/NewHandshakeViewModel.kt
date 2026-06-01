package org.fossify.messages.activities.shout

import android.content.Context
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.fossify.messages.extensions.getHandshakeSubId
import org.fossify.messages.extensions.incomingHandshakeMessagesUtils
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.outgoingHandshakeUtils
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.extensions.setHandshakeSubId
import org.fossify.messages.extensions.shoutSessionUtils
import org.fossify.messages.interfaces.ShoutSessionsDao
import org.gisa.shout.debugging.KEY_HANDSHAKE_STATE
import org.gisa.shout.debugging.LoggingUtils
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.ratchets.Ratchets
import org.gisa.shout.services.content.handlers.IncomingHandshakeMessagesUtils
import org.gisa.shout.services.content.handlers.OutgoingHandshakeUtils
import org.gisa.shout.services.content.handlers.ShoutHandshakeCode
import org.gisa.shout.services.content.handlers.ShoutHandshakeAction
import org.gisa.shout.services.session.ShoutSessionUtils
import kotlin.math.ceil


typealias HandshakeButtonAction = (Context) -> Unit


data class HandshakeUiState (
    var headline: String? = null,
    var blurb: String? = null,

    var progress: Int = 0,

    var primaryButtonIsVisible: Boolean = true,
    var declineButtonIsVisible: Boolean = false,
    var buttonAction:HandshakeButtonAction? = null,
    var isSending: Boolean = false,
    var hasFinished: Boolean = false,
    var isVerifying: Boolean = false,
    var spinnyWheel: Boolean = false,
    var hasFailedVerification: Boolean = false
)


const val RETRY_BUTTONS_ENABLED = true
const val STALE_INVITE_SECONDS = 120
const val STALE_ACCEPTANCE_SECONDS = 15

class NewHandshakeViewModel: ViewModel() {
    private var _uiState: MutableStateFlow<HandshakeUiState> = MutableStateFlow(getLoadingUIState())
    val uiState: StateFlow<HandshakeUiState> = _uiState.asStateFlow()

    val ratchetHasInitialized: MutableLiveData<Boolean> = MutableLiveData(false)

    var verificationCode: MutableLiveData<String?> = MutableLiveData(null)

    var sessionId: ShoutSessionId? = null
    var cachedSession: ShoutSession? = null

    var shoutSessionDb: ShoutSessionsDao? = null
    var sessionUtils: ShoutSessionUtils? = null
    var outgoingHandshakeUtils: OutgoingHandshakeUtils? = null
    var incomingHandshakeUtils: IncomingHandshakeMessagesUtils? = null
    lateinit var loggingUtils: LoggingUtils

    var isInvitingParty: Boolean? = null

    private var sessionObserverJob: Job? = null

    var haveClickedBeginRatchet: Boolean = false

    fun setSubscriptionId(context: Context, address: String, subId: Int) {
        context.setHandshakeSubId(address, subId)
    }

    fun getSubscriptionId(context: Context, address: String): Int {
        return context.getHandshakeSubId(address)
    }

    val buttonInvitationAction: HandshakeButtonAction = { context: Context ->
        if (phoneNumber == null) { throw Error("No phone number was available when trying to send a handshake invitation") }

        viewModelScope.launch(Dispatchers.IO) {
            launchSessionGoneStaleChecker()
            sendInvitation()
        }

    }

    val buttonAcceptingAction: HandshakeButtonAction = { context: Context ->
        if (phoneNumber == null) { throw Error("No phone number was available when trying to send a handshake invitation") }

        viewModelScope.launch(Dispatchers.IO) {
            launchSessionGoneStaleChecker()
            sendPublicKey()
        }
    }

    val appropriateTimeDelay: Long
        get() {
            val seconds = if (isInvitingParty!!) {
                STALE_INVITE_SECONDS
            } else {
                STALE_ACCEPTANCE_SECONDS
            }
            return (seconds * 1000).toLong()
        }

    private fun launchSessionGoneStaleChecker() {

        if (RETRY_BUTTONS_ENABLED) {
            viewModelScope.launch(Dispatchers.IO) {
                while (true) {
                    delay(appropriateTimeDelay)
                    cachedSession?.also {
                        withContext(Dispatchers.Main) {
                            if (it.isStale()) {
                                val staleUIState = getNewUIState(it)
                                if (staleUIState != _uiState.value) {
                                    _uiState.value = staleUIState
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    fun startRatchet(context: Context) {
        require(phoneNumber != null) { "No phone number when starting ratchet"}

        if (haveClickedBeginRatchet) { return }
        haveClickedBeginRatchet = true

        loggingUtils.log("Starting ratchet for $phoneNumber")

        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                Ratchets(context, phoneNumber!!).start()
                loggingUtils.log("Ratchet has initialized for $phoneNumber")

                withContext(Dispatchers.Main) {
                    ratchetHasInitialized.value = true
                }
            }
        }
    }

    fun clearRatchet(phoneNumber: String, context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            Ratchets(context, phoneNumber).clear()
        }
    }

    private fun getNewUIState(session: ShoutSession): HandshakeUiState {
        val state = session.getSessionState()

        loggingUtils.setStringKey(KEY_HANDSHAKE_STATE, state.name)

        if (session.isVerifying) {
            calculateVerificationCode(session)
        }

        return HandshakeUiState(
            headline = getHeadlineForState(state),
            blurb = getBlurbForState(state),
            progress = getProgressForState(state),
            buttonAction = getButtonActionForState(state),
            primaryButtonIsVisible = getPrimaryButtonVisibilityForState(state),
            declineButtonIsVisible = getDeclineButtonVisibilityForState(state),
            isSending = false,  // TODO: Needed?
            hasFinished = session.isVerified,
            spinnyWheel = getSpinnyWheelState(state),
            isVerifying = (session.isVerifying),
            hasFailedVerification = (session.failedVerification)
        )
    }

    // From extras
    var name = "User"
    var phoneNumber: String? = null

    val HEADLINE_INVITE = "Invite"
    val HEADLINE_ACCEPT_INVITE = "Accept Invite"
    val HEADLINE_PROCESSING = "Processing..."
    val HEADLINE_VERIFY = "Verify"
    val HEADLINE_RETRY = "Retry"
    val HEADLINE_FAILED_VERIFICATION = "Codes don't match"

    val HEADLINE_STALE_WAITING_FOR_ACCEPTANCE = "Try again to invite?"
    val HEADLINE_STALE_WAITING_FOR_PUBLIC_KEY = "Try again to accept?"

    val BLURB_STALE_WAITING_FOR_ACCEPTANCE = "You invited them, but no response yet. You can retry or keep waiting."
    val BLURB_STALE_WAITING_FOR_PUBLIC_KEY = "You accepted, but nothing seemed to happen. You can retry or keep waiting."

    val BLURB_INVITE get() = "Invite $name to a private chat."
    val BLURB_ACCEPT_INVITE = "Press the button to accept this invitation to a secure Shout chat."
    val BLURB_INVITER_WAITING get() = "You've started a secure chat with $name. Waiting for them to accept the invite."

    val BLURB_PROCESSING_INVITER get() = "$name accepted your invite. This won't take long..."
    val BLURB_PROCESSING_INVITEE get() = "You've accepted $name's invite. This won't take long..."
    val BLURB_VERIFY get() = "Check to see if the code matches the code shown to $name."

    val BLURB_RETRY get() = "Having some trouble sending."
    val BLURB_LOADING = ""
    val BLURB_FAILED_VERIFICATION = "The verification code didn't match for both of you, so we couldn't set up a private chat."

    fun setupFromExtras(
        name: String?,
        phoneNumber: String,
        sessionId: ShoutSessionId,
        isInvitingParty: Boolean,
        context: Context,
        subId: Int = -1,
    ) {
        name?.also {
            this.name = it
        }
        this.sessionId = sessionId
        this.phoneNumber = phoneNumber
        incomingHandshakeUtils = context.incomingHandshakeMessagesUtils
        outgoingHandshakeUtils = context.outgoingHandshakeUtils
        loggingUtils = context.loggingUtils

        this.isInvitingParty = isInvitingParty
        shoutSessionDb = context.sessionsDb
        sessionUtils = context.shoutSessionUtils

        observeSession(sessionId)
    }

    // Button actions
    suspend fun sendInvitation() {
        val latest = shoutSessionDb?.getShoutSession(sessionId!!)
        latest!!.localUserHasSentInvitation = true
        shoutSessionDb?.update(latest)

        val handshakeEvent = ShoutHandshakeAction.OutgoingHandshakeEvent(ShoutHandshakeCode.INVITE_TO_SHOUT, sessionId!!, phoneNumber!!)
        outgoingHandshakeUtils!!.performHandshakeAction(handshakeEvent, isInvitingParty!!)
    }

    suspend fun sendPublicKey() {
        // The invitee sends a public key via a button press, but the inviter does it passively
        // and may not necessarily be on this screen. See IncomingHandshakeUtils

        val latest = shoutSessionDb?.getShoutSession(sessionId!!)
        latest!!.localUserHasSentPublicKey = true
        shoutSessionDb?.update(latest)

        if (isInvitingParty!!) {
            return
        }
        else {
            sendPublicKeyFromButton()
        }
    }

    // This is for invitee. The inviter will do this automatically from the incoming util.
    private suspend fun sendPublicKeyFromButton() {
        if (isInvitingParty!!) { return }

        require(sessionId != null && phoneNumber != null) { "Missing session or phone number when sending public key "}

        val session = shoutSessionDb?.getShoutSession(sessionId!!)
        session!!.localUserHasSentPublicKey = true
        withContext(Dispatchers.IO) {
            shoutSessionDb?.update(session)
        }

        val handshakeEvent = ShoutHandshakeAction.OutgoingHandshakeEvent(ShoutHandshakeCode.OFFER_PUBLIC_KEY, session.id!!, phoneNumber!!)
        outgoingHandshakeUtils!!.performHandshakeAction(handshakeEvent, isInvitingParty!!)
    }



    // TODO: Localize

    fun updateSessionWithVerification() {
        require(sessionId != null) { "Could not find session ID to update verification state"}

        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                sessionId?.also {
                    sessionUtils!!.updateSessionAsVerified(it)
                }
            }
        }

    }

    // Begin: Verification

    fun calculateVerificationCode(session: ShoutSession) {
        if (verificationCode.value != null) { return }

        viewModelScope.launch(Dispatchers.IO) {
            val newVerificationCode = incomingHandshakeUtils!!.getVerificationCode(session, isInvitingParty!!)
            withContext(Dispatchers.Main) {
                verificationCode.value = newVerificationCode
            }
        }
    }

    private fun getHeadlineForState(state: ShoutSession.SessionState): String {
        return when(state) {
            ShoutSession.SessionState.INVITER_NEEDS_TO_SEND_INVITE -> HEADLINE_INVITE
            ShoutSession.SessionState.INVITEE_NEEDS_TO_ACCEPT_INVITE -> HEADLINE_ACCEPT_INVITE
            ShoutSession.SessionState.INVITER_WAITING_FOR_ACCEPTANCE -> HEADLINE_PROCESSING
            ShoutSession.SessionState.INVITEE_WAITING_FOR_PUBLIC_KEY -> HEADLINE_PROCESSING
            ShoutSession.SessionState.INVITER_NEEDS_TO_SEND_PUBLIC_KEY -> HEADLINE_PROCESSING
            ShoutSession.SessionState.NEEDS_VERIFICATION -> HEADLINE_VERIFY
            ShoutSession.SessionState.VERIFIED -> HEADLINE_VERIFY
            ShoutSession.SessionState.FAILED_VERIFICATION -> HEADLINE_FAILED_VERIFICATION
            ShoutSession.SessionState.INVITER_WAITING_FOR_ACCEPTANCE_STALE -> HEADLINE_STALE_WAITING_FOR_ACCEPTANCE
            ShoutSession.SessionState.INVITEE_WAITING_FOR_PUBLIC_KEY_STALE -> HEADLINE_STALE_WAITING_FOR_PUBLIC_KEY
        }
    }

    private fun getBlurbForState(state: ShoutSession.SessionState): String {
        return when(state) {
            ShoutSession.SessionState.INVITER_NEEDS_TO_SEND_INVITE -> BLURB_INVITE
            ShoutSession.SessionState.INVITEE_NEEDS_TO_ACCEPT_INVITE -> BLURB_ACCEPT_INVITE
            ShoutSession.SessionState.INVITER_WAITING_FOR_ACCEPTANCE -> BLURB_INVITER_WAITING
            ShoutSession.SessionState.INVITEE_WAITING_FOR_PUBLIC_KEY -> BLURB_PROCESSING_INVITEE
            ShoutSession.SessionState.INVITER_NEEDS_TO_SEND_PUBLIC_KEY -> BLURB_PROCESSING_INVITER
            ShoutSession.SessionState.NEEDS_VERIFICATION -> BLURB_VERIFY
            ShoutSession.SessionState.VERIFIED -> BLURB_VERIFY
            ShoutSession.SessionState.FAILED_VERIFICATION -> BLURB_FAILED_VERIFICATION
            ShoutSession.SessionState.INVITER_WAITING_FOR_ACCEPTANCE_STALE -> BLURB_STALE_WAITING_FOR_ACCEPTANCE
            ShoutSession.SessionState.INVITEE_WAITING_FOR_PUBLIC_KEY_STALE -> BLURB_STALE_WAITING_FOR_PUBLIC_KEY
        }
    }

    private fun getProgressForState(state: ShoutSession.SessionState): Int {
        val numSteps:Int = when(state) {
            ShoutSession.SessionState.INVITER_NEEDS_TO_SEND_INVITE -> 0
            ShoutSession.SessionState.INVITEE_NEEDS_TO_ACCEPT_INVITE -> 0
            ShoutSession.SessionState.INVITER_WAITING_FOR_ACCEPTANCE -> 1
            ShoutSession.SessionState.INVITER_WAITING_FOR_ACCEPTANCE_STALE -> 1
            ShoutSession.SessionState.INVITEE_WAITING_FOR_PUBLIC_KEY -> 1
            ShoutSession.SessionState.INVITEE_WAITING_FOR_PUBLIC_KEY_STALE -> 1
            ShoutSession.SessionState.INVITER_NEEDS_TO_SEND_PUBLIC_KEY -> 2
            ShoutSession.SessionState.NEEDS_VERIFICATION -> 3
            ShoutSession.SessionState.VERIFIED -> 4
            ShoutSession.SessionState.FAILED_VERIFICATION -> 0
        }
        return getProgressPercentage(numSteps)
    }

    fun getProgressPercentage(numSteps: Int): Int {
        val maxSteps = 4.0
        val steps = numSteps.toFloat()
        val fraction = steps / maxSteps
        val percentageNumber = fraction * 100
        return ceil(percentageNumber).toInt()
    }

    private fun getPrimaryButtonVisibilityForState(state: ShoutSession.SessionState): Boolean {
        return when(state) {
            ShoutSession.SessionState.INVITER_NEEDS_TO_SEND_INVITE -> true
            ShoutSession.SessionState.INVITEE_NEEDS_TO_ACCEPT_INVITE -> true
            ShoutSession.SessionState.INVITER_WAITING_FOR_ACCEPTANCE -> false
            ShoutSession.SessionState.INVITER_WAITING_FOR_ACCEPTANCE_STALE -> true
            ShoutSession.SessionState.INVITEE_WAITING_FOR_PUBLIC_KEY -> false
            ShoutSession.SessionState.INVITEE_WAITING_FOR_PUBLIC_KEY_STALE -> true
            ShoutSession.SessionState.INVITER_NEEDS_TO_SEND_PUBLIC_KEY -> false
            ShoutSession.SessionState.NEEDS_VERIFICATION -> false
            ShoutSession.SessionState.VERIFIED -> false
            ShoutSession.SessionState.FAILED_VERIFICATION -> true
        }
    }

    private fun getDeclineButtonVisibilityForState(state: ShoutSession.SessionState): Boolean {
        return when(state) {
            ShoutSession.SessionState.INVITEE_NEEDS_TO_ACCEPT_INVITE -> true
            else -> false
        }
    }

    private fun getButtonActionForState(state: ShoutSession.SessionState): HandshakeButtonAction? {
        return when(state) {
            ShoutSession.SessionState.INVITER_NEEDS_TO_SEND_INVITE -> buttonInvitationAction
            ShoutSession.SessionState.INVITEE_NEEDS_TO_ACCEPT_INVITE -> buttonAcceptingAction
            ShoutSession.SessionState.INVITER_WAITING_FOR_ACCEPTANCE -> null
            ShoutSession.SessionState.INVITER_WAITING_FOR_ACCEPTANCE_STALE -> buttonInvitationAction
            ShoutSession.SessionState.INVITEE_WAITING_FOR_PUBLIC_KEY -> null
            ShoutSession.SessionState.INVITEE_WAITING_FOR_PUBLIC_KEY_STALE -> buttonAcceptingAction
            ShoutSession.SessionState.INVITER_NEEDS_TO_SEND_PUBLIC_KEY -> null
            ShoutSession.SessionState.NEEDS_VERIFICATION -> null
            ShoutSession.SessionState.VERIFIED -> null
            ShoutSession.SessionState.FAILED_VERIFICATION -> null // Set for now in Activity because of the need to go back()
        }
    }

    private fun getSpinnyWheelState(state: ShoutSession.SessionState): Boolean {
        return false // TODO: Improve
    }

    private fun getLoadingUIState(): HandshakeUiState {
        val isInviter = true

        return HandshakeUiState(
            headline= (if (isInviter) { HEADLINE_INVITE } else { HEADLINE_ACCEPT_INVITE }),
            blurb = BLURB_LOADING,
            progress = 0,                           // TODO: Make this resumable, it really ought to be state based
            buttonAction = (if (isInviter) { buttonInvitationAction} else { buttonAcceptingAction }),
            primaryButtonIsVisible = true,
            isSending = false,
            hasFinished = false,
            spinnyWheel = false
        )
    }

    fun resetWithNewSessionId(newSessionId: ShoutSessionId) {
        observeSession(newSessionId)
    }

    private fun observeSession(sessionId: ShoutSessionId) {
        sessionObserverJob = viewModelScope.launch {
            shoutSessionDb?.watchSession(sessionId)?.collect { updated ->
                updated?.also {
                    if (it.messageFailedToSend) {
//                        handleFailureOfMessageToSend(it)
                        loggingUtils.log("Message failed to send. This will be handled in an upcoming build")
                        return@also
                    }
                    else {
                        cachedSession = it
                        _uiState.value = getNewUIState(it)
                    }
                }
            }
        }
    }

    private fun handleFailureOfMessageToSend(session: ShoutSession) {
        // New state from prefs.
        // val lastHandshakeTypeSent = getLastHandshakeTypeSent()

//        val newSession = session.copy(
//            messageFailedToSend = false
//        )
    }

    fun updateSessionAsHavingFailedVerification() {
        viewModelScope.launch(Dispatchers.IO) {
            sessionUtils?.updateSessionAsFailedVerification(sessionId!!)
        }
    }

    fun deleteSession(callback: ()-> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            sessionUtils?.deleteSession(sessionId!!)
            callback.invoke()
        }
    }



    fun reinvite() {
//      TODO. Should only be for inviter.
//
//        viewModelScope.launch(Dispatchers.IO) {
//            sessionUtils?.clearOldSessionAndBeginNewOne(false, phoneNumber!!, existingSession.id, invitationHash)
//        }
    }

}
