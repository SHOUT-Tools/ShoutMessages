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
import org.gisa.shout.services.content.handlers.ShoutSMSCategory
import org.gisa.shout.services.encryption.EncryptedStringChunk
import kotlin.random.Random

/**
 * Shout utilities class for encoding tasks, like splitting outgoing messages
 * into encrypted chunks and annotating them with metadata.
 *
 * TODO: Answer questions about how many bytes we will need for the content header.
 * TODO: Make sure we do not repeat random numbers
 * TODO: Can we split into chunks based on bytes allowed and not chars allowed?
 *
 */

class TransportEncodingUtils(context: Context) {
    private var encryptionUtils = context.encryptionUtils
    private val randomNumberGenerator = Random

    // The starting point for all Shout encoding and encrypting of messages (see SendingUtils for handshakes, ratchets, error messages, etc.)

    fun encodeAndEncrypt(plaintext: String, category: ShoutSMSCategory, threadId: ThreadId): List<SendableShoutString> {
        val plainBytes = plaintext.toByteArray(Charsets.UTF_8)
        return encodeAndEncryptData(plainBytes, category, threadId)
    }

    fun encodeAndEncryptData(plainBytes: ByteArray, category: ShoutSMSCategory, threadId: ThreadId): List<SendableShoutString> {
        val plainBytesWithContentMetadata = ContentMeta.hitchUpToPlainbytes(plainBytes, category)
        val ciphertext = encryptionUtils.encryptWithCipher(plainBytesWithContentMetadata, threadId)
        val completeEncryptedBytes = encryptionUtils.secureCiphertextWithEntropyAndAuth(ciphertext)
        val chunks = breakCompleteEncryptedBytesIntoTextChunks(completeEncryptedBytes)
        val phoneTextsReadyToSend = annotateTextChunksWithTransportMetadata(chunks)
        return phoneTextsReadyToSend
    }

    fun breakCompleteEncryptedBytesIntoTextChunks(encryptedBytes: ByteArray): List<EncryptedStringChunk> {
        val completeEncryptedStringInBase64 = Base64.encodeToString(encryptedBytes, NO_WRAP)
        return completeEncryptedStringInBase64.chunked(MAX_CONTENT_LENGTH_PER_PART)
    }

    fun annotateTextChunksWithTransportMetadata(encryptedChunks: List<EncryptedStringChunk>): List<String> {
        // TODO: Use AnnotatedShout class to make all of this super typesafe...

        val mockPhoneNumber = "6440275" // TODO: Do we need a phone number at all?
        val bufferId = generateNewBufferId()

        return encryptedChunks.mapIndexed { i, encryptedChunk ->
            val isLastOne = (i == encryptedChunks.lastIndex)
            annotateSingleChunkWithTransportMetadata(bufferId, i, isLastOne, encryptedChunk, mockPhoneNumber)
        }
    }


    fun generateNewBufferId(): BufferId {
        print("Warning: We should be checking to make sure we don't have message ID collisions")
        return randomNumberGenerator.nextInt(256)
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
