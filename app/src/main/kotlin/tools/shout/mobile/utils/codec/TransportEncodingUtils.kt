package tools.shout.mobile.utils.codec

import android.content.Context
import android.util.Base64
import androidx.core.content.edit
import androidx.work.Data
import androidx.work.workDataOf
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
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
import org.operatorfoundation.ratchet.PlaintextMessage
import org.operatorfoundation.ratchet.PlaintextMessageType

/**
 * Shout utilities class for encoding tasks, like splitting outgoing messages
 * into encrypted chunks and annotating them with metadata.
 */

const val MAX_PARENT_ID = 65535
const val MIN_PARENT_ID = 0

class OutgoingMessageSequence(val id: MessageId, val sendableTexts: List<String>, val phoneNumber: String) {

    fun toWorkData(index: Int): Data {
        return workDataOf(
            WORK_DATA_KEY_MESSAGE_ID to id,
            WORK_DATA_KEY_TEXT to sendableTexts[index],
            WORK_DATA_KEY_PHONE_NUMBER to phoneNumber
        )
    }

    companion object {
        val WORK_DATA_KEY_MESSAGE_ID = "MESSAGE_ID"
        val WORK_DATA_KEY_TEXT = "MESSAGE_TEXT"
        val WORK_DATA_KEY_PHONE_NUMBER = "MESSAGE_PHONE_NUMBER"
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
        val plainBytes = untouchedPlaintext.toByteArray(Charsets.UTF_8)
        return encodeAndEncryptData(plainBytes, category, address)
    }


    suspend fun encodeAndEncryptData(
        plainBytes: ByteArray,
        category: ShoutSMSCategory,
        phoneNumber: String
    ): OutgoingMessageSequence {
        val plainBytesWithContentMetadata = ContentMeta.prependPlainBytesWithMetaBytes(plainBytes, category)
        val plainTextMessage = PlaintextMessage(
            type = PlaintextMessageType.UNCOMPRESSED_TEXT,
            bytes = plainBytesWithContentMetadata,
        )
        val ciphertext = encryptionUtils.encryptMessage(plainTextMessage, phoneNumber)
        val chunks = breakEncryptedBytesIntoChunks(ciphertext)
        val messageId = getNextMessageId()
        val withTransportMeta = annotateChunkedContentWithTransportMeta(chunks, messageId)
        val sendableTexts = withTransportMeta.map {
            Base64.encodeToString(it, Base64.NO_WRAP)
        }

        savePartsToDBForPotentialResending(sendableTexts, phoneNumber, messageId)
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

    fun annotateChunkedContentWithTransportMeta(encryptedChunks: List<ByteArray>, parentMessageId: Int): List<ByteArray> {
        return encryptedChunks.mapIndexed { segmentIndex, encryptedChunk ->
            val ongoingStatus = getOngoingStatusBasedOnLastOneOrNot(segmentIndex, encryptedChunks.lastIndex)

            val newTransportMetadata = ShoutTransportMeta(
                messageId = parentMessageId,
                segmentIndex = segmentIndex,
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

    fun estimateNumTexts(bytes: ByteArray): Int {
        val encrypted = encryptionUtils.encryptWithDisposableCipher(bytes)
        val chunked = breakEncryptedBytesIntoChunks(encrypted)
        return chunked.size
    }

    private suspend fun savePartsToDBForPotentialResending(smsTexts: List<String>, phoneNumber: String, parentId: MessageId) {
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
                bufferId = null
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


}
