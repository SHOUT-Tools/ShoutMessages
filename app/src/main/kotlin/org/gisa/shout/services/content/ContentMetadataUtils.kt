package org.gisa.shout.services.content

import android.content.Context

enum class ShoutSMSCategory(byteValue: Byte) {
    HANDSHAKE(0x48),
    RATCHET(0x52),
    ERROR(0x45),
    CONTENT_COMPRESSED(0x43),
    CONTENT_UNCOMPRESSED(0x55),
    DATA(0x44)
}

/**
 * Utilities for handling metadata that is present in the decrypted plaintext (as opposed to
 * the metadata in the Shout transport layer)
 *
 * @property context Application context
 */

class ContentMetadataUtils(context: Context) {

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
    fun discernMessageCategory(plaintext: String): ShoutSMSCategory {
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
