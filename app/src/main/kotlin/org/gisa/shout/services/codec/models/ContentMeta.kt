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

    private fun encodeMessageLength(): String {
        // TODO: Let's assume that Operator Foundation will give us the real implementation of this
        // TODO: Better understand why we need this if two bytes can describe up to an int of 65,535. Is the idea we might want just a byte and a half

        val lengthAsBytes = length.toByte()
        val lengthArray = byteArrayOf(lengthAsBytes)
        return Base64.encodeToString(lengthArray, NO_WRAP)
    }

    private fun encodeMediaType(): String {
       val categoryByte = byteArrayOf(category.byteValue)
       return Base64.encodeToString(categoryByte, NO_WRAP)
    }

    fun encode(): String {
        val encodedMessageLength = encodeMessageLength()
        val encodedMediaType = encodeMediaType()

        val complete = encodedMessageLength + encodedMediaType
        return complete
    }

    companion object {

        fun decode(plaintext: String): ContentMeta {
            val metadata = plaintext.takeLast()
        }

    }


}



