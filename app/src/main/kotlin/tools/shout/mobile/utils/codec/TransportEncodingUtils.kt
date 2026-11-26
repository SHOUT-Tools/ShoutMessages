package tools.shout.mobile.utils.codec

import android.content.Context
import android.util.Base64
import androidx.core.content.edit
import tools.shout.mobile.utils.misc.Timestamp
import org.fossify.messages.extensions.encryptionUtils
import org.fossify.messages.extensions.shoutMessageSegmentsDb
import tools.shout.mobile.models.ShoutOngoingStatus
import tools.shout.mobile.models.ShoutTransportMeta
import tools.shout.mobile.Constants.MAX_CONTENT_BYTES_PER_PART
import tools.shout.mobile.MESSAGE_DIRECTION_OUTGOING
import tools.shout.mobile.models.ShoutMessageSegment
import tools.shout.mobile.utils.codec.models.ContentMeta
import tools.shout.mobile.utils.content.handlers.ShoutSMSCategory
import org.operatorfoundation.ratchet.models.PlaintextMessage
import org.operatorfoundation.ratchet.models.PlaintextMessageType

/**
 * Shout utilities class for encoding tasks, like splitting outgoing messages
 * into encrypted chunks and annotating them with metadata.
 */

const val MAX_PARENT_ID = 65535
const val MIN_PARENT_ID = 0

class OutgoingMessageSequence(val id: MessageId, val sendableTexts: List<String>, val phoneNumber: String) {

    val total: Int
        get() {
            return sendableTexts.count()
        }

}

class TransportEncodingUtils(val context: Context) {
    private var encryptionUtils = context.encryptionUtils
    private var messagePartsDb = context.shoutMessageSegmentsDb


    suspend fun encodeAndEncryptText(
        untouchedPlaintext: String,
        category: ShoutSMSCategory,
        address: String
    ): OutgoingMessageSequence {
        val shouldCompress = when(category) {
            ShoutSMSCategory.CONTENT_COMPRESSED -> true
            ShoutSMSCategory.CONTENT_UNCOMPRESSED -> false
            else -> throw Exception("Invalid category")
        }

        val plainBytes = if (shouldCompress) {
            compress(untouchedPlaintext)
        } else {
            untouchedPlaintext.toByteArray(Charsets.UTF_8)
        }
        return encodeAndEncryptData(plainBytes, category, address, false)
    }


    suspend fun encodeAndEncryptData(
        plainBytes: ByteArray,
        category: ShoutSMSCategory,
        phoneNumber: String,
        isLargeDataSequence: Boolean
    ): OutgoingMessageSequence {
        val plainBytesWithContentMetadata = ContentMeta.prependPlainBytesWithMetaBytes(plainBytes, category)
        val plainTextMessage = PlaintextMessage(
            type = PlaintextMessageType.UNCOMPRESSED_TEXT,
            bytes = plainBytesWithContentMetadata,
        )

        val encryptResult = encryptionUtils.encryptWithRatchet(plainTextMessage, phoneNumber)
        val chunks = breakEncryptedBytesIntoChunks(encryptResult.ciphertext)
        val messageId = getNextMessageId()
        val withTransportMeta = annotateChunkedContentWithTransportMeta(chunks, messageId, isLargeDataSequence, encryptResult.messageNumber)
        val sendableTexts = withTransportMeta.map {
            Base64.encodeToString(it, Base64.NO_WRAP)
        }

        savePartsToDBForPotentialResending(sendableTexts, phoneNumber, messageId, isLargeDataSequence)
        return OutgoingMessageSequence(messageId, sendableTexts, phoneNumber)
    }


    fun breakEncryptedBytesIntoChunks(encryptedBytes: ByteArray): List<ByteArray> {
        return encryptedBytes
            .toList()
            .chunked(MAX_CONTENT_BYTES_PER_PART)
            .map {
                it.toByteArray()
            }
    }

    fun annotateChunkedContentWithTransportMeta(encryptedChunks: List<ByteArray>, parentMessageId: Int, isData: Boolean, monotonicMessageNumber: Int): List<ByteArray> {
        return encryptedChunks.mapIndexed { segmentIndex, encryptedChunk ->
            val ongoingStatus = getWhetherMessageIsOngoingOrConcludes(segmentIndex, encryptedChunks.lastIndex)

            val newTransportMetadata = ShoutTransportMeta(
                messageId = parentMessageId,
                segmentIndex = segmentIndex,
                ongoingStatus = ongoingStatus,
                isData = isData,
                monotonicMessageNumber = monotonicMessageNumber
            )

            val annotated = newTransportMetadata.prependToEncryptedString(encryptedChunk)
            annotated
        }
    }

    fun getWhetherMessageIsOngoingOrConcludes(i: Int, lastIndex: Int): ShoutOngoingStatus {
        val isLastOne = (i == lastIndex)
        return if (isLastOne) {
            ShoutOngoingStatus.MESSAGE_CONCLUDES
        } else {
            ShoutOngoingStatus.MESSAGE_CONTINUES
        }
    }

    fun getNextMessageId(): MessageId {
        val currentParentId = getParentId()
        incrementParentId(currentParentId)
        return currentParentId
    }

    private fun incrementParentId(fromNum: Int) {
        val nextNum = (
            if (fromNum + 1 > MAX_PARENT_ID) {
                MIN_PARENT_ID
            }
            else {
                fromNum + 1
            }
        )
        putParentId(nextNum)
    }

    fun estimateNumTexts(bytes: ByteArray, phoneNumber: String? = null): Int {
        val encrypted = encryptionUtils.mockEncryptToEstimateLength(bytes)
        val chunked = breakEncryptedBytesIntoChunks(encrypted)
        val withTransportMeta = annotateChunkedContentWithTransportMeta(chunked, 0, true, 0)
        return withTransportMeta.size
    }

    private suspend fun savePartsToDBForPotentialResending(smsTexts: List<String>, phoneNumber: String, parentId: MessageId, isData: Boolean) {
        for (indexedText in smsTexts.withIndex()) {
            val i = indexedText.index
            val isConcludingSegment: Boolean = (i == smsTexts.count())

            val newMessagePart = ShoutMessageSegment(
                content = indexedText.value,
                messageId = parentId,
                index = i,
                direction = MESSAGE_DIRECTION_OUTGOING,
                timestampArrivedMs = Timestamp.inMs(),
                concludesMessage = isConcludingSegment,
                phoneNumber = phoneNumber,
                bufferId = null,
                isLargeData = isData
            )

            messagePartsDb.insertOrUpdate(newMessagePart)
        }
    }

    fun putParentId(newId: Int) {
        context.getSharedPreferences( "Codec_settings", Context.MODE_PRIVATE).edit {
            putInt("_nextParentId", newId)
            apply()
        }
    }
    fun getParentId() : Int {
        val nextParentId = context.getSharedPreferences( "Codec_settings", Context.MODE_PRIVATE)
            .getInt("_nextParentId", -1)
        if (nextParentId == -1) {
            putParentId(1)
            return 0
        }
        else {
            return nextParentId
        }
    }

    private fun compress(text: String): ByteArray {
        // Unishox2.compress(bytes)(
        return text.toByteArray(Charsets.UTF_8)
    }


}
