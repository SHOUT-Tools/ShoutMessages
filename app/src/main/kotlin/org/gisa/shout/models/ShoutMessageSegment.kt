package org.gisa.shout.models

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import org.gisa.shout.MESSAGE_DIRECTION_INCOMING
import org.gisa.shout.utils.misc.UtilsMisc
import java.text.MessageFormat

@Entity
    (tableName = "message_parts",
        foreignKeys = [
            ForeignKey(
                entity = ShoutMessageReassemblyBuffer::class,
                parentColumns = arrayOf("id"),
                childColumns = arrayOf("reassembly_buffer_id"),
                onUpdate = ForeignKey.CASCADE,
                onDelete = ForeignKey.CASCADE
            )
        ]

    )
data class ShoutMessageSegment(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    @ColumnInfo(name = "parent_id")
    val messageIdentifierId: Int,

    @ColumnInfo("reassembly_buffer_id")
    var reassemblyBufferId: Long?,

    @ColumnInfo(name = "part_index")
    val index: Int,

    @ColumnInfo(name = "concludes_message")
    val concludesMessage: Boolean,

    @ColumnInfo(name = "ts_arrived")
    val timestampArrivedMs: Long,

    @ColumnInfo(name = "content")
    val content: String,

    @ColumnInfo(name = "direction")
    val direction: Int = 0, // In SMS parlance, 0 is incoming, 1 is outgoing

    @ColumnInfo(name = "phoneNumber")
    val phone: String,

    ) {

    // Debug string, not Shout string
    override fun toString(): String {
        return MessageFormat.format(
            "Part index={0}, message_id={1}, direction={2} {3}",
            this.index, this.messageIdentifierId, this.printDirection(), if (this.concludesMessage) "TERMINAL" else ""
        )
    }

    fun toMeta(): ShoutTransportMeta {
        val status = getStatus()
        return ShoutTransportMeta(
            ongoingStatus = status,
            messageIdentityId = messageIdentifierId,
            segmentIndex = index
        )
    }

    private fun getStatus(): ShoutOngoingStatus {
        if ( concludesMessage ) { return ShoutOngoingStatus.MESSAGE_CONCLUDES }
        return ShoutOngoingStatus.MESSAGE_CONTINUES
    }

    fun primaryKey(): String {
        return this.phone + "_" + this.messageIdentifierId + "_" + this.index + "_" + this.printDirection()
    }

    fun printDirection(): String {
        return if (this.direction == MESSAGE_DIRECTION_INCOMING) "in" else "out"
    }

    fun printDate(): String {
        return UtilsMisc.printDateTime(this.timestampArrivedMs)
    }

    fun potentiallyCompletesShoutMessage(): Boolean {
        return this.concludesMessage
    }

    fun isConclusion(): Boolean {
        return this.concludesMessage
    }

    fun warrantsNewMessageBuffer(): Boolean {
        return index == 0 && !this.concludesMessage
    }

    fun toReassemblyBuffer(): ShoutMessageReassemblyBuffer {
        return ShoutMessageReassemblyBuffer(
            id = 0,
            messageIdentifierId = this.messageIdentifierId,
            createdAtMs = timestampArrivedMs,
            latestPartReceivedMs = timestampArrivedMs,
            phoneNumber = phone
        )
    }

}
