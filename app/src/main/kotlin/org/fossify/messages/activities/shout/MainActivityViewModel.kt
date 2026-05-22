package org.fossify.messages.activities.shout

import android.content.Context
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.switchMap
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.outgoingHandshakeUtils
import org.fossify.messages.extensions.phoneNumberUtils
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.extensions.shoutSessionUtils
import org.fossify.messages.helpers.refreshMessages
import org.fossify.messages.interfaces.ShoutSessionsDao
import org.fossify.messages.models.Conversation
import org.gisa.shout.debugging.LoggingUtils
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.services.content.handlers.OutgoingHandshakeUtils
import org.gisa.shout.services.phone.StandardizedPhoneNumberUtils
import org.gisa.shout.services.session.ShoutSessionUtils

class MainActivityViewModel: ViewModel() {
    lateinit var sessionsDb: ShoutSessionsDao
    lateinit var loggingUtils: LoggingUtils
    lateinit var outgoingHandshakeUtils: OutgoingHandshakeUtils
    lateinit var sessionUtils: ShoutSessionUtils
    lateinit var standardizedPhoneNumberUtils: StandardizedPhoneNumberUtils

    private val isReady = MutableLiveData<Boolean>(false)

    val sessions: LiveData<List<ShoutSession>> = isReady.switchMap { ready ->
        if (ready) {
            sessionsDb.getLiveSessions()
        } else {
            MutableLiveData(emptyList())
        }
    }

    private val _isInShoutMode = MutableLiveData<Boolean>(true)

    val isInShoutMode: LiveData<Boolean> = _isInShoutMode

    fun setup(context: Context) {
        sessionsDb = context.sessionsDb
        loggingUtils = context.loggingUtils
        outgoingHandshakeUtils = context.outgoingHandshakeUtils
        sessionUtils = context.shoutSessionUtils
        standardizedPhoneNumberUtils = context.phoneNumberUtils

        isReady.value = true

        viewModelScope.launch(Dispatchers.IO) {
            handleUnfinishedBusiness()
        }
    }

    // For responding to handshake messages that came in while the app was asleep
    // TODO: Run this periodically to see if any handshakes are stuck.
    suspend fun handleUnfinishedBusiness() {
        sessionsDb.getAll().also {
            it.forEach { session ->
                replyToMissedHandshakes(session)
            }
        }
    }

    fun checkForStuckSessions() {
        viewModelScope.launch(Dispatchers.IO) {
            handleUnfinishedBusiness()
        }
    }

    // TODO: Keep some kind of log of events to make sure we don't duplicate sending a public key

    suspend fun replyToMissedHandshakes(session: ShoutSession) {
        if (session.getSessionState() == ShoutSession.SessionState.INVITER_NEEDS_TO_SEND_PUBLIC_KEY) {
            loggingUtils.log("While we were away, a public key came in from ${session.phoneNumber}.")
            outgoingHandshakeUtils.sendPublicKey(session)
        }
    }

    fun getShoutSessionForPhoneNumber(phoneNumber: String): ShoutSession? {
        val standardizedPhoneNumber = standardizedPhoneNumberUtils.standardizeIntoE164(phoneNumber)
        val foundSession = sessionsDb.getShoutSessionWithPhoneNumber(standardizedPhoneNumber)
        return foundSession
    }

    fun getSessions(): List<ShoutSession> {
        return sessions.value ?: emptyList()
    }

    fun enterShoutMode() {
        _isInShoutMode.value = true
    }

    fun enterVanillaSMSMode() {
        _isInShoutMode.value = false
    }

    val shouldShowShouts: Boolean get() = _isInShoutMode.value == true

    fun getShoutSnippetForConversation(conversation: Conversation): String {
        if (getSessionForConversation(conversation) != null) {
            getSessionForConversation(conversation)?.also {
                return it.getSnippetMessage()
            }
        }
        return conversation.snippet
    }

    private fun getSessionForConversation(conversation: Conversation): ShoutSession? {
        getSessions().also {
            val matches = it.filter { session ->
                session.phoneNumber == conversation.phoneNumber
            }
            return if (matches.isNotEmpty()) { matches[0] } else null
        }
    }


}
