package org.gisa.shout.services.content.handlers

import android.content.Context
import org.fossify.messages.extensions.conversationsDB
import org.fossify.messages.extensions.getHandshakeSubId
import org.fossify.messages.extensions.getThreadId
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.extensions.shoutsDB
import org.fossify.messages.helpers.refreshMessages
import org.gisa.shout.models.Shout
import org.gisa.shout.utils.content.handlers.IDecryptedContentHandler

/**
 * ContentMessageUtils
 *
 * After a decrypted message has been determined to be a Content type, it is
 * handled here and turned into a chat message. Handles both compressed and
 * uncompressed messages.
 */

class ChatMessageUtils(val context: Context): IDecryptedContentHandler {
    val conversationsDb = context.conversationsDB
    val shoutsDb = context.shoutsDB
    val sessionsDb = context.sessionsDb
    val loggingUtils = context.loggingUtils

    override suspend fun handleDecryptedMessage(bytes: ByteArray, phoneNumber: String) {
        val threadId = context.getThreadId(phoneNumber)

        val conversation = conversationsDb.getConversationWithThreadId(threadId)
            ?: throw Error("Couldn't find conversation for handling decrypted message in threadId ${threadId}")

        val sessionId = sessionsDb.getShoutSessionWithPhoneNumber(phoneNumber)?.id ?: throw Error("Couldn't find shout session for phone number")
        val photoUri = conversation.photoUri

        val plaintext = String(bytes, Charsets.UTF_8)
        loggingUtils.log("Decrypted chat message: $plaintext")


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

    // TODO: Smarter snippet
    suspend fun updateConversationSnippet(newShout: Shout) {
        try {
            val session = sessionsDb.getShoutSession(newShout.sessionId) ?: throw Error("No session found for Shout")
            session.snippet = newShout.body
            sessionsDb.insertOrUpdate(session)
        }
        catch(e: Error) {
            print(e.stackTrace)
        }
    }

}
