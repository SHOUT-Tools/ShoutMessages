package org.gisa.shout.services.codec.models

import org.gisa.shout.services.content.handlers.ShoutSMSCategory

/**
 * Content metadata format
 *
 * Shout 1.5 note: For demo purposes let's just assume that we have one byte for length and one byte for categorizing content type.
 * When Operator's library comes in, it will have a more sophisticated metadata header of variable length with presumably more
 * information.
 *
 */

class ContentMeta(val length: Int, val category: ShoutSMSCategory) {

    private fun encodeMessageLength(): ByteArray {
        val lengthAsBytes = length.toByte()
        val lengthArray = byteArrayOf(lengthAsBytes)
        return lengthArray
    }

    fun encode(): ByteArray {
        val encodedMessageLength = encodeMessageLength()
        val encodedMediaType = category.byteValue

        val complete = encodedMessageLength + encodedMediaType
        return complete
    }

    companion object {

        const val LENGTH_BYTE_POSITION = 0 // Note that in Shout 2.0 the length bytes will be variable length.
        const val PURPOSE_BYTE_POSITION = 1

        // TODO: Combine multiple Shout chat, ratchet and control messages in complete encrypted string bundle

        fun prependWithPlainBytes(plaintextBytes: ByteArray, category: ShoutSMSCategory): ByteArray {
            val lengthOfPlaintextBytes = plaintextBytes.size
            val metaBytes = ContentMeta(lengthOfPlaintextBytes, category).encode()
            return metaBytes + plaintextBytes
        }

        fun unhitchFromPlainbytes(combinedPlaintextBody: ByteArray): ByteArray {
            return combinedPlaintextBody.drop(2).toByteArray()

        }

        fun decodeAtStartOfBody(byteArray: ByteArray): ContentMeta {
            val lengthByte = byteArray[LENGTH_BYTE_POSITION]
            val categoryByte = byteArray[PURPOSE_BYTE_POSITION]

            val category = ShoutSMSCategory.entries.firstOrNull {
                it.byteValue == categoryByte
            }
            if (category == null) {
                throw Exception("Could not decode the category byte from this content meta so we couldn't figure out if it was fish or fowl")
            }

            return ContentMeta(lengthByte.toInt(), category)

        }

    }

}
