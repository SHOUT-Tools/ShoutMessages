package org.gisa.shout.services

import android.content.Context
import org.gisa.shout.Constants
import org.gisa.shout.Util
import org.gisa.shout.models.ShoutMessagePart

/**
 * Shout utilities class for encoding tasks, like splitting outgoing messages
 * into encrypted chunks and annotating them with metadata.
 *
 */

class ShoutEncodingUtils(context: Context) {

    fun encode(plaintext: String, threadId: ThreadId, mediaType: ShoutMediaType): List<SendableShoutString> {
        val prependPlaintextWithMediaDigit = indicateImageOrNotWithPrependedNumber(plaintext, mediaType)
        val chunks = encryptionUtils.encryptIntoChunks(prependPlaintextWithMediaDigit, threadId)
        val phoneTextsReadyToSend = annotateChunksWithMetadata(chunks)
        return phoneTextsReadyToSend
    }

    private fun annotateChunksWithMetadata(encryptedChunks: List<EncryptedStringChunk>): List<String> {
        // TODO: Use AnnotatedShout class to make all of this super typesafe...

        val mockPhoneNumber = "6440275" // TODO: Do we need a phone number?
        val bufferId = -1 // TODO: Generate genuine messsage IDs in hex

        return encryptedChunks.mapIndexed { i, encryptedChunk ->
            val isLastOne = (i == encryptedChunks.lastIndex)
            annotateSingleChunk(bufferId, i, isLastOne, encryptedChunk, mockPhoneNumber)
        }
    }

    private fun annotateSingleChunk(messageId: BufferId, index: Int, isLastOne: Boolean, ciphertext: String, phoneNumber: String): String {
        val annotated = ShoutMessagePart(
            messageId.toLong(),
            bufferId = 0, // TODO: Generate incrementing buffer IDs
            concludesMessage = false,
            timestamp = Util.timestamp(),
            index = 0,
            content = ciphertext,
            direction = Constants.MESSAGE_DIRECTION_OUTGOING,
            phone = phoneNumber,        // TODO: Needed?
            isResend = false            // TODO: Implement.
        )
        return annotated.toReadyToSendString
    }


    fun getNumShoutParts(plaintext: String): Int {
        return (plaintext.length / MAX_CONTENT_LENGTH_PER_PART)
    }
}
