package org.gisa.shout.services.codec.models

import android.util.Base64
import android.util.Base64.NO_WRAP
import org.gisa.shout.services.content.ShoutSMSCategory

/**
 * Content metadata format
 *
 * Shout 1.5 note: For demo purposes let's just assume that we have one byte for length and one byte for categorizing content type.
 * When Operator's library comes in, it will have a more sophisticated metadata header of variable length with presumably more
 * information.
 *
 */

class ContentMeta(val length: Int, val category: ShoutSMSCategory)
{

    private fun encodeMessageLength(): ByteArray {
        // TODO: Let's assume that Operator Foundation will give us the real implementation of this
        // TODO: Better understand why we need this if two bytes can describe up to an int of 65,535. Is the idea we might want just a byte and a half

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

        fun wrapText(plaintext: String, category: ShoutSMSCategory): ByteArray {
            val plaintextBytes = plaintext.toByteArray(Charsets.UTF_8)

            val length = plaintextBytes.size
            val metaBytes = ContentMeta(length, category).encode()
            return metaBytes + plaintextBytes
        }

        fun wrapBytes(plainbytes: ByteArray, category: ShoutSMSCategory): ByteArray {
            val length = plainbytes.size

            val metaBytes = ContentMeta(length, category).encode()
            val plaintextBytes = plaintext.toByteArray(Charsets.UTF_8)
            return metaBytes + plaintextBytes
        }

        // TODO: In Shout 2.0 these will be variable bytes

        fun decode(byteArray: ByteArray): ContentMeta {
            val lengthByte = byteArray[0]
            val categoryByte = byteArray[1]

            val length = lengthByte.toInt()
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



