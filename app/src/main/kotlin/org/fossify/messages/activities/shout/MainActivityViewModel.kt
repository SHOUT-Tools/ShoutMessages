package org.fossify.messages.activities.shout

import android.content.Context
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.switchMap
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.messagesDb
import org.fossify.messages.extensions.outgoingHandshakeUtils
import org.fossify.messages.extensions.phoneNumberUtils
import org.fossify.messages.extensions.reassemblyUtils
import org.fossify.messages.extensions.sessionUtils
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.extensions.shoutsDb
import org.fossify.messages.interfaces.MessagesDao
import org.fossify.messages.interfaces.SessionsDao
import org.fossify.messages.interfaces.ShoutsDao
import org.fossify.messages.models.Conversation
import tools.shout.mobile.debugging.LoggingUtils
import tools.shout.mobile.models.Session
import tools.shout.mobile.services.content.handlers.HandshakeStep
import tools.shout.mobile.utils.session.SessionUtils
import tools.shout.mobile.utils.codec.ReassemblyUtils
import tools.shout.mobile.utils.content.handlers.OutgoingHandshakeUtils
import tools.shout.mobile.utils.phone.E164PhoneNumber
import tools.shout.mobile.utils.phone.StandardizedPhoneNumberUtils

class MainActivityViewModel: ViewModel() {
    lateinit var sessionsDb: SessionsDao
    lateinit var loggingUtils: LoggingUtils
    lateinit var outgoingHandshakeUtils: OutgoingHandshakeUtils
    lateinit var sessionUtils: SessionUtils
    lateinit var reassemblyUtils: ReassemblyUtils
    lateinit var standardizedPhoneNumberUtils: StandardizedPhoneNumberUtils
    lateinit var shoutsDB: ShoutsDao
    lateinit var messagesDB: MessagesDao


    private val isReady = MutableLiveData(false)

    val sessions: LiveData<List<Session>> = isReady.switchMap { ready ->
        if (ready) {
            sessionsDb.getLiveSessions()
        } else {
            MutableLiveData(emptyList())
        }
    }

    fun setup(context: Context) {
        sessionsDb = context.sessionsDb
        loggingUtils = context.loggingUtils
        outgoingHandshakeUtils = context.outgoingHandshakeUtils
        sessionUtils = context.sessionUtils
        standardizedPhoneNumberUtils = context.phoneNumberUtils
        reassemblyUtils = context.reassemblyUtils
        shoutsDB = context.shoutsDb
        messagesDB = context.messagesDb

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
            sessionUtils.checkOnStaleSessions()
            sessionUtils.launchSessionDaemon()
        }
    }

    private fun cleanupExpiredMessageSegments() {
        viewModelScope.launch(Dispatchers.IO) {
            reassemblyUtils.launchCleanupDaemon()
        }
    }

    suspend fun replyToMissedHandshakes(session: Session) {
        if (session.weStillNeedToCompleteHandshake) {
            outgoingHandshakeUtils.performHandshakeStep(HandshakeStep.COMPLETION, session)
        }
    }

    fun getSessionForPhoneNumber(phoneNumber: String): Session? {
        val standardizedPhoneNumber = standardizedPhoneNumberUtils.standardizeIntoE164(phoneNumber)
        val foundSession = sessionsDb.getSessionWithPhoneNumber(standardizedPhoneNumber)
        return foundSession
    }

    fun getSessions(): List<Session> {
        return sessions.value ?: emptyList()
    }

    fun getShoutSnippetForConversation(conversation: Conversation): String {
        if (getSessionForConversation(conversation) != null) {
            getSessionForConversation(conversation)?.also {
                return it.getSnippetMessage()
            }
        }
        return conversation.snippet
    }

    private fun getSessionForConversation(conversation: Conversation): Session? {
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

    suspend fun setupFullConversationsListIncludingSecureChats(standardConversations: List<Conversation>): List<Conversation> {
        val securePhoneNumbers = getSecurePhoneNumbers()
        val allConversations = mutableListOf<Conversation>()

        return withContext(Dispatchers.IO) {
            for (conversation in standardConversations) {
                val unreadCount = getUnreadMessageCount(conversation, false) ?: 0
                val safePhoneNumber = standardizedPhoneNumberUtils.standardizeIntoE164(conversation.phoneNumber)
                val hasSecureChild = securePhoneNumbers.contains(safePhoneNumber)

                val conversationWithAdditionalData = conversation.copy(
                    unreadCount = unreadCount,
                    isRead = unreadCount <= 0 && conversation.isRead,
                    isParentOfSecureInstance = hasSecureChild
                )
                if (!conversationWithAdditionalData.isArchived && !conversationWithAdditionalData.isCleared) {
                    allConversations.add(conversationWithAdditionalData)
                }
                if (securePhoneNumbers.contains(standardizedPhoneNumberUtils.standardizeIntoE164(conversation.phoneNumber))) {
                    val secureConversation = getSecureConversation(conversation)
                    if (!secureConversation.isSecureArchived) {
                        allConversations.add(secureConversation)
                    }
                }
            }
            allConversations
        }
    }

    private suspend fun getSecureConversation(standardConversation: Conversation): Conversation {
        val unreadCount = getUnreadMessageCount(standardConversation, true) ?: 0
        val secureSnippet = getShoutSnippetForConversation(standardConversation)
        return standardConversation.copy(
            unreadCount = unreadCount,
            isRead = unreadCount == 0,
            snippet = secureSnippet,
            isParentOfSecureInstance = false,
            isSecureInstance = true,
            isArchived = standardConversation.isSecureArchived
        )
    }

    suspend fun getUnreadMessageCount(conversation: Conversation, isSecure: Boolean): Int? {
        return withContext(Dispatchers.IO) {
            if (isSecure) {
                shoutsDB.getUnreadMessageCount(conversation.threadId)
            } else {
                messagesDB.getUnreadMessageCount(conversation.threadId)
            }
        }
    }
}
