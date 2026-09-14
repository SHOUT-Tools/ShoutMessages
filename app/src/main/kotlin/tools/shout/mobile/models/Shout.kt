package tools.shout.mobile.models

import android.content.Context
import android.provider.Telephony
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import org.fossify.commons.models.PhoneNumber
import org.fossify.commons.models.SimpleContact
import org.fossify.messages.extensions.getHandshakeSubId
import org.fossify.messages.extensions.getNameAndPhotoFromPhoneNumber
import org.fossify.messages.extensions.getThreadId
import org.fossify.messages.messaging.MessagingUtils
import org.fossify.messages.models.Message
import org.fossify.messages.models.MessageAttachment
import tools.shout.mobile.utils.encryption.EncryptableString
import tools.shout.mobile.utils.misc.Timestamp

@Entity(tableName = "shouts")

data class Shout(
    @PrimaryKey(autoGenerate = true)  val id: Long,
    @ColumnInfo(name = "body")  val body: EncryptableString,
    @ColumnInfo(name = "type")  val type: Int,
    @ColumnInfo(name = "status")  val status: Int,
    @ColumnInfo(name = "participants")  val participants: ArrayList<SimpleContact>,
    @ColumnInfo(name = "date")  val date: Int,
    @ColumnInfo(name = "read")  val read: Boolean,
    @ColumnInfo(name = "thread_id")  val threadId: Long,
    @ColumnInfo(name = "session_id") val sessionId: ShoutSessionId,
    @ColumnInfo(name = "is_mms")  val isMMS: Boolean = false,
    @ColumnInfo(name = "attachment")  val attachment: MessageAttachment? = null,
    @ColumnInfo(name = "sender_phone_number")  val senderPhoneNumber: String,
    @ColumnInfo(name = "sender_name")  var senderName: String,
    @ColumnInfo(name = "sender_photo_uri")  val senderPhotoUri: String,
    @ColumnInfo(name = "subscription_id")  var subscriptionId: Int,
    @ColumnInfo(name = "is_still_in_progress") var isStillInProgress: Boolean,
    @ColumnInfo(name = "is_scheduled")  var isScheduled: Boolean = false

    ) {

     fun isReceivedMessage() = type == Telephony.Sms.MESSAGE_TYPE_INBOX

     fun millis() = date * 1000L

    fun getSender(): SimpleContact? =
        participants.firstOrNull { it.doesHavePhoneNumber(senderPhoneNumber) }
            ?: participants.firstOrNull { it.name == senderName }
            ?: participants.firstOrNull()

    fun toMessage(): Message {
        return Message(
            id = id,
            body = body.toString(),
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

        fun createNewShout(
            plaintext: String,
            phoneNumber: String,
            sessionId: ShoutSessionId,
            isIncoming: Boolean,
            photoUri: String? = null,
            attachment: MessageAttachment? = null,
            subId: Int?,
            isStillInProgress: Boolean = false,
            context: Context): Shout {

            val type = if (isIncoming) Telephony.Sms.MESSAGE_TYPE_INBOX else Telephony.Sms.MESSAGE_TYPE_SENT
            val STATUS_COMPLETE = 0
            val participants = getParticipants(phoneNumber, context) as ArrayList<SimpleContact>
            val senderNumber = phoneNumber

            val threadId = context.getThreadId(phoneNumber)

            val newShout = Shout(
                id = 0,     // Autoincrement
                body = EncryptableString(plaintext),
                sessionId = sessionId,
                type = type,
                status = STATUS_COMPLETE,
                participants = participants,
                date = Timestamp.inSeconds(),
                read = false,
                threadId = threadId,
                isMMS = false,
                attachment = attachment,
                senderPhoneNumber = senderNumber,
                senderName = senderNumber,
                senderPhotoUri = photoUri ?: "#",
                isScheduled = false,
                isStillInProgress = isStillInProgress,
                subscriptionId = subId ?: context.getHandshakeSubId(phoneNumber)
            )
            return newShout
        }

        private fun getParticipants(senderNumber: String, context: Context): List<SimpleContact> {
            return senderNumber.split(MessagingUtils.Companion.ADDRESS_SEPARATOR).map { number ->
                val phoneNumber = PhoneNumber(number, 0, "", number)
                val participantPhoto = context.getNameAndPhotoFromPhoneNumber(number)
                SimpleContact(
                    rawId = 0,
                    contactId = 0,
                    name = participantPhoto.name,
                    photoUri = "",
                    phoneNumbers = arrayListOf(phoneNumber),
                    birthdays = ArrayList(),
                    anniversaries = ArrayList()
                )
            }
        }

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
