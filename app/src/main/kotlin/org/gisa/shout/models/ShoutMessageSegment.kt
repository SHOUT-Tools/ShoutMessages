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

    @ColumnInfo(name = "message_identity_id")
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
    val direction: Int = 0, // 0 is incoming, 1 is outgoing

    @ColumnInfo(name = "phoneNumber")
    val phoneNumber: String,

    ) {

    // Debug string, not Shout string
    override fun toString(): String {
        return MessageFormat.format(
            "Part index={0}, message_id={1}, direction={2} {3}",
            this.index, this.messageIdentifierId, this.printDirection(), if (this.concludesMessage) "TERMINAL" else ""
        )
    }

    private fun getStatus(): ShoutOngoingStatus {
        if ( concludesMessage ) { return ShoutOngoingStatus.MESSAGE_CONCLUDES }
        return ShoutOngoingStatus.MESSAGE_CONTINUES
    }

    fun printDirection(): String {
        return if (this.direction == MESSAGE_DIRECTION_INCOMING) "in" else "out"
    }

    val isStartOfOngoingSequence: Boolean
        get() {
            return index == 0 && !this.concludesMessage
        }

    val continuesOngoingSequence: Boolean
        get() {
            return index > 0
        }

    fun toReassemblyBuffer(): ShoutMessageReassemblyBuffer {
        return ShoutMessageReassemblyBuffer(
            id = 0,
            messageIdentifierId = this.messageIdentifierId,
            createdAtMs = timestampArrivedMs,
            latestPartReceivedMs = timestampArrivedMs,
            phoneNumber = phoneNumber
        )
    }

}
