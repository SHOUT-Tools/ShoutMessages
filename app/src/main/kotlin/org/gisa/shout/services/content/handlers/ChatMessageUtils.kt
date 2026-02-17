package org.gisa.shout.services.content.handlers

import android.content.Context
import org.fossify.messages.extensions.conversationsDB
import org.fossify.messages.extensions.shoutSessionsDb
import org.fossify.messages.extensions.shoutsDB
import org.fossify.messages.helpers.refreshMessages
import org.fossify.messages.models.shout.Shout

/**
 * ContentMessageUtils
 *
 * After a decrypted message has been determined to be a Content type, it is
 * handled here and turned into a chat message. Handles both compressed and
 * uncompressed messages.
 */

class ChatMessageUtils(val context: Context): IShoutDecryptHandler {
    val conversationsDb = context.conversationsDB
    val shoutsDb = context.shoutsDB
    val sessionsDb = context.shoutSessionsDb


    override suspend fun handleDecryptedMessage(bytes: ByteArray, shoutConversation: ShoutConversationRecord) {
        val threadId = shoutConversation.threadId

        val conversation = conversationsDb.getConversationWithThreadId(threadId)
            ?: throw Error("Couldn't find conversation for handling decrypted message in threadId ${shoutConversation.threadId}")

        val photoUri = conversation.photoUri

        val plaintext = String(bytes, Charsets.UTF_8)

        val newShout = Shout.createNewShout(plaintext, shoutConversation, photoUri, null, context, true)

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

    // TODO: Create fresh new Shout Session for the prototype if something comes in and we don't expect it.


    // TODO: Move to a content utils function.
    fun getLengthFromPlaintext(plaintext: String): Int {
        // First byte, per Operator Spec tells us how many bytes to grab for length.

        // val numBytes = getNumberOfLengthBytes(plaintext)
        // val allLengthBytes = getLengthBytesFromPlaintext(plaintext, numBytes)
        // val length = parseLengthBytes(allLengthBytes)
        TODO("Implement length bytes detection")
    }

    private fun getNumberOfLengthBytes(plaintext: String): Int {
        TODO("Not implemented yet")
    }
}
