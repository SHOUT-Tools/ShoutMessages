package tools.shout.mobile.services.content.handlers

import android.content.Context
import org.fossify.messages.extensions.conversationsDB
import org.fossify.messages.extensions.getHandshakeSubId
import org.fossify.messages.extensions.getConversations
import org.fossify.messages.extensions.getThreadId
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.extensions.shoutsDb
import org.fossify.messages.helpers.refreshMessages
import org.fossify.messages.models.Conversation
import tools.shout.mobile.models.Shout
import tools.shout.mobile.utils.misc.Timestamp

/**
 * ContentMessageUtils
 *
 * After a decrypted message has been determined to be a Content type, it is
 * handled here and turned into a chat message. Handles both compressed and
 * uncompressed messages.
 */

class ChatMessageUtils(val context: Context) {
    val conversationsDb = context.conversationsDB
    val shoutsDb = context.shoutsDb
    val sessionsDb = context.sessionsDb
    val loggingUtils = context.loggingUtils

    suspend fun handleDecryptedMessage(bytes: ByteArray, phoneNumber: String, isCompressed: Boolean) {
        val threadId = context.getThreadId(phoneNumber)

        var conversation = conversationsDb.getConversationWithThreadId(threadId)
        if (conversation == null) {
            conversation = context.getConversations(threadId = threadId).firstOrNull()
            if (conversation == null) {
                val session = sessionsDb.getSessionWithPhoneNumber(phoneNumber)
                    ?: throw Exception("Couldn't find shout session for phone number $phoneNumber")
                conversation = Conversation(
                    threadId = threadId,
                    snippet = "",
                    date = Timestamp.inSeconds(),
                    isRead = false,
                    title = session.senderName,
                    contactName = session.senderName,
                    photoUri = "",
                    isGroupConversation = false,
                    phoneNumber = phoneNumber
                )
            }
            conversationsDb.insertOrUpdate(conversation)
        }

        val session = sessionsDb.getSessionWithPhoneNumber(phoneNumber)
        val sessionId = session?.id ?: throw Exception("Couldn't find shout session for phone number $phoneNumber")
        val senderName = session.senderName
        val photoUri = conversation.photoUri

        val plaintext = if (isCompressed) {
            decompress(bytes)
        } else {
            String(bytes, Charsets.UTF_8)
        }

        val newShout = Shout.createNewShout(
            plaintext = plaintext,
            phoneNumber = phoneNumber,
            senderName = senderName,
            sessionId = sessionId,
            isIncoming = true,
            photoUri = photoUri,
            attachment = null,
            subId = context.getHandshakeSubId(phoneNumber),
            context = context
        )
        updateDbWithNewShout(newShout)
    }

    suspend fun updateDbWithNewShout(newShout: Shout) {
        shoutsDb.insertOrUpdate(newShout)
        updateConversationSnippet(newShout)
        refreshMessages()
    }

    suspend fun updateConversationSnippet(newShout: Shout) {
        val session = sessionsDb.getSession(newShout.sessionId) ?: throw Error("No session found for Shout")
        session.snippet = newShout.body.toString()
        sessionsDb.insertOrUpdate(session)
    }

    private fun decompress(bytes: ByteArray): String {
        // Unishox2.decompress(bytes)
        return String(bytes, Charsets.UTF_8)
    }
}
