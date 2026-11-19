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
import org.fossify.messages.extensions.config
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
import tools.shout.mobile.models.SecureSession
import tools.shout.mobile.models.ShoutSessionId
import tools.shout.mobile.ratchets.Ratchets
import tools.shout.mobile.services.content.handlers.IncomingHandshakeMessagesUtils
import tools.shout.mobile.services.content.handlers.HandshakeStep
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
    val hasLesserButtonEmphasis: Boolean = false,
    val isSending: Boolean = false,
    val hasCommitedToHandshake: Boolean = false,
    val hasFinished: Boolean = false,
    val isVerifying: Boolean = false,
    val shouldShowProgress: Boolean = false,
    val elapsedTimeText: String? = null,
    val shouldShowElapsedTime: Boolean = false,
    val hasFailedVerification: Boolean = false,
    val isRetryState: Boolean = false
)

class NewHandshakeViewModel: ViewModel() {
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
            acceptInviteFromButton()
        }
    }

    val buttonConfirmingCodesDoMatch: HandshakeButtonAction = { context: Context ->
        onClickTheyMatch(context)
    }

    val buttonMismatchAction: HandshakeButtonAction = { context: Context ->
        onClickMismatch()
    }

    val buttonResendInviteAction: HandshakeButtonAction = { context: Context ->
        viewModelScope.launch(Dispatchers.IO) {
            sendInvitation()
        }
    }

    val buttonCancelAction: HandshakeButtonAction = { context: Context ->
        deleteSession {
            emitCloseScreenEvent()
        }
    }

    val buttonShareLinkAction: HandshakeButtonAction = { context: Context ->
        emitShareLinkEvent()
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

    private fun getNewUIState(session: SecureSession): HandshakeUiState {
        session.getSessionState().also {

            if (session.isVerifying) {
                calculateVerificationCode(session)
            }

            // TODO: Deprecate
            val isRetry = it == SecureSession.SessionState.FAILED_VERIFICATION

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
                hasLesserButtonEmphasis = getHasLesserButtonEmphasisForState(it),
                isSending = false,
                hasCommitedToHandshake = getHasCommittedToHandshake(it),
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
    var name = "User"
    var verificationCodeDescription: String = "emojis"
    var phoneNumber: String? = null
    val HEADLINE_INVITE get() = "Does $name have Shout Messages?"
    val HEADLINE_ACCEPT_INVITE = "Invite Received"
    val HEADLINE_PROCESSING = "Processing..."
    val HEADLINE_VERIFY = "Verify"
    val HEADLINE_RETRY = "Retry"
    val HEADLINE_FAILED_VERIFICATION = "Codes don't match"

    val HEADLINE_STALE_WAITING_FOR_ACCEPTANCE = "Try again to invite?"
    val HEADLINE_STALE_WAITING_FOR_PUBLIC_KEY = "Try again to accept?"

    val BLURB_CONFIRM_HAS_SHOUT get() = "To be able to start a new chat with $name, make sure they have Shout Messages installed on their device."
    val BLURB_ACCEPT_INVITE get() = "$name has invited you to a secure chat.\nAccept the invite to get started."
    val BLURB_INVITER_WAITING get() = "You've started a secure chat with $name. Waiting for $name to accept the invite."

    val BLURB_PROCESSING_INVITER get() = "$name accepted your invite. This won't take long..."
    val BLURB_PROCESSING_INVITEE get() = "You've accepted $name's invite. This won't take long..."
    val BLURB_VERIFY get() = "Check to see if the $verificationCodeDescription match the code shown to $name. Ask in-person or in a separate channel so that you know you're connecting with the person you intend to talk to."

    val BLURB_LOADING = ""
    val BLURB_FAILED_VERIFICATION get() = "The person you want to connect with did not verify matching $verificationCodeDescription with you. If you believe this was done by mistake, send a new invite to start again."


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
        this.sessionId = sessionId
        this.phoneNumber = phoneNumber
        incomingHandshakeUtils = context.incomingHandshakeMessagesUtils
        outgoingHandshakeUtils = context.outgoingHandshakeUtils
        loggingUtils = context.loggingUtils

        this.isInvitingParty = isInvitingParty
        shoutSessionDb = context.sessionsDb
        sessionUtils = context.shoutSessionUtils

        if (!context.config.useEmojiVerification) {
            verificationCodeDescription = "numbers"
        }

        observeSession(sessionId)
    }

    // Button actions
    suspend fun sendInvitation() {
        val latest = shoutSessionDb?.getShoutSession(sessionId!!)
        latest!!.localUserHasJoinedHandshake = true
        shoutSessionDb?.update(latest)

        val handshakeEvent = ShoutHandshakeAction.OutgoingHandshakeEvent(HandshakeStep.INVITE, sessionId!!, phoneNumber!!)
        outgoingHandshakeUtils!!.performHandshakeStep(handshakeEvent, isInvitingParty!!)
    }

    // TODO: Clarify logic here, this is no longer just send public key
    suspend fun sendPublicKey() {
        // The invitee sends a public key via a button press, but the inviter does it passively
        // and may not necessarily be on this screen. See IncomingHandshakeUtils

        val latest = shoutSessionDb?.getShoutSession(sessionId!!)
        latest!!.localUserHasSentCompletion = true
        shoutSessionDb?.update(latest)

        if (isInvitingParty!!) {
            return
        }
        else {
            acceptInviteFromButton()
        }
    }

    // This is for invitee. The inviter will do this automatically from the incoming util.
    private suspend fun acceptInviteFromButton() {
        if (isInvitingParty!!) { return }

        require(sessionId != null && phoneNumber != null) { "Missing session or phone number when sending public key "}

        val session = shoutSessionDb?.getShoutSession(sessionId!!)
        session!!.localUserHasSentCompletion = true
        withContext(Dispatchers.IO) {
            shoutSessionDb?.update(session)
        }

        val handshakeEvent = ShoutHandshakeAction.OutgoingHandshakeEvent(HandshakeStep.ACCEPTANCE, session.id!!, phoneNumber!!)
        outgoingHandshakeUtils!!.performHandshakeStep(handshakeEvent, isInvitingParty!!)
    }

    fun resetSession() {
        viewModelScope.launch(Dispatchers.IO) {
            clearSessionObserverJob()
            sessionUtils?.establishWithContact(true, phoneNumber!!, name)?.also {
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

    // Begin: Verification

    fun calculateVerificationCode(session: SecureSession) {
        if (verificationCode.value != null) { return }

        viewModelScope.launch(Dispatchers.IO) {
            val newVerificationCode = incomingHandshakeUtils!!.getVerificationCode(session, isInvitingParty!!)
            withContext(Dispatchers.Main) {
                verificationCode.value = newVerificationCode
            }
        }
    }

    private fun getHeadlineForState(state: SecureSession.SessionState): String {
        return when(state) {
            SecureSession.SessionState.INVITER_NEEDS_TO_SEND_INVITE -> HEADLINE_INVITE
            SecureSession.SessionState.INVITEE_NEEDS_TO_ACCEPT_INVITE -> HEADLINE_ACCEPT_INVITE
            SecureSession.SessionState.INVITER_WAITING_FOR_ACCEPTANCE -> HEADLINE_PROCESSING
            SecureSession.SessionState.INVITEE_WAITING_FOR_COMPLETION -> HEADLINE_PROCESSING
            SecureSession.SessionState.INVITER_NEEDS_TO_COMPLETE_HANDSHAKE -> HEADLINE_PROCESSING
            SecureSession.SessionState.NEEDS_VERIFICATION -> HEADLINE_VERIFY
            SecureSession.SessionState.VERIFIED -> HEADLINE_VERIFY
            SecureSession.SessionState.FAILED_VERIFICATION -> HEADLINE_FAILED_VERIFICATION
        }
    }

    private fun getBlurbForState(state: SecureSession.SessionState): String {
        return when(state) {
            SecureSession.SessionState.INVITER_NEEDS_TO_SEND_INVITE -> BLURB_CONFIRM_HAS_SHOUT
            SecureSession.SessionState.INVITEE_NEEDS_TO_ACCEPT_INVITE -> BLURB_ACCEPT_INVITE
            SecureSession.SessionState.INVITER_WAITING_FOR_ACCEPTANCE -> BLURB_INVITER_WAITING
            SecureSession.SessionState.INVITEE_WAITING_FOR_COMPLETION -> BLURB_PROCESSING_INVITEE
            SecureSession.SessionState.INVITER_NEEDS_TO_COMPLETE_HANDSHAKE -> BLURB_PROCESSING_INVITER
            SecureSession.SessionState.NEEDS_VERIFICATION -> BLURB_VERIFY
            SecureSession.SessionState.VERIFIED -> BLURB_VERIFY
            SecureSession.SessionState.FAILED_VERIFICATION -> BLURB_FAILED_VERIFICATION
        }
    }

    private fun getProgressForState(state: SecureSession.SessionState): Int {
        val numStepsAchieved:Int = when(state) {
            SecureSession.SessionState.INVITER_NEEDS_TO_SEND_INVITE -> 0
            SecureSession.SessionState.INVITEE_NEEDS_TO_ACCEPT_INVITE -> 0
            SecureSession.SessionState.INVITER_WAITING_FOR_ACCEPTANCE -> 1
            SecureSession.SessionState.INVITEE_WAITING_FOR_COMPLETION -> 1
            SecureSession.SessionState.INVITER_NEEDS_TO_COMPLETE_HANDSHAKE -> 2
            SecureSession.SessionState.NEEDS_VERIFICATION -> 3
            SecureSession.SessionState.VERIFIED -> 4
            SecureSession.SessionState.FAILED_VERIFICATION -> 0
        }
        return getProgressPercentage(numStepsAchieved)
    }

    fun getProgressPercentage(numSteps: Int): Int {
        val maxSteps = 5.0
        val steps = numSteps.toFloat()
        val fraction = steps / maxSteps
        val percentageNumber = fraction * 100
        return ceil(percentageNumber).toInt()
    }

    private fun getPrimaryButtonVisibilityForState(state: SecureSession.SessionState): Boolean {
        return when(state) {
            SecureSession.SessionState.INVITER_NEEDS_TO_SEND_INVITE -> true
            SecureSession.SessionState.INVITEE_NEEDS_TO_ACCEPT_INVITE -> true
            SecureSession.SessionState.INVITER_WAITING_FOR_ACCEPTANCE -> true
            SecureSession.SessionState.INVITEE_WAITING_FOR_COMPLETION -> false
            SecureSession.SessionState.INVITER_NEEDS_TO_COMPLETE_HANDSHAKE -> false
            SecureSession.SessionState.NEEDS_VERIFICATION -> true
            SecureSession.SessionState.VERIFIED -> false
            SecureSession.SessionState.FAILED_VERIFICATION -> true
        }
    }

    private fun getSecondaryButtonVisibilityForState(state: SecureSession.SessionState): Boolean {
        return when(state) {
            SecureSession.SessionState.INVITER_NEEDS_TO_SEND_INVITE -> true
            SecureSession.SessionState.INVITER_WAITING_FOR_ACCEPTANCE -> true
            SecureSession.SessionState.INVITEE_NEEDS_TO_ACCEPT_INVITE -> true
            SecureSession.SessionState.NEEDS_VERIFICATION -> true
            else -> false
        }
    }

    private fun getVerificationCodeVisibilityForState(state: SecureSession.SessionState): Boolean {
        return when(state) {
            SecureSession.SessionState.NEEDS_VERIFICATION -> true
            else -> false
        }
    }

    private fun getHasLesserButtonEmphasisForState(state: SecureSession.SessionState): Boolean {
        return when(state) {
            SecureSession.SessionState.INVITER_WAITING_FOR_ACCEPTANCE -> true
            SecureSession.SessionState.FAILED_VERIFICATION -> true
            else -> false
        }
    }

    private fun getHasCommittedToHandshake(state: SecureSession.SessionState): Boolean {
        return when(state) {
            SecureSession.SessionState.INVITER_NEEDS_TO_SEND_INVITE -> false
            else -> true
        }
    }

    private fun getPrimaryButtonActionForState(state: SecureSession.SessionState): HandshakeButtonAction? {
        return when(state) {
            SecureSession.SessionState.INVITER_NEEDS_TO_SEND_INVITE -> buttonInvitationAction
            SecureSession.SessionState.INVITEE_NEEDS_TO_ACCEPT_INVITE -> buttonAcceptingAction
            SecureSession.SessionState.INVITER_WAITING_FOR_ACCEPTANCE -> buttonResendInviteAction
            SecureSession.SessionState.INVITEE_WAITING_FOR_COMPLETION -> null
            SecureSession.SessionState.INVITER_NEEDS_TO_COMPLETE_HANDSHAKE -> null
            SecureSession.SessionState.NEEDS_VERIFICATION -> buttonConfirmingCodesDoMatch
            SecureSession.SessionState.FAILED_VERIFICATION -> buttonResendInviteAction
            SecureSession.SessionState.VERIFIED -> null
        }
    }

    private fun getSecondaryButtonActionForState(state: SecureSession.SessionState): HandshakeButtonAction? {
        return when(state) {
            SecureSession.SessionState.NEEDS_VERIFICATION -> buttonMismatchAction
            SecureSession.SessionState.INVITER_NEEDS_TO_SEND_INVITE -> buttonShareLinkAction
            SecureSession.SessionState.INVITER_WAITING_FOR_ACCEPTANCE -> buttonCancelAction
            SecureSession.SessionState.INVITEE_NEEDS_TO_ACCEPT_INVITE -> buttonCancelAction
            SecureSession.SessionState.FAILED_VERIFICATION -> buttonCancelAction
            else -> buttonCancelAction
        }
    }

    private fun getPrimaryButtonLabelForState(state: SecureSession.SessionState): String? {
        return when(state) {
            SecureSession.SessionState.INVITER_NEEDS_TO_SEND_INVITE -> "Yes, they have Shout"
            SecureSession.SessionState.INVITER_WAITING_FOR_ACCEPTANCE -> "Resend Invite"
            SecureSession.SessionState.INVITEE_NEEDS_TO_ACCEPT_INVITE -> "Accept"
            SecureSession.SessionState.NEEDS_VERIFICATION -> "${verificationCodeDescription.capitalize()} Match"
            SecureSession.SessionState.FAILED_VERIFICATION -> "${verificationCodeDescription.capitalize()} Don't Match"
            else -> null
        }
    }

    private fun getSecondaryButtonLabelForState(state: SecureSession.SessionState): String? {
        return when(state) {
            SecureSession.SessionState.INVITER_NEEDS_TO_SEND_INVITE -> "No, share link"
            SecureSession.SessionState.INVITEE_NEEDS_TO_ACCEPT_INVITE -> "Ignore"
            SecureSession.SessionState.NEEDS_VERIFICATION -> "${verificationCodeDescription.capitalize()} Don't Match"
            SecureSession.SessionState.FAILED_VERIFICATION -> "Delete session"
            else -> "Cancel"
        }
    }

    private fun getProgressWheelState(state: SecureSession.SessionState): Boolean {
        return when(state) {
            SecureSession.SessionState.INVITER_WAITING_FOR_ACCEPTANCE,
            SecureSession.SessionState.INVITEE_WAITING_FOR_COMPLETION,
            SecureSession.SessionState.INVITER_NEEDS_TO_COMPLETE_HANDSHAKE -> true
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

//        launchSessionGoneStaleChecker()
    }

    private fun clearSessionObserverJob() {
        sessionObserverJob?.cancel()
        staleCheckerJob?.cancel()
    }

    private fun handleFailureOfMessageToSend(session: SecureSession) {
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


}
