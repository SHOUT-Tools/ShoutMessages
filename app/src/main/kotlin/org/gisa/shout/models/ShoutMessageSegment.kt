package org.gisa.shout.models

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import org.gisa.shout.MESSAGE_DIRECTION_INCOMING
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

class ShoutMessageSegment(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    @ColumnInfo(name = "message_identity_id")
    val messageIdentityId: Int,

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
            "Part index={0}, message_id={1}, direction={2} {3}, arrived={4}",
            this.index, this.messageIdentityId, this.printDirection(), if (this.concludesMessage) "TERMINAL" else "ONGOING", this.timestampArrivedMs
        )
    }

    fun printDirection(): String {
        return if (this.direction == MESSAGE_DIRECTION_INCOMING) "incoming" else "outgoing"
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
            messageIdentifierId = this.messageIdentityId,
            createdAtMs = timestampArrivedMs,
            latestPartReceivedMs = timestampArrivedMs,
            phoneNumber = phoneNumber
        )
    }

}
