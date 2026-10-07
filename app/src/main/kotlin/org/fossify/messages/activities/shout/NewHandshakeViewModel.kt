package org.fossify.messages.activities.shout

import android.content.Context
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.fellbaum.jemoji.EmojiManager
import org.fossify.messages.extensions.getHandshakeSubId
import org.fossify.messages.extensions.incomingHandshakeMessagesUtils
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.outgoingHandshakeUtils
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.extensions.setHandshakeSubId
import org.fossify.messages.extensions.shoutSessionUtils
import org.fossify.messages.interfaces.ShoutSessionsDao
import tools.shout.mobile.debugging.LoggingUtils
import tools.shout.mobile.handshake.OOBVerificationCode
import tools.shout.mobile.models.ShoutSession
import tools.shout.mobile.models.ShoutSessionId
import tools.shout.mobile.ratchets.Ratchets
import tools.shout.mobile.services.content.handlers.IncomingHandshakeMessagesUtils
import tools.shout.mobile.services.content.handlers.ShoutHandshakeCode
import tools.shout.mobile.services.session.ShoutSessionUtils
import tools.shout.mobile.utils.content.handlers.OutgoingHandshakeUtils
import tools.shout.mobile.utils.content.handlers.ShoutHandshakeAction
import kotlin.math.ceil


typealias HandshakeButtonAction = (Context) -> Unit

data class HandshakeUiState (
    val headline: String? = null,
    val blurb: String? = null,
    val progress: Int = 0,
    val primaryButtonIsVisible: Boolean = true,
    val secondaryButtonIsVisible: Boolean = false,
    val verificationCodeIsVisible: Boolean = false,
    val primaryButtonAction: HandshakeButtonAction? = null,
    val secondaryButtonAction: HandshakeButtonAction? = null,
    val primaryButtonLabel: String? = null,
    val secondaryButtonLabel: String? = null,
    val isSending: Boolean = false,
    val hasFinished: Boolean = false,
    val isVerifying: Boolean = false,
    val shouldShowProgress: Boolean = false,
    val elapsedTimeText: String? = null,
    val shouldShowElapsedTime: Boolean = false,
    val hasFailedVerification: Boolean = false,
    val isRetryState: Boolean = false
)

const val STALE_INVITE_SECONDS = 300
const val STALE_ACCEPTANCE_SECONDS = 120

