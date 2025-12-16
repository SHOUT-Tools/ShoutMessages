package org.fossify.messages.models.shout

import android.provider.Telephony
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import org.fossify.commons.models.SimpleContact
import org.fossify.messages.models.IChatMessage
import org.fossify.messages.models.Message
import org.fossify.messages.models.MessageAttachment
import org.gisa.shout.models.ShoutSessionId

// TODO: Reinstate ThreadItem() to work with recycler view.

@Entity(tableName = "shouts")

data class Shout(
    @PrimaryKey(autoGenerate = true) override val id: Long,
    @ColumnInfo(name = "body") override val body: String,
    @ColumnInfo(name = "type") override val type: Int,
    @ColumnInfo(name = "status") override val status: Int,
    @ColumnInfo(name = "participants") override val participants: ArrayList<SimpleContact>,
    @ColumnInfo(name = "date") override val date: Int,
    @ColumnInfo(name = "read") override val read: Boolean,
    @ColumnInfo(name = "thread_id") override val threadId: Long,
    @ColumnInfo(name = "session_id") val sessionId: ShoutSessionId,
    @ColumnInfo(name = "is_mms") override val isMMS: Boolean,
    @ColumnInfo(name = "attachment") override val attachment: MessageAttachment?,
    @ColumnInfo(name = "sender_phone_number") override val senderPhoneNumber: String,
    @ColumnInfo(name = "sender_name") override var senderName: String,
    @ColumnInfo(name = "sender_photo_uri") override val senderPhotoUri: String,
    @ColumnInfo(name = "subscription_id") override var subscriptionId: Int,
    @ColumnInfo(name = "is_scheduled") override var isScheduled: Boolean = false,
    @ColumnInfo(name= "buffer_id") var bufferId: Int?,
    @ColumnInfo(name= "is_placeholder") var isPlaceholder: Boolean = false,
    @ColumnInfo(name= "num_parts") var numParts: Int?,

    ) : IChatMessage {

    override fun isReceivedMessage() = type == Telephony.Sms.MESSAGE_TYPE_INBOX

    override fun millis() = date * 1000L

    fun getSender(): SimpleContact? =
        participants.firstOrNull { it.doesHavePhoneNumber(senderPhoneNumber) }
            ?: participants.firstOrNull { it.name == senderName }
            ?: participants.firstOrNull()

    fun toMessage(): Message {
        return Message(
            id = id,
            body = body,
            date = date,
            threadId = threadId,
            isMMS = isMMS,
            attachment = attachment,
            senderPhoneNumber = senderPhoneNumber,
            senderName = senderName,
            senderPhotoUri = senderPhotoUri,
            isScheduled = isScheduled,
            type = type,
            status = status,
            participants = participants,
            read = read,
            subscriptionId = subscriptionId
        )
    }

    companion object {

        fun getStableId(message: Shout): Long {
            var result = message.id.hashCode()
            result = 31 * result + message.body.hashCode()
            result = 31 * result + message.date.hashCode()
            result = 31 * result + message.threadId.hashCode()
            result = 31 * result + message.isMMS.hashCode()
            result = 31 * result + (message.attachment?.hashCode() ?: 0)
            result = 31 * result + message.senderPhoneNumber.hashCode()
            result = 31 * result + message.senderName.hashCode()
            result = 31 * result + message.senderPhotoUri.hashCode()
            result = 31 * result + message.isScheduled.hashCode()
            return result.toLong()
        }

        fun areItemsTheSame(old: Shout, new: Shout): Boolean {
            return old.id == new.id
        }

        fun areContentsTheSame(old: Shout, new: Shout): Boolean {
            return old.body == new.body &&
                old.threadId == new.threadId &&
                old.date == new.date &&
                old.isMMS == new.isMMS &&
                old.attachment == new.attachment &&
                old.senderPhoneNumber == new.senderPhoneNumber &&
                old.senderName == new.senderName &&
                old.senderPhotoUri == new.senderPhotoUri &&
                old.isScheduled == new.isScheduled
        }
    }
}
