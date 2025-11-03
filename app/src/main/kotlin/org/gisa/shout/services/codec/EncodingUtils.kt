package org.gisa.shout.services.codec

import android.content.Context
import android.util.Base64
import android.util.Base64.NO_WRAP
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
 * TODO: Typesafety for content metadata
 * TODO: Typesafety for Shout metadata
 *
 */

class EncodingUtils(context: Context) {
    private var encryptionUtils = context.encryptionUtils

    fun encode(plaintext: String, mediaType: ShoutMediaType, threadId: ThreadId, ): List<SendableShoutString> {
        val plaintextWithContentMetadata = annotatePlaintextWithContentMetadata(plaintext, mediaType)
        val ciphertext = encryptionUtils.encryptWithCipher(plaintextWithContentMetadata, threadId)
        val completeEncryptedBytes = encryptionUtils.secureCiphertextWithEntropyAndAuth(ciphertext)
        val chunks = mapCompleteEncryptedBytesIntoTextChunks(completeEncryptedBytes, threadId)
        val phoneTextsReadyToSend = annotateChunksWithTransportMetadata(chunks)
        return phoneTextsReadyToSend
    }

    fun annotatePlaintextWithContentMetadata(plaintext: String, mediaType: ShoutMediaType): String {
        val lengthBytes = encodeMessageLength(plaintext.length)
        val contentMetadataHeader = getContentMetadataHeader(mediaType)
        // TODO: Prepend the above.
        return plaintext
    }

    fun encodeMessageLength(length: Int): ByteArray {
        // TODO: Let's assume that Operator Foundation will give us the real implementation of this
        // TODO: Better understand why we need this if two bytes can describe up to an int of 65,535
        val lengthAsBytes = length.toByte()
        return byteArrayOf(lengthAsBytes)
    }

    fun getContentMetadataHeader(mediaType: ShoutMediaType): ByteArray {
        return mediaType.value
    }

    fun mapCompleteEncryptedBytesIntoTextChunks(encryptedBytes: ByteArray, threadId: ThreadId): List<EncryptedStringChunk> {
        try {
            val encryptedBase64 = Base64.encodeToString(encryptedBytes, NO_WRAP)
            return encryptedBase64.chunked(MAX_CONTENT_LENGTH_PER_PART)

        } catch(e: Exception) {
            print(e.stackTrace)
            return emptyList()
        }
    }


    // TODO: Break out transport metadata into a separate utils class

    private fun annotateChunksWithTransportMetadata(encryptedChunks: List<EncryptedStringChunk>): List<String> {
        // TODO: Use AnnotatedShout class to make all of this super typesafe...

        val mockPhoneNumber = "6440275" // TODO: Do we need a phone number?
        val bufferId = -1 // TODO: Generate genuine message IDs in hex

        return encryptedChunks.mapIndexed { i, encryptedChunk ->
            val isLastOne = (i == encryptedChunks.lastIndex)
            annotateSingleChunkWithTransportMetadata(bufferId, i, isLastOne, encryptedChunk, mockPhoneNumber)
        }
    }

    private fun annotateSingleChunkWithTransportMetadata(messageId: BufferId, index: Int, isLastOne: Boolean, ciphertext: String, phoneNumber: String): String {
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
