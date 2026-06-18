package org.gisa.shout.models

import org.fossify.commons.extensions.toInt
import org.gisa.shout.Constants
import org.gisa.shout.utils.codec.ParentMessageId
import org.gisa.shout.utils.codec.MAX_PARENT_ID
import org.gisa.shout.utils.codec.SHOUT_PREFIX_BYTES_LENGTH
import java.nio.ByteBuffer
import java.util.BitSet
import kotlin.collections.forEach
import kotlin.experimental.and

/**
 * Shout Transport-Level Metadata
 *
 * Conveys e.g. "this SMS message is the fourth part of parent message 01, and there is more to come"
 *
 *
 */

typealias ThreadId = Long

const val BIT_POSITION_IS_CONCLUSION = 0
const val BIT_POSITION_IS_RESEND = 1
const val BIT_POSITION_SHOUT_SIGNATURE = 6


enum class ShoutOngoingStatus {
    MESSAGE_CONCLUDES,
    MESSAGE_CONTINUES
}

data class ShoutTransportMeta(
    val ongoingStatus: ShoutOngoingStatus,
    val parentMessageId: ParentMessageId,
    val segmentIndex: Int = 0,
    val isResend: Boolean = false
) {

    init {
        require (parentMessageId in 0..MAX_PARENT_ID)
        require (segmentIndex in 0..4095)
    }

    fun prependToEncryptedString(encryptedChunk: ByteArray): ByteArray
    {
        return getTransportBytes() + encryptedChunk
    }

    fun getTransportBytes(): ByteArray {
        val bitsetByte = getBitsetByte(
            ongoingStatus, isResend
        )
        return bitsetByte + getParentMessageIdBytes() + getSegmentIndexBytes()
    }

    private fun getBitsetByte(ongoingStatus: ShoutOngoingStatus, isResend: Boolean): ByteArray {
        val newBitset = BitSet()
        newBitset.set(BIT_POSITION_SHOUT_SIGNATURE, true)
        newBitset.set(BIT_POSITION_IS_CONCLUSION, when(ongoingStatus) {
            ShoutOngoingStatus.MESSAGE_CONCLUDES -> true
            ShoutOngoingStatus.MESSAGE_CONTINUES -> false
        })
        newBitset.set(BIT_POSITION_IS_RESEND, isResend)
        return newBitset.toByteArray()
    }

    private fun getParentMessageIdBytes(): ByteArray {
        return ByteBuffer.allocate(Short.SIZE_BYTES).putShort(parentMessageId.toShort()).array()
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
                require(signatureBit) { "Could not find required Shout signature to mark this as a Shout message"}

                val ongoingStatus = getOngoingStatusFromBitset(bitset)
                val isResend = getResendStatusFromBitset(bitset)

                val parentMessageIdBytes = byteArrayOf(
                    transportBytes[1],
                    transportBytes[2]
                )

                val segmentIndexBytes = byteArrayOf(
                    transportBytes[3],
                    transportBytes[4]
                )

                val parentMessageId = parentMessageIdBytes.byteShiftedToInt()
                val segmentIndex = segmentIndexBytes.byteShiftedToInt()

                return ShoutTransportMeta(ongoingStatus, parentMessageId, segmentIndex, isResend)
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

    }

    override fun hashCode(): Int {
        var result = parentMessageId
        result = 31 * result + parentMessageId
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
