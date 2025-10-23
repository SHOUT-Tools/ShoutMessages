package org.gisa.shout.protocol


import android.content.Context
import org.gisa.shout.Constants
import org.gisa.shout.UtilMisc
import org.gisa.shout.models.ShoutMessagePart
import java.util.Random

// TODO: Double check that this is superseded

class MessageEncoder(context: Context?) {
    private val rng = Random()

    val contentChunkLength: Int // 150 in the original

    init {
        this.contentChunkLength = Constants.ENCODED_SMS_SPLIT_LEN
    }

    fun splitAndAnnotateEncryptedString(encrypted: String, cleanPhone: String, isResend: Boolean = false): List<ShoutMessagePart> {
        val chunkedContent = encrypted.chunked(contentChunkLength)
        val newBufferId = getNewBufferId() // Byte IDs that are sent in the message, as opposed to the longer database key.
        val parts = chunkedContent.mapIndexed { index, chunkValue ->
            ShoutMessagePart(
                bufferId = newBufferId,
                index = index,
                concludesMessage = (index == chunkedContent.lastIndex),
                timestamp = UtilMisc.timestamp(),
                content = chunkValue,
                direction = Constants.MESSAGE_DIRECTION_OUTGOING,
                phone = cleanPhone,
                isResend = false
            )
        }
        return parts
    }

    private fun getNewBufferId():Int {
        return this.rng.nextInt(256)
    }

}
