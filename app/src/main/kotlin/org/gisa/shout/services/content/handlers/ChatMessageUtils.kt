package org.gisa.shout.services.content.handlers

import android.content.Context
import org.fossify.messages.extensions.conversationsDB
import org.fossify.messages.extensions.shoutsDB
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


    override suspend fun handleDecryptedMessage(bytes: ByteArray, shoutConversation: ShoutConversation) {
        val threadId = shoutConversation.threadId

        val conversation = conversationsDb.getConversationWithThreadId(threadId)
            ?: throw Error("Couldn't find conversation for handling decrypted message in threadId ${shoutConversation.threadId}")

        val photoUri = conversation.photoUri

        val plaintext = String(bytes, Charsets.UTF_8)

        val newShout = Shout.createNewShout(plaintext, shoutConversation, photoUri, context)

        updateDbWithNewShout(newShout)
    }

    suspend fun updateDbWithNewShout(newShout: Shout) {
        shoutsDb.insertOrUpdate(newShout)
        updateConversationSnippet(newShout)
    }

    // TODO: Smarter snippet
    suspend fun updateConversationSnippet(newShout: Shout) {
        val encryptedConversation = conversationsDb.getConversationWithThreadId(newShout.threadId)
        encryptedConversation?.shoutSnippet = newShout.body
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
