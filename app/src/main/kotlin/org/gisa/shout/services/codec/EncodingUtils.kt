package org.gisa.shout.services.codec

import android.content.Context
import android.util.Base64
import android.util.Base64.NO_WRAP
import org.fossify.messages.extensions.encryptionUtils
import org.gisa.shout.Constants
import org.gisa.shout.Constants.MAX_CONTENT_LENGTH_PER_PART
import org.gisa.shout.UtilMisc
import org.gisa.shout.models.ShoutMessagePart
import org.gisa.shout.services.codec.models.ContentMeta
import org.gisa.shout.services.content.ShoutSMSCategory
import org.gisa.shout.services.encryption.EncryptedStringChunk

/**
 * Shout utilities class for encoding tasks, like splitting outgoing messages
 * into encrypted chunks and annotating them with metadata.
 *
 * TODO: Answer questions about how many bytes we will need for the content header.
 *
 */

class EncodingUtils(context: Context) {
    private var encryptionUtils = context.encryptionUtils

    // The starting point for all Shout encoding and encrypting of messages (see SendingUtils for handshakes, ratchets, error messages, etc.)
    // TODO: Support data messages too.

    fun encodeAndEncrypt(plaintext: String, category: ShoutSMSCategory, threadId: ThreadId): List<SendableShoutString> {
        val plainBytes = plaintext.toByteArray(Charsets.UTF_8)
        return encodeAndEncryptData(plainBytes, category, threadId)
    }

    fun encodeAndEncryptData(plainBytes: ByteArray, category: ShoutSMSCategory, threadId: ThreadId): List<SendableShoutString> {
        val plainBytesWithContentMetadata = ContentMeta.wrapBytes(plainBytes, category)
        val ciphertext = encryptionUtils.encryptWithCipher(plainBytesWithContentMetadata, threadId)
        val completeEncryptedBytes = encryptionUtils.secureCiphertextWithEntropyAndAuth(ciphertext)
        val chunks = mapCompleteEncryptedBytesIntoTextChunks(completeEncryptedBytes)
        val phoneTextsReadyToSend = annotateChunksWithTransportMetadata(chunks)
        return phoneTextsReadyToSend
    }

    fun annotatePlaintextWithContentMetadata(plaintext: String, mediaType: ShoutSMSCategory): String {
        val contentMetadata = ContentMeta(plaintext.length, mediaType)
        return "${contentMetadata}${plaintext}"
    }

    fun mapCompleteEncryptedBytesIntoTextChunks(encryptedBytes: ByteArray): List<EncryptedStringChunk> {
        val completeEncryptedStringInBase64 = Base64.encodeToString(encryptedBytes, NO_WRAP)
        return completeEncryptedStringInBase64.chunked(MAX_CONTENT_LENGTH_PER_PART)
    }

    fun annotateChunksWithTransportMetadata(encryptedChunks: List<EncryptedStringChunk>): List<String> {
        // TODO: Use AnnotatedShout class to make all of this super typesafe...

        val mockPhoneNumber = "6440275" // TODO: Do we need a phone number?
        val bufferId = -1 // TODO: Generate genuine message IDs in hex

        return encryptedChunks.mapIndexed { i, encryptedChunk ->
            val isLastOne = (i == encryptedChunks.lastIndex)
            annotateSingleChunkWithTransportMetadata(bufferId, i, isLastOne, encryptedChunk, mockPhoneNumber)
        }
    }

    fun annotateSingleChunkWithTransportMetadata(messageId: BufferId, index: Int, isLastOne: Boolean, ciphertext: String, phoneNumber: String): String {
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

    fun getNumShoutParts(plaintext: String): Int {
        return (plaintext.length / MAX_CONTENT_LENGTH_PER_PART)
    }


}
