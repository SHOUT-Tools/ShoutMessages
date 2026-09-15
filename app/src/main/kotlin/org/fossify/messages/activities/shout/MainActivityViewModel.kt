package org.fossify.messages.activities.shout

import android.content.Context
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.switchMap
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.messagesDB
import org.fossify.messages.extensions.outgoingHandshakeUtils
import org.fossify.messages.extensions.phoneNumberUtils
import org.fossify.messages.extensions.reassemblyUtils
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.extensions.shoutSessionUtils
import org.fossify.messages.extensions.shoutsDB
import org.fossify.messages.interfaces.MessagesDao
import org.fossify.messages.interfaces.ShoutSessionsDao
import org.fossify.messages.interfaces.ShoutsDao
import org.fossify.messages.models.Conversation
import tools.shout.mobile.debugging.LoggingUtils
import tools.shout.mobile.models.ShoutSession
import tools.shout.mobile.services.session.ShoutSessionUtils
import tools.shout.mobile.utils.codec.ReassemblyUtils
import tools.shout.mobile.utils.content.handlers.OutgoingHandshakeUtils
import tools.shout.mobile.utils.phone.E164PhoneNumber
import tools.shout.mobile.utils.phone.StandardizedPhoneNumberUtils

class MainActivityViewModel: ViewModel() {
    lateinit var sessionsDb: ShoutSessionsDao
    lateinit var loggingUtils: LoggingUtils
    lateinit var outgoingHandshakeUtils: OutgoingHandshakeUtils
    lateinit var sessionUtils: ShoutSessionUtils
    lateinit var reassemblyUtils: ReassemblyUtils
    lateinit var standardizedPhoneNumberUtils: StandardizedPhoneNumberUtils
    lateinit var shoutsDB: ShoutsDao
    lateinit var messagesDB: MessagesDao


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
        reassemblyUtils = context.reassemblyUtils
        shoutsDB = context.shoutsDB
        messagesDB = context.messagesDB

        isReady.value = true

        viewModelScope.launch(Dispatchers.IO) {
            launchMaintenanceTasks()
        }

    }

    private fun launchMaintenanceTasks() {
        catchUpOnPublicKeys()
        cleanupExpiredMessageSegments()
    }

    // For responding to public keys that came in while the app was asleep
    fun catchUpOnPublicKeys() {
        viewModelScope.launch(Dispatchers.IO) {
            sessionsDb.getAll().also {
                it.forEach { session ->
                    replyToMissedHandshakes(session)
                }
            }
            sessionUtils.launchSessionDaemon()
        }
    }

    private fun cleanupExpiredMessageSegments() {
        viewModelScope.launch(Dispatchers.IO) {
            reassemblyUtils.launchCleanupDaemon()
        }
    }

    suspend fun replyToMissedHandshakes(session: ShoutSession) {
        if (session.weOwePublicKey) {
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

    fun getSecurePhoneNumbers(): List<E164PhoneNumber> {
        return sessions.value?.map { session ->
            session.phoneNumber
        } ?: emptyList()
    }

    fun getFullConversationsListIncludingSecureChats(basicConversations: List<Conversation>): List<Conversation> {
        val securePhoneNumbers = getSecurePhoneNumbers()
        val allConversations = mutableListOf<Conversation>()
        basicConversations.forEach {
            allConversations.add(it)
            if (securePhoneNumbers.contains(standardizedPhoneNumberUtils.standardizeIntoE164(it.phoneNumber))) {
                val secureConversation = it.copy(isSecureInstance = true)
                allConversations.add(secureConversation)
            }
        }
        return allConversations
    }

    // TODO: Does this instead need session ID for correct Shout count?
    suspend fun getUnreadMessageCount(conversation: Conversation): Int? {
        return withContext(Dispatchers.IO) {
            if (conversation.isSecureInstance) {
                shoutsDB.getUnreadMessageCount(conversation.threadId)
            } else {
                messagesDB.getUnreadMessageCount(conversation.threadId)
            }
        }
    }

    fun getUnreadMessageCountSync(conversation: Conversation): Int {
        return try {
            runBlocking(Dispatchers.IO) {
                if (conversation.isSecureInstance) {
                    shoutsDB.getUnreadMessageCount(conversation.threadId)
                } else {
                    messagesDB.getUnreadMessageCount(conversation.threadId)
                }
            }
        } catch (e: Exception) {
            0
        }
    }


}