class NewHandshakeViewModel: ViewModel() {
    init {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                preheatEmojiManager()
            } catch (_: Exception) {}
        }
    }

    private var _uiState: MutableStateFlow<HandshakeUiState> = MutableStateFlow(getLoadingUIState())
    val uiState: StateFlow<HandshakeUiState> = _uiState.asStateFlow()

    private val _closeScreenEvent = MutableSharedFlow<Unit>()
    val closeScreenEvent = _closeScreenEvent.asSharedFlow()

    private val _shareLinkEvent = MutableSharedFlow<Unit>()
    val shareLinkEvent = _shareLinkEvent.asSharedFlow()

    val ratchetHasInitialized: MutableLiveData<Boolean> = MutableLiveData(false)

    var verificationCode: MutableLiveData<OOBVerificationCode?> = MutableLiveData(null)

    var sessionId: ShoutSessionId? = null

    var shoutSessionDb: ShoutSessionsDao? = null
    var sessionUtils: ShoutSessionUtils? = null
    var outgoingHandshakeUtils: OutgoingHandshakeUtils? = null
    var incomingHandshakeUtils: IncomingHandshakeMessagesUtils? = null
    lateinit var loggingUtils: LoggingUtils

    var isInvitingParty: Boolean? = null

    private var sessionObserverJob: Job? = null

    var haveClickedBeginRatchet: AtomicBoolean = AtomicBoolean(false)

    fun setSubscriptionId(context: Context, address: String, subId: Int) {
        context.setHandshakeSubId(address, subId)
    }

    fun getSubscriptionId(context: Context, address: String): Int {
        return context.getHandshakeSubId(address)
    }

    // Button actions

    val buttonInvitationAction: HandshakeButtonAction = { context: Context ->
        if (phoneNumber == null) { throw Error("No phone number was available when trying to send an invitation") }

        viewModelScope.launch(Dispatchers.IO) {
            sendInvitation()
        }
    }

    val buttonAcceptingAction: HandshakeButtonAction = { context: Context ->
        if (phoneNumber == null) { throw Error("No phone number was available when trying to accept an invitation") }

        viewModelScope.launch(Dispatchers.IO) {
            sendPublicKey()
        }
    }

    val buttonConfirmingCodesDoMatch: HandshakeButtonAction = { context: Context ->
        onClickTheyMatch(context)
    }

    val buttonConfirmHasShout: HandshakeButtonAction = { context: Context ->
        updateSessionAsHasShout()
    }

    val buttonMismatchAction: HandshakeButtonAction = { context: Context ->
        onClickMismatch()
    }

    val buttonSendNewInviteAction: HandshakeButtonAction = { context: Context ->
        resetSession()
    }

    val buttonDeleteAfterMismatchAction: HandshakeButtonAction = { context: Context ->
        deleteSession {
            emitCloseScreenEvent()
        }
    }

    val buttonShareLinkAction: HandshakeButtonAction = { context: Context ->
        emitShareLinkEvent()
    }

    val buttonBackAction: HandshakeButtonAction = { context: Context ->
        emitCloseScreenEvent()
    }


    private fun onClickTheyMatch(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            updateSessionWithVerification()
            startRatchet(context)
        }
    }

    private fun onClickMismatch() {
        updateSessionAsHavingFailedVerification()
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

    private var staleCheckerJob: Job? = null

    private fun launchSessionGoneStaleChecker() {
        staleCheckerJob?.cancel()
        staleCheckerJob = viewModelScope.launch(Dispatchers.IO) {
            while (true) {
                delay(2000)

                val currentSession = sessionId?.let { shoutSessionDb?.getShoutSession(it) }
                currentSession?.also {
                    if (it.isStale != it.shouldBeConsideredStale()) {
                        it.isStale = it.shouldBeConsideredStale()
                        shoutSessionDb?.insertOrUpdate(it)

                        withContext(Dispatchers.Main) {
                            _uiState.value = getNewUIState(it)
                        }
                    }
                }
            }
        }
    }

    private fun launchSessionExpiredChecker() {
        // TODO: Implement
    }

    suspend fun startRatchet(context: Context) {
        require(phoneNumber != null) { "No phone number when starting ratchet"}

        if (haveClickedBeginRatchet.getAndSet(true)) {
            return
        }

        loggingUtils.secureLog("Starting ratchet for $phoneNumber")
        Ratchets(context, phoneNumber!!).start()
        loggingUtils.secureLog("Ratchet has initialized for $phoneNumber")

        withContext(Dispatchers.Main) {
            ratchetHasInitialized.value = true
        }
    }

    private fun getNewUIState(session: ShoutSession): HandshakeUiState {
        session.getSessionState().also {

            if (session.isVerifying) {
                calculateVerificationCode(session)
            }

            val isRetry = it == ShoutSession.SessionState.INVITER_WAITING_FOR_ACCEPTANCE_STALE ||
                          it == ShoutSession.SessionState.INVITEE_WAITING_FOR_PUBLIC_KEY_STALE ||
                          it == ShoutSession.SessionState.FAILED_VERIFICATION ||
                          session.isStale

            return HandshakeUiState(
                headline = getHeadlineForState(it),
                blurb = getBlurbForState(it),
                progress = getProgressForState(it),
                primaryButtonAction = getPrimaryButtonActionForState(it),
                secondaryButtonAction = getSecondaryButtonActionForState(it),
                primaryButtonLabel = getPrimaryButtonLabelForState(it),
                secondaryButtonLabel = getSecondaryButtonLabelForState(it),
                primaryButtonIsVisible = getPrimaryButtonVisibilityForState(it),
                secondaryButtonIsVisible = getSecondaryButtonVisibilityForState(it),
                verificationCodeIsVisible = getVerificationCodeVisibilityForState(it),
                isSending = false,
                hasFinished = session.isVerified,
                shouldShowProgress = getProgressWheelState(it),
                isVerifying = (session.isVerifying),
                hasFailedVerification = (session.failedVerification),
                elapsedTimeText = session.getHumanReadableTimeLeft(),
                isRetryState = isRetry
            )
        }
    }

    // From extras
    var nameOfChatPartner = "User"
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

    val BLURB_CONFIRM_HAS_SHOUT get() = "Have you confirmed that $nameOfChatPartner has the Shout Messages app?"
    val BLURB_INVITE get() = "Invite $nameOfChatPartner to a private chat."
    val BLURB_ACCEPT_INVITE = "Press the button to accept this invitation to a secure Shout chat."
    val BLURB_INVITER_WAITING get() = "You've started a secure chat with $nameOfChatPartner. Waiting for them to accept the invite."

    val BLURB_PROCESSING_INVITER get() = "$nameOfChatPartner accepted your invite. This won't take long..."
    val BLURB_PROCESSING_INVITEE get() = "You've accepted $nameOfChatPartner's invite. This won't take long..."
    val BLURB_VERIFY get() = "Check to see if the code matches the code shown to $nameOfChatPartner. Ask in-person or in a separate channel so that you know you're connecting with the person you intend to talk to."

    val BLURB_LOADING = ""
    val BLURB_FAILED_VERIFICATION = "The verification code didn't match for both of you, so we couldn't set up a private chat."


    fun setupFromExtras(
        name: String?,
        phoneNumber: String,
        sessionId: ShoutSessionId,
        isInvitingParty: Boolean,
        context: Context
    ) {
        name?.also {
            this.nameOfChatPartner = it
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

    fun resetSession() {
        viewModelScope.launch(Dispatchers.IO) {
            clearSessionObserverJob()
            sessionUtils?.establishWithContact(true, phoneNumber!!, nameOfChatPartner)?.also {
                observeSession(it)
            }
        }
    }

    suspend fun updateSessionWithVerification() {
        require(sessionId != null) { "Could not find session ID to update verification state" }
        sessionId?.also {
            sessionUtils!!.updateSessionAsVerified(it)
        }
    }

    fun updateSessionAsHasShout() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                sessionId?.also {
                    sessionUtils!!.updateSessionAsHasShout(it)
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
            ShoutSession.SessionState.INVITER_NEEDS_TO_CONFIRM_INVITEE_HAS_SECURE_MESSAGING -> HEADLINE_INVITE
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
            ShoutSession.SessionState.INVITER_NEEDS_TO_CONFIRM_INVITEE_HAS_SECURE_MESSAGING -> BLURB_CONFIRM_HAS_SHOUT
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
            ShoutSession.SessionState.INVITER_NEEDS_TO_CONFIRM_INVITEE_HAS_SECURE_MESSAGING -> 0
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
            ShoutSession.SessionState.INVITER_NEEDS_TO_CONFIRM_INVITEE_HAS_SECURE_MESSAGING -> true
            ShoutSession.SessionState.INVITER_NEEDS_TO_SEND_INVITE -> true
            ShoutSession.SessionState.INVITEE_NEEDS_TO_ACCEPT_INVITE -> true
            ShoutSession.SessionState.INVITER_WAITING_FOR_ACCEPTANCE -> false
            ShoutSession.SessionState.INVITER_WAITING_FOR_ACCEPTANCE_STALE -> true
            ShoutSession.SessionState.INVITEE_WAITING_FOR_PUBLIC_KEY -> false
            ShoutSession.SessionState.INVITEE_WAITING_FOR_PUBLIC_KEY_STALE -> true
            ShoutSession.SessionState.INVITER_NEEDS_TO_SEND_PUBLIC_KEY -> false
            ShoutSession.SessionState.NEEDS_VERIFICATION -> true
            ShoutSession.SessionState.VERIFIED -> false
            ShoutSession.SessionState.FAILED_VERIFICATION -> true
        }
    }

    private fun getSecondaryButtonVisibilityForState(state: ShoutSession.SessionState): Boolean {
        return when(state) {
            ShoutSession.SessionState.INVITER_NEEDS_TO_CONFIRM_INVITEE_HAS_SECURE_MESSAGING -> true
            ShoutSession.SessionState.INVITEE_NEEDS_TO_ACCEPT_INVITE -> true
            ShoutSession.SessionState.NEEDS_VERIFICATION -> true
            else -> false
        }
    }

    private fun getVerificationCodeVisibilityForState(state: ShoutSession.SessionState): Boolean {
        return when(state) {
            ShoutSession.SessionState.NEEDS_VERIFICATION -> true
            else -> false
        }
    }

    private fun getPrimaryButtonActionForState(state: ShoutSession.SessionState): HandshakeButtonAction? {
        return when(state) {
            ShoutSession.SessionState.INVITER_NEEDS_TO_CONFIRM_INVITEE_HAS_SECURE_MESSAGING -> buttonConfirmHasShout
            ShoutSession.SessionState.INVITER_NEEDS_TO_SEND_INVITE -> buttonInvitationAction
            ShoutSession.SessionState.INVITEE_NEEDS_TO_ACCEPT_INVITE -> buttonAcceptingAction
            ShoutSession.SessionState.INVITER_WAITING_FOR_ACCEPTANCE -> null
            ShoutSession.SessionState.INVITER_WAITING_FOR_ACCEPTANCE_STALE -> buttonInvitationAction
            ShoutSession.SessionState.INVITEE_WAITING_FOR_PUBLIC_KEY -> null
            ShoutSession.SessionState.INVITEE_WAITING_FOR_PUBLIC_KEY_STALE -> buttonAcceptingAction
            ShoutSession.SessionState.INVITER_NEEDS_TO_SEND_PUBLIC_KEY -> null
            ShoutSession.SessionState.NEEDS_VERIFICATION -> buttonConfirmingCodesDoMatch
            ShoutSession.SessionState.FAILED_VERIFICATION -> buttonSendNewInviteAction
            ShoutSession.SessionState.VERIFIED -> null
        }
    }

    private fun getSecondaryButtonActionForState(state: ShoutSession.SessionState): HandshakeButtonAction? {
        return when(state) {
            ShoutSession.SessionState.NEEDS_VERIFICATION -> buttonMismatchAction
            ShoutSession.SessionState.INVITER_NEEDS_TO_CONFIRM_INVITEE_HAS_SECURE_MESSAGING -> buttonShareLinkAction
            ShoutSession.SessionState.FAILED_VERIFICATION -> buttonDeleteAfterMismatchAction
            else -> buttonBackAction
        }
    }

    private fun getPrimaryButtonLabelForState(state: ShoutSession.SessionState): String? {
        return when(state) {
            ShoutSession.SessionState.INVITER_NEEDS_TO_CONFIRM_INVITEE_HAS_SECURE_MESSAGING -> "Yes, they have Shout"
            ShoutSession.SessionState.INVITER_NEEDS_TO_SEND_INVITE -> "Send invitation"
            ShoutSession.SessionState.INVITEE_NEEDS_TO_ACCEPT_INVITE -> "Accept invitation"
            ShoutSession.SessionState.NEEDS_VERIFICATION -> "They match"
            ShoutSession.SessionState.FAILED_VERIFICATION -> "Send new invite"
            else -> null
        }
    }

    private fun getSecondaryButtonLabelForState(state: ShoutSession.SessionState): String? {
        return when(state) {
            ShoutSession.SessionState.INVITER_NEEDS_TO_CONFIRM_INVITEE_HAS_SECURE_MESSAGING -> "No, share link"
            ShoutSession.SessionState.NEEDS_VERIFICATION -> "They don't match"
            ShoutSession.SessionState.FAILED_VERIFICATION -> "Delete session"
            else -> "Back"
        }
    }

    private fun getProgressWheelState(state: ShoutSession.SessionState): Boolean {
        return when(state) {
            ShoutSession.SessionState.INVITER_WAITING_FOR_ACCEPTANCE,
            ShoutSession.SessionState.INVITEE_WAITING_FOR_PUBLIC_KEY,
            ShoutSession.SessionState.INVITER_NEEDS_TO_SEND_PUBLIC_KEY -> true
            else -> false
        }
    }

    private fun getLoadingUIState(): HandshakeUiState {
        val isInviter = true

        return HandshakeUiState(
            headline= (if (isInviter) { HEADLINE_INVITE } else { HEADLINE_ACCEPT_INVITE }),
            blurb = BLURB_LOADING,
            progress = 0,
            primaryButtonAction = (if (isInviter) { buttonInvitationAction} else { buttonAcceptingAction }),
            primaryButtonIsVisible = true,
            isSending = false,
            hasFinished = false,
            shouldShowProgress = false
        )
    }

    fun resetWithNewSessionId(newSessionId: ShoutSessionId) {
        observeSession(newSessionId)
    }

    private fun observeSession(sessionId: ShoutSessionId) {
        sessionObserverJob?.cancel()
        staleCheckerJob?.cancel()

        sessionObserverJob = viewModelScope.launch {
            shoutSessionDb?.watchSession(sessionId)?.collect { updated ->
                updated?.also {
                    if (it.messageFailedToSend) {
//                        handleFailureOfMessageToSend(it)
                        return@also
                    }
                    else {
                        _uiState.value = getNewUIState(it)
                    }
                }
            }
        }

        launchSessionGoneStaleChecker()
    }

    private fun clearSessionObserverJob() {
        sessionObserverJob?.cancel()
        staleCheckerJob?.cancel()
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


    private fun emitCloseScreenEvent() {
        viewModelScope.launch {
            _closeScreenEvent.emit(Unit)
        }
    }

    private fun emitShareLinkEvent() {
        viewModelScope.launch {
            _shareLinkEvent.emit(Unit)
        }
    }

    private fun preheatEmojiManager() {
        EmojiManager.getEmoji("😀")
    }

}
