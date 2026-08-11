package tools.shout.mobile.services.content.handlers

import android.content.Context
import org.fossify.messages.extensions.conversationsDB
import org.fossify.messages.extensions.getHandshakeSubId
import org.fossify.messages.extensions.getThreadId
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.extensions.shoutsDB
import org.fossify.messages.helpers.refreshMessages
import tools.shout.mobile.models.Shout

/**
 * ContentMessageUtils
 *
 * After a decrypted message has been determined to be a Content type, it is
 * handled here and turned into a chat message. Handles both compressed and
 * uncompressed messages.
 */

class ChatMessageUtils(val context: Context) {
    val conversationsDb = context.conversationsDB
    val shoutsDb = context.shoutsDB
    val sessionsDb = context.sessionsDb
    val loggingUtils = context.loggingUtils

    suspend fun handleDecryptedMessage(bytes: ByteArray, phoneNumber: String, isCompressed: Boolean) {
        val threadId = context.getThreadId(phoneNumber)

        val conversation = conversationsDb.getConversationWithThreadId(threadId)
            ?: throw Error("Couldn't find conversation for handling decrypted message in threadId ${threadId}")

        val sessionId = sessionsDb.getShoutSessionWithPhoneNumber(phoneNumber)?.id ?: throw Error("Couldn't find shout session for phone number")
        val photoUri = conversation.photoUri

        val plaintext = if (isCompressed) {
            decompress(bytes)
        } else {
            String(bytes, Charsets.UTF_8)
        }

        loggingUtils.secureLog("Decrypted chat message: $plaintext")

        val newShout = Shout.createNewShout(
            plaintext = plaintext,
            phoneNumber = phoneNumber,
            sessionId = sessionId,
            isIncoming = true,
            photoUri = "#",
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
        val session = sessionsDb.getShoutSession(newShout.sessionId) ?: throw Error("No session found for Shout")
        session.snippet = newShout.body.toString()
        sessionsDb.insertOrUpdate(session)
    }

    private fun decompress(bytes: ByteArray): String {
        // Unishox2.decompress(bytes)
        return String(bytes, Charsets.UTF_8)
    }
}
