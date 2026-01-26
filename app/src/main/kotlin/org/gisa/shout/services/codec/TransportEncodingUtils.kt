package org.gisa.shout.services.codec

import android.content.Context
import android.util.Base64
import android.util.Base64.NO_WRAP
import org.fossify.messages.extensions.encryptionUtils
import org.fossify.messages.models.shout.ShoutOngoingStatus
import org.fossify.messages.models.shout.ShoutTransportMeta
import org.fossify.messages.models.shout.ThreadId
import org.gisa.shout.Constants
import org.gisa.shout.Constants.MAX_CONTENT_LENGTH_PER_PART
import org.gisa.shout.UtilMisc
import org.gisa.shout.models.ShoutMessagePart
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.services.codec.models.ContentMeta
import org.gisa.shout.services.content.handlers.ShoutSMSCategory
import org.gisa.shout.services.encryption.EncryptedStringChunk
import kotlin.random.Random

/**
 * Shout utilities class for encoding tasks, like splitting outgoing messages
 * into encrypted chunks and annotating them with metadata.
 *
 * TODO: Implement resend
 * TODO: Make sure we do not repeat random numbers for buffer ID
 *
 */

class TransportEncodingUtils(context: Context) {
    private var encryptionUtils = context.encryptionUtils
    private val randomNumberGenerator = Random

    // EncodeAndEncrypt() is the starting point for all Shout encoding and encrypting of chat messages (see SendingUtils for handshakes, ratchets, error messages, etc.)

    fun encodeAndEncrypt(untouchedPlaintext: String, category: ShoutSMSCategory, sessionId: ShoutSessionId): List<SendableShoutString> {
        val plainBytes = untouchedPlaintext.toByteArray(Charsets.UTF_8)
        return encodeAndEncryptData(plainBytes, category, sessionId)
    }

    fun encodeAndEncryptData(plainBytes: ByteArray, category: ShoutSMSCategory, sessionId: ShoutSessionId): List<SendableShoutString> {

        val plainBytesWithContentMetadata = ContentMeta.hitchUpToPlainbytes(plainBytes, category)

        validatePlainBytesWithContentMetadata(plainBytesWithContentMetadata)

        val ciphertext = encryptionUtils.encryptWithCipher(plainBytesWithContentMetadata, sessionId)

        // Note: For demo purposes we've disabled the nonce + auth that
//        val completeEncryptedBytes = encryptionUtils.secureCiphertextWithEntropyAndAuth(ciphertext)

        // TODO: Validate byte array size here? Is it supposed to be padded or what?

        val chunks = breakCompleteEncryptedBytesIntoTextChunks(ciphertext)

        // A buffer ID represents a single message that can be split up on this phone, sent and then recombined on the other phone. Might rename it to something like parentMessageID, or completeMessageID or recombinedMessageID...
        val bufferId = generateNewBufferId() // TODO: Avoid repeats/collisions.

        val phoneTextsReadyToSend = annotateTextChunksWithTransportMetadata(chunks, bufferId)
        return phoneTextsReadyToSend
    }

    private fun validatePlainBytesWithContentMetadata(bytes: ByteArray) {
        val contentMetadata = ContentMeta.decodeAtStartOfBody(bytes)
        val length = contentMetadata.length
        val category = contentMetadata.category

//        assert(length > 0)
    }

    fun breakCompleteEncryptedBytesIntoTextChunks(encryptedBytes: ByteArray): List<EncryptedStringChunk> {
        val completeEncryptedStringInBase64 = Base64.encodeToString(encryptedBytes, NO_WRAP)
        return completeEncryptedStringInBase64.chunked(MAX_CONTENT_LENGTH_PER_PART)
    }

    fun annotateTextChunksWithTransportMetadata(encryptedChunks: List<EncryptedStringChunk>, bufferId: Int): List<String> {
        return encryptedChunks.mapIndexed { i, encryptedChunk ->
            val ongoingStatus = getOngoingStatusBasedOnLastOneOrNot(i, encryptedChunks.lastIndex)

            val newTransportMetadata = ShoutTransportMeta(
                bufferId = bufferId,
                segmentIndex = i,
                ongoingStatus = ongoingStatus
            )

            val annotated = newTransportMetadata.hitchToEncryptedString(encryptedChunk)
            annotated
        }
    }

    fun getOngoingStatusBasedOnLastOneOrNot(i: Int, lastIndex: Int): ShoutOngoingStatus {
        val isLastOne = (i == lastIndex)
        return if (isLastOne) {
            ShoutOngoingStatus.MESSAGE_CONCLUDES
        } else {
            ShoutOngoingStatus.MESSAGE_CONTINUES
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
            phone = phoneNumber,        // TODO: Needed? It's the sender.
            isResend = false            // TODO: Implement.
        )
        return annotated.toReadyToSendString
    }

    fun getNumShoutParts(plaintext: String): Int {
        return (plaintext.length / MAX_CONTENT_LENGTH_PER_PART)
    }

}
