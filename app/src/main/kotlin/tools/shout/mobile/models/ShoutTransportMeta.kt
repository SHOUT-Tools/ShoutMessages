package tools.shout.mobile.models

import tools.shout.mobile.utils.codec.MessageId
import tools.shout.mobile.utils.codec.MAX_PARENT_ID
import tools.shout.mobile.utils.codec.SHOUT_PREFIX_BYTES_LENGTH
import java.nio.ByteBuffer
import java.util.BitSet
import kotlin.collections.forEach

/**
 * Shout Transport-Level Metadata
 *
 * Conveys e.g. "this SMS message is the fourth part of parent message 01, and there is more to come"
 *
 */

typealias ThreadId = Long

const val BIT_POSITION_IS_CONCLUSION = 5
const val BIT_POSITION_IS_RESEND = 1
const val BIT_POSITION_IS_DATA = 2
const val BIT_POSITION_SHOUT_SIGNATURE = 6

const val MONOTONIC_COUNTER_NUM_BYTES = 2


enum class ShoutOngoingStatus {
    MESSAGE_CONCLUDES,
    MESSAGE_CONTINUES
}

data class ShoutTransportMeta(
    val ongoingStatus: ShoutOngoingStatus,
    val messageId: MessageId = 0,
    val segmentIndex: Int = 0,
    val isResend: Boolean = false,
    val isData: Boolean,
    val monotonicMessageNumber: Int = 0  // For authenticating keys in ratchet
) {

    init {
        require (messageId in 0..MAX_PARENT_ID) { "Message ID out of range "}
    }

    fun prependToEncryptedString(encryptedChunk: ByteArray): ByteArray
    {
        return getTransportBytes() + encryptedChunk
    }

    fun getTransportBytes(): ByteArray {
        val bitsetByte = getBitsetByte(
            ongoingStatus, isResend, isData
        )
        return bitsetByte + getParentMessageIdBytes() + getSegmentIndexBytes() + getMonotonicCounterBytes()
    }

    private fun getBitsetByte(ongoingStatus: ShoutOngoingStatus, isResend: Boolean, isData: Boolean): ByteArray {
        val newBitset = BitSet()

        newBitset.set(BIT_POSITION_SHOUT_SIGNATURE, true)
        newBitset.set(BIT_POSITION_IS_CONCLUSION, when(ongoingStatus) {
            ShoutOngoingStatus.MESSAGE_CONCLUDES -> true
            ShoutOngoingStatus.MESSAGE_CONTINUES -> false
        })
        newBitset.set(BIT_POSITION_IS_DATA, isData)
        newBitset.set(BIT_POSITION_IS_RESEND, isResend)
        return newBitset.toByteArray()
    }

    private fun getParentMessageIdBytes(): ByteArray {
        return ByteBuffer.allocate(Short.SIZE_BYTES).putShort(messageId.toShort()).array()
    }

    private fun getSegmentIndexBytes(): ByteArray {
        return ByteBuffer.allocate(Short.SIZE_BYTES).putShort(segmentIndex.toShort()).array()
    }

    fun getMonotonicCounterBytes(): ByteArray {
        return ByteBuffer.allocate(MONOTONIC_COUNTER_NUM_BYTES).putShort(monotonicMessageNumber.toShort()).array()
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
                if (transportBytes.size != SHOUT_PREFIX_BYTES_LENGTH) {
                    return null
                }

                val byte0 = transportBytes[0].toInt()
                // Signature bit (bit 6 = 0x40) must be set
                if ((byte0 and 0x40) == 0) {
                    return null
                }
                // Unused bits (bit 7 = 0x80, bit 4 = 0x10, bit 3 = 0x08, bit 0 = 0x01) must be 0
                if ((byte0 and 0x99) != 0) {
                    return null
                }

                val bitset = transportBytes[0].toBitset()

                val ongoingStatus = getOngoingStatusFromBitset(bitset)
                val isResend = getResendStatusFromBitset(bitset)
                val isData = getDataStatusFromBitset(bitset)

                val messageIdentifierBytes = byteArrayOf(
                    transportBytes[1],
                    transportBytes[2]
                )

                val segmentIndexBytes = byteArrayOf(
                    transportBytes[3],
                    transportBytes[4]
                )

                val monotonicMessageNumberBytes = byteArrayOf(
                    transportBytes[5],
                    transportBytes[6]
                )

                val messageId = messageIdentifierBytes.byteShiftedToInt()
                val segmentIndex = segmentIndexBytes.byteShiftedToInt()
                val monotonicMessageNumber = monotonicMessageNumberBytes.byteShiftedToInt()

                if (messageId !in 0..MAX_PARENT_ID) return null
                if (segmentIndex < 0 || segmentIndex > 10000) return null
                if (monotonicMessageNumber < 0) return null

                return ShoutTransportMeta(ongoingStatus, messageId, segmentIndex, isResend, isData, monotonicMessageNumber)
            }
            catch (_: Exception) {
                return null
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

        fun getDataStatusFromBitset(bitset: BitSet): Boolean {
            return bitset[BIT_POSITION_IS_DATA]
        }

    }

    override fun hashCode(): Int {
        var result = messageId
        result = 31 * result + messageId
        result = 31 * result + segmentIndex
        result = 31 * result + monotonicMessageNumber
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
