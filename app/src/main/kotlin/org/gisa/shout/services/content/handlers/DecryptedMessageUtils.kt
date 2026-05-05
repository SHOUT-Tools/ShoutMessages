package org.gisa.shout.services.content.handlers

import android.content.Context
import org.fossify.messages.extensions.chatMessageUtils
import org.fossify.messages.extensions.dataMessageUtils
import org.fossify.messages.extensions.errorMessageUtils
import org.fossify.messages.extensions.incomingHandshakeMessagesUtils
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.models.shout.ThreadId
import org.gisa.shout.Constants
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.services.codec.BufferId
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


class DecryptedMessageUtils(val context: Context) {
    val incomingHandshakeMessageUtils = context.incomingHandshakeMessagesUtils
    val shoutSessionsDb = context.sessionsDb
    val errorMessageUtils = context.errorMessageUtils
    val dataMessageUtils = context.dataMessageUtils
    val contentMessageUtils = context.chatMessageUtils

    // TODO: Use buffer ID to manage relationship between placeholder, finished Shout.
    suspend fun handleFreshlyDecryptedMessage(decryptedBytes: ByteArray, phoneNumber: String, threadId: ThreadId, bufferId: BufferId) {
        val contentMeta = ContentMeta.decodeAtStartOfBody(decryptedBytes)
        val length = contentMeta.length // TODO: Use for looping through multiple short messages

        val category = contentMeta.category

        val session =
            shoutSessionsDb.getShoutSessionWithPhoneNumber(phoneNumber)

        val payloadBytes = decryptedBytes.drop(2) .toByteArray()

        // TODO: Deprecate the need for ThreadId here, we only need e.164 phone number as our primary ID.

        val conversationRecord = ShoutConversationRecord(
            threadId = threadId,
            phoneNumber = phoneNumber,
            session = session,     // The only time a blank session is OK is if we are still handshaking.
            bufferId = bufferId     // This is used to manage relationship between message parts, placeholder, Shout
        )

        assignMessageToAppropriateHandler(payloadBytes, category, conversationRecord)
    }

    // TODO: DRY

    private suspend fun assignMessageToAppropriateHandler(decryptedBytes: ByteArray, category: ShoutSMSCategory, shoutConversation: ShoutConversationRecord) {

        when(category) {
            ShoutSMSCategory.CONTENT_COMPRESSED, ShoutSMSCategory.CONTENT_UNCOMPRESSED-> contentMessageUtils.handleDecryptedMessage(decryptedBytes, shoutConversation)
            ShoutSMSCategory.HANDSHAKE -> incomingHandshakeMessageUtils.handleDecryptedMessage(decryptedBytes, shoutConversation)
            ShoutSMSCategory.RATCHET -> { }     // TODO: Check if we can retire this enum case
            ShoutSMSCategory.ERROR -> errorMessageUtils.handleDecryptedMessage(decryptedBytes, shoutConversation)
            ShoutSMSCategory.DATA -> dataMessageUtils.handleDecryptedMessage(decryptedBytes, shoutConversation)
        }
    }

}
