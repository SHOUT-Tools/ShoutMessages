package org.gisa.shout.services.codec

import android.content.Context
import org.fossify.messages.extensions.encryptionUtils
import org.gisa.shout.Constants
import org.gisa.shout.Constants.MAX_CONTENT_LENGTH_PER_PART
import org.gisa.shout.UtilMisc
import org.gisa.shout.models.ShoutMessagePart
import org.gisa.shout.services.encryption.EncryptedStringChunk

/**
 * Shout utilities class for encoding tasks, like splitting outgoing messages
 * into encrypted chunks and annotating them with metadata.
 *
 */

class EncodingUtils(context: Context) {
    private var encryptionUtils = context.encryptionUtils

    fun encode(plaintext: String, mediaType: ShoutMediaType, threadId: ThreadId, ): List<SendableShoutString> {
        val plaintextWithContentMetadata = annotatePlaintextWithContentMetadata(plaintext, mediaType)
        val ciphertext = encryptionUtils.encryptWithCipher(plaintextWithContentMetadata, threadId)
        val completeEncryptedString = encryptionUtils.secureCiphertextWithEntropyAndAuth(ciphertext)
        val chunks = splitIntoChunks(encrypted, threadId)
        val phoneTextsReadyToSend = annotateChunksWithTransportMetadata(chunks)
        return phoneTextsReadyToSend
    }

    fun annotatePlaintextWithContentMetadata(plaintext: String, mediaType: ShoutMediaType): String {
        // TODO: Prepend length bytes
        // TODO: Prepend metadata header starting with 1-byte type field.
        return plaintext
    }

    fun splitIntoChunks(plaintext: String, threadId: ThreadId): List<EncryptedStringChunk> {
        try {
            if (!VALID_MESSAGE_TYPES.contains(mediaTypeFlag)) {
                throw Error("Tried to encrypt Shout plaintext, but it was missing that digit at the beginning. You know, the one that says if it's a text or picture")
            }

            return encrypted.chunked(MAX_CONTENT_LENGTH_PER_PART)

        } catch(e: Exception) {
            print(e.stackTrace)
            return emptyList()
        }
    }

    private fun annotateChunksWithTransportMetadata(encryptedChunks: List<EncryptedStringChunk>): List<String> {
        // TODO: Use AnnotatedShout class to make all of this super typesafe...

        val mockPhoneNumber = "6440275" // TODO: Do we need a phone number?
        val bufferId = -1 // TODO: Generate genuine message IDs in hex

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
            timestamp = UtilMisc.timestamp(),
            index = 0,
            content = ciphertext,
            direction = Constants.MESSAGE_DIRECTION_OUTGOING,
            phone = phoneNumber,        // TODO: Needed?
            isResend = false            // TODO: Implement.
        )
        return annotated.toReadyToSendString
    }

    // TODO: Wire this back up to UI activity.
    fun getNumShoutParts(plaintext: String): Int {
        return (plaintext.length / MAX_CONTENT_LENGTH_PER_PART)
    }


}
