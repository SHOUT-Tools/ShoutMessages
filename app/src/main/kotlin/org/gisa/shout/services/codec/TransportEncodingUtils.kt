package org.gisa.shout.services.codec

import android.content.Context
import android.util.Base64
import android.util.Base64.NO_WRAP
import org.fossify.messages.extensions.encryptionUtils
import org.fossify.messages.models.shout.ShoutOngoingStatus
import org.fossify.messages.models.shout.ShoutTransportMeta
import org.gisa.shout.Constants
import org.gisa.shout.Constants.MAX_CONTENT_LENGTH_PER_PART
import org.gisa.shout.UtilMisc
import org.gisa.shout.models.ShoutMessagePart
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.services.codec.models.ContentMeta
import org.gisa.shout.services.content.handlers.ShoutSMSCategory
import org.gisa.shout.services.encryption.EncryptedStringChunk
import org.operatorfoundation.ratchet.PlaintextMessage
import org.operatorfoundation.ratchet.PlaintextMessageType
import kotlin.random.Random
import kotlin.text.chunked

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

    fun encodeAndEncrypt(
        untouchedPlaintext: String,
        category: ShoutSMSCategory,
        address: String
    ): List<SendableShoutString> {
        val plainBytes = untouchedPlaintext.toByteArray(Charsets.UTF_8)
        return encodeAndEncryptData(plainBytes, category, address)
    }

    fun encodeAndEncryptData(
        plainBytes: ByteArray,
        category: ShoutSMSCategory,
        address: String
    ): List<SendableShoutString> {
        val plainBytesWithContentMetadata = ContentMeta.hitchUpToPlainbytes(plainBytes, category)
        val plainTextMessage = PlaintextMessage(
            type = PlaintextMessageType.UNCOMPRESSED_TEXT,
            bytes = plainBytesWithContentMetadata,
        )
        val ciphertext = encryptionUtils.encrypt(plainTextMessage, address)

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

    fun estimateNumTexts(bytes: ByteArray): Int {
        return bytes.chunked(MAX_CONTENT_LENGTH_PER_PART) + 1
    }

    fun getNumShoutParts(plaintext: String): Int {
        return (plaintext.length / MAX_CONTENT_LENGTH_PER_PART)
    }


}
