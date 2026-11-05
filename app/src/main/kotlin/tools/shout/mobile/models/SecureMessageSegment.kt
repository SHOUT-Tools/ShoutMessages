package tools.shout.mobile.models

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import tools.shout.mobile.MESSAGE_DIRECTION_INCOMING
import tools.shout.mobile.utils.codec.BufferId
import tools.shout.mobile.utils.codec.MessageId
import tools.shout.mobile.utils.misc.Timestamp
import java.text.MessageFormat

@Entity
    (tableName = "message_segments",
        foreignKeys = [
            ForeignKey(
                entity = SecureMessageBuffer::class,
                parentColumns = arrayOf("id"),
                childColumns = arrayOf("buffer_id"),
                onUpdate = ForeignKey.NO_ACTION,
                onDelete = ForeignKey.CASCADE
            )
        ]

    )

class SecureMessageSegment(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    @ColumnInfo(name = "message_id")
    val messageId: MessageId,

    @ColumnInfo("buffer_id")
    var bufferId: BufferId? = null,                      // Used only on the recipient's end, for managing reassembly

    @ColumnInfo(name = "segment_index")
    val index: Int,

    @ColumnInfo(name = "concludes_message")
    val concludesMessage: Boolean,

    @ColumnInfo("is_data")
    val isLargeData: Boolean = false,

    @ColumnInfo(name = "ts_arrived")
    val timestampArrivedMs: Long,

    @ColumnInfo(name = "content")
    val content: String,

    @ColumnInfo(name = "direction")
    val direction: Int = 0, // 0 is incoming, 1 is outgoing

    @ColumnInfo(name = "phone_number")
    val phoneNumber: String,

    ) {

    // Debug string, not Shout string
    override fun toString(): String {
        return MessageFormat.format(
            "Part index={0}, message_id={1}, direction={2} continues={3}, arrived={4}",
            this.index, this.messageId, this.printDirection(), if (this.concludesMessage) "CONCLUSION" else "ONGOING", Timestamp.getHumanReadable(this.timestampArrivedMs)
        )
    }

    fun printDirection(): String {
        return if (this.direction == MESSAGE_DIRECTION_INCOMING) "incoming" else "outgoing"
    }

    val isOneAndDone: Boolean
        get () {
            return (index == 0 && this.concludesMessage)
        }

    val continuesOngoingSequence: Boolean
        get() {
            return index > 0
        }

    fun toBuffer(): SecureMessageBuffer {
        return SecureMessageBuffer(
            id = 0,
            messageId = this.messageId,
            createdAtMs = timestampArrivedMs,
            latestPartReceivedMs = timestampArrivedMs,
            phoneNumber = phoneNumber,
            numPartsReceived = 1,
            numPartsTotal = null,
            isLargeData = isLargeData
        )
    }

}
