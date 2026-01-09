package org.gisa.shout.services.content.handlers

import android.content.Context
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.extensions.chatMessageUtils
import org.fossify.messages.extensions.dataMessageUtils
import org.fossify.messages.extensions.demoUtils
import org.fossify.messages.extensions.errorMessageUtils
import org.fossify.messages.extensions.incomingHandshakeMessagesUtils
import org.fossify.messages.extensions.shoutSessionsDb
import org.fossify.messages.models.shout.ThreadId
import org.gisa.shout.Constants
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.services.codec.models.ContentMeta
import kotlin.ByteArray
import kotlin.concurrent.thread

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
    val errorMessageUtils = context.errorMessageUtils
    val dataMessageUtils = context.dataMessageUtils
    val contentMessageUtils = context.chatMessageUtils
    val demoUtils = context.demoUtils
    val sessionDb = context.shoutSessionsDb
    val isPrototypeMode = Constants.PROTOTYPE_MODE

    suspend fun handleFreshlyDecryptedMessage(decryptedBytes: ByteArray, phoneNumber: String, threadId: ThreadId) {
        val contentMeta = ContentMeta.decodeAtStartOfBody(decryptedBytes)
        val length = contentMeta.length // TODO: Use for looping through multiple short messages

        val category = contentMeta.category

        var session = ShoutSession.attemptToFindExistingShoutSession(threadId, phoneNumber, context)

        var newSessionId: ShoutSessionId? = null
        var newSession: ShoutSession? = null

        if (session == null) {
            if (isPrototypeMode) {
                newSessionId = demoUtils.setupPrototypeSession(phoneNumber, threadId)
                newSession = sessionDb.getShoutSession(newSessionId)
            }
            else {
                throw Error("A Shout message came in but we couldn't find a session to handle it")
            }
        }

        val payloadBytes = decryptedBytes.drop(2) .toByteArray()
        
        val shoutConversation = ShoutConversation(
            threadId = threadId,
            phoneNumber = phoneNumber,
            session = session ?: newSession     // The only time a blank session is OK is if we are still handshaking.
        )

        if (isPrototypeMode && shoutConversation.session == null) {
            throw Error("In prototype mode we always need a Session and there's no session to assign the Shout")
        }

        assignMessageToAppropriateHandler(payloadBytes, category, shoutConversation)
    }

    // TODO: DRY


    private suspend fun assignMessageToAppropriateHandler(decryptedBytes: ByteArray, category: ShoutSMSCategory, shoutConversation: ShoutConversation) {

        when(category) {
            ShoutSMSCategory.CONTENT_COMPRESSED, ShoutSMSCategory.CONTENT_UNCOMPRESSED-> contentMessageUtils.handleDecryptedMessage(decryptedBytes, shoutConversation)
            ShoutSMSCategory.HANDSHAKE -> incomingHandshakeMessageUtils.handleDecryptedMessage(decryptedBytes, shoutConversation)
            ShoutSMSCategory.RATCHET -> TODO("Ratchet not yet implemented")
            ShoutSMSCategory.ERROR -> errorMessageUtils.handleDecryptedMessage(decryptedBytes, shoutConversation)
            ShoutSMSCategory.DATA -> dataMessageUtils.handleDecryptedMessage(decryptedBytes, shoutConversation)
        }
    }


}
