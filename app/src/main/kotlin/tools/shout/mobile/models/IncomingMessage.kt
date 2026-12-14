package tools.shout.mobile.models

import android.content.Context
import org.fossify.messages.models.MessageAttachment
import org.fossify.messages.models.ThreadItem

import android.provider.Telephony
import android.util.Base64
import android.util.Base64.NO_WRAP
import org.fossify.commons.models.PhoneNumber
import org.fossify.commons.models.SimpleContact
import org.fossify.messages.extensions.incomingHandshakeMessagesUtils
import org.fossify.messages.extensions.insertNewSMS
import org.fossify.messages.extensions.resendUtils
import org.fossify.messages.models.Message
import tools.shout.mobile.utils.codec.SHOUT_PREFIX_BYTES_LENGTH
import tools.shout.mobile.utils.misc.Timestamp

class IncomingMessage(
    val body: String,
    val type: Int,           // Incoming/outgoing
    val status: Int,       // Delivered/failed/none, see Telephony.class
    val participants: ArrayList<SimpleContact>,
    val date: Int,
    val read: Boolean,
    val threadId: Long,
    val attachment: MessageAttachment?,
    val senderPhoneNumber: String,
    var senderName: String,
    val senderPhotoUri: String,
    var subscriptionId: Int,
    var isScheduled: Boolean = false
)  {

    fun isReceivedMessage() = type == Telephony.Sms.MESSAGE_TYPE_INBOX

    fun millis() = date * 1000L

    fun getSender(): SimpleContact? =
        participants.firstOrNull { it.doesHavePhoneNumber(senderPhoneNumber) }
            ?: participants.firstOrNull { it.name == senderName }
            ?: participants.firstOrNull()

    // TODO: Move this to some utils
    fun insertInAndroidMessages(context: Context): Int? {
        val newMessageId = context.insertNewSMS(address, subject, body, date, read, threadId, type, subscriptionId)
        return newMessageId
    }

}


fun IncomingMessage.seemsLikeResendRequest(context: Context): Boolean {
    return context.resendUtils.isResendRequest(this.body)
}

fun IncomingMessage.seemsLikeShoutHandshake(context: Context): Boolean {
    return context.incomingHandshakeMessagesUtils.isShoutHandshake(this.body)
}

fun IncomingMessage.seemsLikeShoutMessage(): Boolean {
    try {
        val receivedBytes = Base64.decode(this.body, NO_WRAP)
        if (receivedBytes.count() > SHOUT_PREFIX_BYTES_LENGTH) {
            val potentialHeader = receivedBytes.take(SHOUT_PREFIX_BYTES_LENGTH).toByteArray()
            val potentialTransportMeta = ShoutTransportMeta.fromBytes(potentialHeader)
            if (potentialTransportMeta != null) {
                return true
            }
        }
        return false
    }
    catch (e: Exception) {
        return false
    }


}
