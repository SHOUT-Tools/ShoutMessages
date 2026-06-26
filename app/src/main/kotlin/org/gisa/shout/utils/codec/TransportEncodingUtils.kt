package org.gisa.shout.utils.codec

import android.content.Context
import android.util.Base64
import androidx.core.content.edit
import org.gisa.shout.utils.misc.Timestamp
import org.fossify.messages.extensions.encryptionUtils
import org.fossify.messages.extensions.shoutMessageSegmentsDb
import org.gisa.shout.models.ShoutOngoingStatus
import org.gisa.shout.models.ShoutTransportMeta
import org.gisa.shout.Constants.MAX_CONTENT_BYTES_PER_PART
import org.gisa.shout.MESSAGE_DIRECTION_OUTGOING
import org.gisa.shout.models.ShoutMessageSegment
import org.gisa.shout.utils.codec.models.ContentMeta
import org.gisa.shout.utils.content.handlers.ShoutSMSCategory
import org.operatorfoundation.ratchet.PlaintextMessage
import org.operatorfoundation.ratchet.PlaintextMessageType

/**
 * Shout utilities class for encoding tasks, like splitting outgoing messages
 * into encrypted chunks and annotating them with metadata.
 */

const val MAX_PARENT_ID = 65535
const val MIN_PARENT_ID = 0

class TransportEncodingUtils(val context: Context) {
    private var encryptionUtils = context.encryptionUtils
    private var messagePartsDb = context.shoutMessageSegmentsDb


    suspend fun encodeAndEncryptText(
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
        val plainBytesWithContentMetadata = ContentMeta.prependPlainBytesWithMetaBytes(plainBytes, category)
        val plainTextMessage = PlaintextMessage(
            type = PlaintextMessageType.UNCOMPRESSED_TEXT,
            bytes = plainBytesWithContentMetadata,
        )
        val ciphertext = encryptionUtils.encryptMessage(plainTextMessage, phoneNumber)
        val chunks = breakEncryptedBytesIntoChunks(ciphertext)
        val parentId = getNextParentId()
        val withTransportMeta = annotateChunkedContentWithTransportMeta(chunks, parentId)
        val sendableTexts = withTransportMeta.map {
            Base64.encodeToString(it, Base64.NO_WRAP)
        }

        savePartsToDBForPotentialResending(sendableTexts, phoneNumber, parentId)
        return sendableTexts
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
                messageIdentityId = parentMessageId,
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

    fun getNextParentId(): MessageIdentityId {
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

    private suspend fun savePartsToDBForPotentialResending(smsTexts: List<String>, phoneNumber: String, parentId: MessageIdentityId) {
        for (indexedText in smsTexts.withIndex()) {
            val i = indexedText.index
            val isConcludingSegment: Boolean = (i == smsTexts.count())

            val newMessagePart = ShoutMessageSegment(
                id = 0,
                content = indexedText.value,
                messageIdentifierId = parentId,
                index = i,
                direction = MESSAGE_DIRECTION_OUTGOING,
                timestampArrivedMs = Timestamp.inMs(),
                concludesMessage = isConcludingSegment,
                phoneNumber = phoneNumber,
                reassemblyBufferId = null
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
