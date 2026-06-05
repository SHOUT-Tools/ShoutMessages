package org.gisa.shout.utils.codec

import android.content.Context
import android.util.Base64
import org.gisa.shout.utils.misc.TimeUtils
import org.fossify.messages.extensions.encryptionUtils
import org.fossify.messages.extensions.shoutMessagePartsDB
import org.fossify.messages.models.shout.ShoutOngoingStatus
import org.fossify.messages.models.shout.ShoutTransportMeta
import org.gisa.shout.Constants.MAX_CONTENT_BYTES_PER_PART
import org.gisa.shout.MESSAGE_DIRECTION_OUTGOING
import org.gisa.shout.models.ShoutMessagePart
import org.gisa.shout.utils.codec.models.ContentMeta
import org.gisa.shout.utils.content.handlers.ShoutSMSCategory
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
    private var messagePartsDb = context.shoutMessagePartsDB
    private val randomNumberGenerator = Random

    suspend fun encodeAndEncrypt(
        untouchedPlaintext: String,
        category: ShoutSMSCategory,
        address: String
    ): List<SendableShoutString> {
        val plainBytes = untouchedPlaintext.toByteArray(Charsets.UTF_8)
        return encodeAndEncryptData(plainBytes, category, address)
    }

    suspend fun encodeAndEncryptData(
        plainBytes: ByteArray,
        category: ShoutSMSCategory,
        phoneNumber: String
    ): List<SendableShoutString> {
        val plainBytesWithContentMetadata = ContentMeta.prependWithPlainBytes(plainBytes, category)
        val plainTextMessage = PlaintextMessage(
            type = PlaintextMessageType.UNCOMPRESSED_TEXT,
            bytes = plainBytesWithContentMetadata,
        )
        val ciphertext = encryptionUtils.encrypt(plainTextMessage, phoneNumber)

        val chunks = breakEncryptedBytesIntoChunks(ciphertext)

        val parentId = getNextParentId() // TODO: Avoid repeats/collisions.

        val phoneTextsAsBytes = annotateChunkedContentWithTransportMeta(chunks, parentId)

        val sendableTexts = phoneTextsAsBytes.map {
            Base64.encodeToString(it, Base64.NO_WRAP)
        }

        savePartsToDBForPotentialResending(sendableTexts, phoneNumber, parentId)

        return sendableTexts
    }

    private fun validatePlainBytesWithContentMetadata(bytes: ByteArray) {
        val contentMetadata = ContentMeta.decodeAtStartOfBody(bytes)
        val length = contentMetadata.length
        val category = contentMetadata.category
    }

    fun breakEncryptedBytesIntoChunks(encryptedBytes: ByteArray): List<ByteArray> {
        return encryptedBytes
            .toList()
            .chunked(MAX_CONTENT_BYTES_PER_PART)
            .map {
                it.toByteArray()
            }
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


    fun getNextParentId(): BufferId {
        print("Warning: We should be checking to make sure we don't have message ID collisions")
        return randomNumberGenerator.nextInt(256)
    }

    fun estimateNumTexts(bytes: ByteArray): Int {
        val chunks = Base64
            .encodeToString(bytes, Base64.NO_WRAP)
            .chunked(MAX_CONTENT_BYTES_PER_PART)        // TODO: Make accurate and consistent with other method
        return chunks.size + 1
    }

    private suspend fun savePartsToDBForPotentialResending(smsTexts: List<String>, phoneNumber: String, parentId: BufferId) {

            for (indexedText in smsTexts.withIndex()) {
                val i = indexedText.index
                val isConcludingPart: Boolean = (i == smsTexts.count())

                val newMessagePart = ShoutMessagePart(
                    id = 0,
                    content = indexedText.value,
                    parentId = parentId,
                    index = i,
                    direction = MESSAGE_DIRECTION_OUTGOING,
                    timestamp = TimeUtils.getTimestampSeconds(),
                    concludesMessage = isConcludingPart,
                    phone = phoneNumber
                )

                messagePartsDb.insertOrUpdate(newMessagePart)
            }
    }
}
