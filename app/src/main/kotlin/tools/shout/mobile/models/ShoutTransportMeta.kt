package tools.shout.mobile.models

import tools.shout.mobile.utils.codec.MessageId
import tools.shout.mobile.utils.codec.MAX_PARENT_ID
import tools.shout.mobile.utils.codec.SHOUT_PREFIX_BYTES_LENGTH
import tools.shout.mobile.utils.content.handlers.ShoutSMSCategory
import java.nio.ByteBuffer
import java.util.BitSet
import kotlin.collections.forEach

/**
 * Shout Transport-Level Metadata
 *
 * Conveys e.g. "this SMS message is the fourth part of parent message 01, and there is more to come"
 *
 *
 */

typealias ThreadId = Long

const val BIT_POSITION_IS_CONCLUSION = 5
const val BIT_POSITION_IS_RESEND = 1
const val BIT_POSITION_IS_ATTACHMENT = 2
const val BIT_POSITION_SHOUT_SIGNATURE = 6


enum class ShoutOngoingStatus {
    MESSAGE_CONCLUDES,
    MESSAGE_CONTINUES
}

data class ShoutTransportMeta(
    val ongoingStatus: ShoutOngoingStatus,
    val messageId: MessageId,
    val segmentIndex: Int = 0,
    val isResend: Boolean = false,
    val category: ShoutSMSCategory
) {

    init {
        require (messageId in 0..MAX_PARENT_ID)
        require (segmentIndex in 0..4095)
    }

    fun prependToEncryptedString(encryptedChunk: ByteArray): ByteArray
    {
        return getTransportBytes() + encryptedChunk
    }

    fun getTransportBytes(): ByteArray {
        val bitsetByte = getBitsetByte(
            ongoingStatus, isResend, category
        )
        return bitsetByte + getParentMessageIdBytes() + getSegmentIndexBytes()
    }

    private fun getBitsetByte(ongoingStatus: ShoutOngoingStatus, isResend: Boolean, category: ShoutSMSCategory): ByteArray {
        val newBitset = BitSet()
        val isAttachment = when(category) {
            ShoutSMSCategory.DATA -> true
            else -> false
        }

        newBitset.set(BIT_POSITION_SHOUT_SIGNATURE, true)
        newBitset.set(BIT_POSITION_IS_CONCLUSION, when(ongoingStatus) {
            ShoutOngoingStatus.MESSAGE_CONCLUDES -> true
            ShoutOngoingStatus.MESSAGE_CONTINUES -> false
        })
        newBitset.set(BIT_POSITION_IS_ATTACHMENT, isAttachment)
        newBitset.set(BIT_POSITION_IS_RESEND, isResend)
        return newBitset.toByteArray()
    }

    private fun getParentMessageIdBytes(): ByteArray {
        return ByteBuffer.allocate(Short.SIZE_BYTES).putShort(messageId.toShort()).array()
    }

    private fun getSegmentIndexBytes(): ByteArray {
        return ByteBuffer.allocate(Short.SIZE_BYTES).putShort(segmentIndex.toShort()).array()
    }

    override fun equals(other: Any?): Boolean {
        return this.toString() == other.toString()
    }

    override fun toString(): String {
        return getTransportBytes().contentToString()
    }

    companion object {

        fun fromBytes(transportBytes: ByteArray): ShoutTransportMeta? {
            try {
                require(transportBytes.count() == SHOUT_PREFIX_BYTES_LENGTH)

                val bitset = transportBytes[0].toBitset()

                val signatureBit = bitset[BIT_POSITION_SHOUT_SIGNATURE]
                if (!signatureBit) {
                    return null
                }

                val ongoingStatus = getOngoingStatusFromBitset(bitset)
                val isResend = getResendStatusFromBitset(bitset)
                val isAttachment = getAttachmentStatusFromBitset(bitset)

                val messageIdentifierBytes = byteArrayOf(
                    transportBytes[1],
                    transportBytes[2]
                )

                val segmentIndexBytes = byteArrayOf(
                    transportBytes[3],
                    transportBytes[4]
                )

                val messageId = messageIdentifierBytes.byteShiftedToInt()
                val segmentIndex = segmentIndexBytes.byteShiftedToInt()

                val category = if (isAttachment) {
                    ShoutSMSCategory.DATA
                }
                else {
                    ShoutSMSCategory.CONTENT_UNCOMPRESSED
                }

                return ShoutTransportMeta(ongoingStatus, messageId, segmentIndex, isResend, category)
            }
            catch(e: Exception) {
                throw e
            }
        }

        fun getOngoingStatusFromBitset(bitset: BitSet): ShoutOngoingStatus {
            val isConclusion = bitset[BIT_POSITION_IS_CONCLUSION]

            return if (isConclusion) {
                ShoutOngoingStatus.MESSAGE_CONCLUDES
            } else {
                ShoutOngoingStatus.MESSAGE_CONTINUES
            }
        }

        fun getResendStatusFromBitset(bitset: BitSet): Boolean {
            return bitset[BIT_POSITION_IS_RESEND]
        }

        fun getAttachmentStatusFromBitset(bitset: BitSet): Boolean {
            return bitset[BIT_POSITION_IS_ATTACHMENT]
        }

    }

    override fun hashCode(): Int {
        var result = messageId
        result = 31 * result + messageId
        result = 31 * result + segmentIndex
        return result
    }

}

fun Byte.toBitset(): BitSet {
    val bitset = BitSet(8)
    (0..7).forEach {
        if ((this.toInt() and (1 shl it)) != 0) {
            bitset.set(it)
        }
    }
    return bitset
}

fun ByteArray.byteShiftedToInt(): Int {
    var result = 0
    for (i in this.indices) {
        val shift = (this.size - 1 - i) * 8
        result = result or ((this[i].toInt() and 0xFF) shl shift)
    }
    return result
}
