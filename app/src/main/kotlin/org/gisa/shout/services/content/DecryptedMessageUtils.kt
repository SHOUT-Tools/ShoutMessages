package org.gisa.shout.services.content

import android.content.Context
import org.fossify.messages.extensions.handshakeUtils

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



class DecryptedMessageUtils(context: Context) {

    val handshakeUtils = context.handshakeUtils

    enum class ShoutSMSCategory(byteValue: Byte) {
        HANDSHAKE(0x48),
        RATCHET(0x52),
        ERROR(0x45),
        CONTENT_COMPRESSED(0x43),
        CONTENT_UNCOMPRESSED(0x55),
        DATA(0x44)
    }

    fun handleFreshlyDecryptedMessage(decryptedString: Plaintext) {
        // TODO: We can build this into our Shout 1.5 test so that we can handle, at minimum, handshakes.
        val category: ShoutSMSCategory = categorizeDecryptedMessage(decryptedString)

        assignMessageToAppropriateHandler(decryptedString, category)
    }

    fun categorizeDecryptedMessage(plaintext: String): ShoutSMSCategory {
        return ShoutSMSCategory.CONTENT_COMPRESSED
//        val getPurposeByte = getPurposeByte(plaintext)
//        return getCategoryFromPurposeByte(plaintext)
//        TODO("Not implemented yet")
    }

    private fun assignMessageToAppropriateHandler(decryptedString: Plaintext, category: ShoutSMSCategory) {
        when(category) {
            ShoutSMSCategory.HANDSHAKE -> handshakeMessageUtils.handleHandshakeMessage()
            ShoutSMSCategory.RATCHET -> TODO("Double ratchet not yet implemented")
            ShoutSMSCategory.ERROR -> errorUtils.handleErrorMessage()
            ShoutSMSCategory.CONTENT_COMPRESSED, ShoutSMSCategory.CONTENT_UNCOMPRESSED-> contentMessageUtils.handleMessage(decryptedString, category)
            ShoutSMSCategory.DATA -> dataMessageUtils.handleMessage(decryptedString)
        }
    }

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

    // TODO: This will not be hard-coded but dynamically detected from leading purpose byte

    private fun getCategoryFromPurposeByte(plaintext: String): ShoutSMSCategory {
        TODO("Not implemented yet")
    }

    private fun getPurposeByte(plaintext: String): Byte {
        TODO("Not implemented yet")
    }

}
