package org.gisa.shout.services.codec

import android.content.Context
import android.util.Base64
import org.fossify.messages.extensions.encryptionUtils
import org.fossify.messages.models.shout.ShoutOngoingStatus
import org.fossify.messages.models.shout.ShoutTransportMeta
import org.gisa.shout.Constants
import org.gisa.shout.Constants.MAX_CONTENT_LENGTH_PER_PART
import org.gisa.shout.UtilMisc
import org.gisa.shout.models.ShoutMessagePart
import org.gisa.shout.services.codec.models.ContentMeta
import org.gisa.shout.services.content.handlers.ShoutSMSCategory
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
        val plainBytesWithContentMetadata = ContentMeta.prependWithPlainBytes(plainBytes, category)
        val plainTextMessage = PlaintextMessage(
            type = PlaintextMessageType.UNCOMPRESSED_TEXT,
            bytes = plainBytesWithContentMetadata,
        )
        val ciphertext = encryptionUtils.encrypt(plainTextMessage, address)

        // TODO: Validate byte array size here? Is it supposed to be padded or what?

        val chunks = breakEncryptedBytesIntoChunks(ciphertext)

        // A buffer ID represents a single message that can be split up on this phone, sent and then recombined on the other phone. Might rename it to something like parentMessageID, or completeMessageID or recombinedMessageID...
        val bufferId = generateNewBufferId() // TODO: Avoid repeats/collisions.

        val phoneTextsAsBytes = annotateChunkedContentWithTransportMeta(chunks, bufferId)

        val sendableTexts = phoneTextsAsBytes.map {
            Base64.encodeToString(it, Base64.NO_WRAP)
        }

        return sendableTexts
    }

    private fun validatePlainBytesWithContentMetadata(bytes: ByteArray) {
        val contentMetadata = ContentMeta.decodeAtStartOfBody(bytes)
        val length = contentMetadata.length
        val category = contentMetadata.category
    }

    fun breakEncryptedBytesIntoChunks(encryptedBytes: ByteArray): List<ByteArray> {
        return encryptedBytes.chunkedBy(MAX_CONTENT_LENGTH_PER_PART)
    }


    fun annotateChunkedContentWithTransportMeta(encryptedChunks: List<ByteArray>, bufferId: Int): List<ByteArray> {
        return encryptedChunks.mapIndexed { i, encryptedChunk ->
            val ongoingStatus = getOngoingStatusBasedOnLastOneOrNot(i, encryptedChunks.lastIndex)

            val newTransportMetadata = ShoutTransportMeta(
                bufferId = bufferId,
                segmentIndex = i,
                ongoingStatus = ongoingStatus
            )

            val annotated = newTransportMetadata.prependToEncryptedString(encryptedChunk)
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
        val chunks = Base64
            .encodeToString(bytes, Base64.NO_WRAP)
            .chunked(MAX_CONTENT_LENGTH_PER_PART)
        return chunks.size + 1
    }

}

fun ByteArray.chunkedBy(chunkSize: Int): List<ByteArray> {
    val result: ArrayList<ByteArray> = ArrayList()
    if (chunkSize <= 0) {
        throw IllegalArgumentException("chunkSize must be larger than 0 but was $chunkSize")
    } else {
        for (chunk in this.indices step chunkSize) {
            result.add(this.copyOfRange(chunk, min(chunk + chunkSize, this.size)))
        }
    }

    return result
}
