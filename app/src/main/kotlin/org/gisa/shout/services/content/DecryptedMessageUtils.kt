package org.gisa.shout.services.content

import android.content.Context
import org.fossify.messages.extensions.textMessageUtils
import org.fossify.messages.extensions.dataMessageUtils
import org.fossify.messages.extensions.errorMessageUtils
import org.fossify.messages.extensions.handshakeMessageUtils
import org.gisa.shout.services.codec.ThreadId

// TODO: Image content becomes Shout attachment

/**
 * ContentMessageUtils
 *
 * After the incoming message has been decrypted, it is handled here by
 * interpreting content-level metadata.
 *
 * It is then classified as one of several kinds of Shout messages: content,
 * handshake, ratchet, error. Finally, it is passed to the appropriate
 * handler.
 */

typealias Plaintext = String

// TODO: Metadata vs. content switch.

enum class ShoutSMSCategory(byteValue: Byte) {
    HANDSHAKE(0x48),
    RATCHET(0x52),
    ERROR(0x45),
    CONTENT_COMPRESSED(0x43),
    CONTENT_UNCOMPRESSED(0x55),
    DATA(0x44)
}

class DecryptedMessageUtils(context: Context) {

    val handshakeMessageUtils = context.handshakeMessageUtils
    val errorMessageUtils = context.errorMessageUtils
    val dataMessageUtils = context.dataMessageUtils
    val contentMessageUtils = context.textMessageUtils

    // By this point we have shed byte-level things like the 12-byte nonce and 16-byte auth tag
    // TODO: Encode and decode these things.
    fun handleFreshlyDecryptedMessage(decryptedString: Plaintext, threadId: ThreadId) {
        val contentMeta = ContentMeta(decryptedString)
        val length = contentMeta.length
        val category = contentMeta.category

        // TODO: Use "length" to handle multiple messages encoded in one string. Then loop.

        assignMessageToAppropriateHandler(decryptedString, category, threadId)
    }


    private fun assignMessageToAppropriateHandler(decryptedString: Plaintext, category: ShoutSMSCategory, threadId: ThreadId) {
        when(category) {
            ShoutSMSCategory.HANDSHAKE -> handshakeMessageUtils.handleDecryptedMessage(decryptedString, threadId)
            ShoutSMSCategory.RATCHET -> TODO("Ratchet not yet implemented")
            ShoutSMSCategory.ERROR -> errorMessageUtils.handleDecryptedMessage(decryptedString, threadId)
            ShoutSMSCategory.CONTENT_COMPRESSED, ShoutSMSCategory.CONTENT_UNCOMPRESSED-> contentMessageUtils.handleDecryptedMessage(decryptedString, threadId)
            ShoutSMSCategory.DATA -> dataMessageUtils.handleDecryptedMessage(decryptedString, threadId)
        }
    }

    // TODO: This will not be hard-coded but dynamically detected from leading purpose byte



}


class ContentMeta(val plaintext: String) {
    val length = extractEncodedLength(plaintext)
    val category = categorizeDecryptedMessage(plaintext)

    // TODO: Multiple length??
    fun extractEncodedLength(plaintext: String): Int {
        // TODO: Get first byte, it tells us how many bytes to count for length
        // TODO: Count those bytes
        // TODO: Handle multiple messages in one SMS?
        TODO("Have not yet implemented length")
    }

    fun categorizeDecryptedMessage(plaintext: String): ShoutSMSCategory {
        return ShoutSMSCategory.CONTENT_COMPRESSED
//        val getPurposeByte = getPurposeByte(plaintext)
//        return getCategoryFromPurposeByte(plaintext)
//        TODO("Not implemented yet")
    }

    private fun getCategoryFromPurposeByte(plaintext: String): ShoutSMSCategory {
        TODO("Not implemented yet")
    }

    private fun getPurposeByte(plaintext: String): Byte {
        TODO("Not implemented yet")
    }

}
