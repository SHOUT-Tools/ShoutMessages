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
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.messagesDb
import org.fossify.messages.extensions.outgoingHandshakeUtils
import org.fossify.messages.extensions.phoneNumberUtils
import org.fossify.messages.extensions.reassemblyUtils
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.extensions.shoutSessionUtils
import org.fossify.messages.extensions.shoutsDb
import org.fossify.messages.interfaces.MessagesDao
import org.fossify.messages.interfaces.ShoutSessionsDao
import org.fossify.messages.interfaces.ShoutsDao
import org.fossify.messages.models.Conversation
import tools.shout.mobile.debugging.LoggingUtils
import tools.shout.mobile.models.Shout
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


    private val isReady = MutableLiveData(false)

    val sessions: LiveData<List<ShoutSession>> = isReady.switchMap { ready ->
        if (ready) {
            sessionsDb.getLiveSessions()
        } else {
            MutableLiveData(emptyList())
        }
    }

    val unreadShouts: LiveData<List<Shout>> = isReady.switchMap { ready ->
        if (ready) {
            shoutsDB.getUnreadShouts()
        }
        else {
            MutableLiveData(emptyList())
        }
    }

    fun getUnreadShoutsForPhoneNumber(phoneNumber: E164PhoneNumber): Int? {
        return unreadShouts.value?.filter {
            it.senderPhoneNumber == phoneNumber
        }?.count()
    }

    fun setup(context: Context) {
        sessionsDb = context.sessionsDb
        loggingUtils = context.loggingUtils
        outgoingHandshakeUtils = context.outgoingHandshakeUtils
        sessionUtils = context.shoutSessionUtils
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

    fun setupFullConversationsListIncludingSecureChats(standardConversations: List<Conversation>): List<Conversation> {
        val securePhoneNumbers = getSecurePhoneNumbers()
        val allConversations = mutableListOf<Conversation>()

        runBlocking(Dispatchers.IO) {
            standardConversations.forEach {
                allConversations.add(it.copy(
                    unreadCount = getUnreadMessageCount(it, false) ?: 0
                ))
                if (securePhoneNumbers.contains(standardizedPhoneNumberUtils.standardizeIntoE164(it.phoneNumber))) {
                    val secureConversation = getSecureConversation(it)
                    allConversations.add(secureConversation)
                }
            }
        }
        return allConversations
    }

    private fun getSecureConversation(standardConversation: Conversation): Conversation {
        var unreadCount = 0
        runBlocking(Dispatchers.IO) {
            unreadCount = getUnreadMessageCount(standardConversation, true) ?: 0
        }
        val isRead = unreadCount == 1

        return standardConversation.copy(
            unreadCount = unreadCount,
            isRead = isRead,
            isSecureInstance = true
        )
    }

    suspend fun getUnreadMessageCount(conversation: Conversation, isSecure: Boolean): Int? {
        return if (isSecure) {
            unreadShouts.value?.count {
                it.senderPhoneNumber == conversation.phoneNumber
            }
        } else {
            var unreadMessageCount = 0
            unreadMessageCount = messagesDB.getUnreadMessageCount(conversation.threadId)
            unreadMessageCount
        }
    }
}
