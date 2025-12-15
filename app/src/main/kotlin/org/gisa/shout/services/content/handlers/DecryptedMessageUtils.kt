package org.gisa.shout.services.content.handlers

import android.content.Context
import org.fossify.messages.extensions.chatMessageUtils
import org.fossify.messages.extensions.dataMessageUtils
import org.fossify.messages.extensions.errorMessageUtils
import org.fossify.messages.extensions.incomingHandshakeMessagesUtils
import org.fossify.messages.models.shout.ThreadId
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.services.codec.models.ContentMeta
import kotlin.ByteArray

// TODO: Image content becomes Shout attachment

/**
 * ContentMessageUtils
 *
 * After the incoming message has been decrypted, it is handled here by
 * interpreting content-level metadata.
 *
 * It is then classified as one of several kinds of Shout messages: content,
 * handshake, ratchet, error. Finally, it is dispatched to the appropriate
 * handler.
 */


// TODO: Metadata vs. content switch.

enum class ShoutSMSCategory(val byteValue: Byte) {
    HANDSHAKE(0x48),                    // "H"
    RATCHET(0x52),                      // "R"
    ERROR(0x45),                        // "E"
    CONTENT_COMPRESSED(0x43),           // "C"
    CONTENT_UNCOMPRESSED(0x55),         // "U"
    DATA(0x44)                          // "D"
}

fun ShoutSMSCategory.getCategory(byte: Byte): ShoutSMSCategory? {
    return ShoutSMSCategory.entries.firstOrNull {
        it.byteValue == byte
    }
}


class DecryptedMessageUtils(context: Context) {
    val incomingHandshakeMessageUtils = context.incomingHandshakeMessagesUtils
    val errorMessageUtils = context.errorMessageUtils
    val dataMessageUtils = context.dataMessageUtils
    val contentMessageUtils = context.chatMessageUtils

    fun handleFreshlyDecryptedMessage(decryptedBytes: ByteArray, threadId: ThreadId) {
        val contentMeta = ContentMeta.decodeAtStartOfBody(decryptedBytes)
        val length = contentMeta.length // TODO: Use for looping through multiple short messages
        val category = contentMeta.category

        val payloadBytes = decryptedBytes.drop(2) .toByteArray()

        assignMessageToAppropriateHandler(payloadBytes, category, threadId)
    }


    private fun assignMessageToAppropriateHandler(decryptedBytes: ByteArray, category: ShoutSMSCategory, sessionId: ShoutSessionId) {
        when(category) {
            ShoutSMSCategory.CONTENT_COMPRESSED, ShoutSMSCategory.CONTENT_UNCOMPRESSED-> contentMessageUtils.handleDecryptedMessage(decryptedBytes, sessionId)
            ShoutSMSCategory.HANDSHAKE -> incomingHandshakeMessageUtils.handleDecryptedMessage(decryptedBytes, sessionId)
            ShoutSMSCategory.RATCHET -> TODO("Ratchet not yet implemented")
            ShoutSMSCategory.ERROR -> errorMessageUtils.handleDecryptedMessage(decryptedBytes, sessionId)
            ShoutSMSCategory.DATA -> dataMessageUtils.handleDecryptedMessage(decryptedBytes, sessionId)
        }
    }


}
