package tools.shout.mobile.models

import android.content.Context
import org.fossify.messages.models.MessageAttachment

import android.provider.Telephony
import android.util.Base64
import android.util.Base64.NO_WRAP
import org.fossify.commons.models.SimpleContact
import org.fossify.messages.extensions.incomingHandshakeMessagesUtils
import org.fossify.messages.extensions.insertNewSMS
import org.fossify.messages.extensions.resendUtils
import org.fossify.messages.models.Message
import tools.shout.mobile.utils.codec.SHOUT_PREFIX_BYTES_LENGTH

class IncomingMessage(
    val body: String,
    val type: Int,           // Incoming/outgoing
    val status: Int,       // Delivered/failed/none, see Telephony.class
    val participants: ArrayList<SimpleContact>,
    val date: Int,
    val threadId: Long,
    val attachment: MessageAttachment?,
    val senderPhoneNumber: String,
    var senderName: String,
    val senderPhotoUri: String,
    var subscriptionId: Int,
)  {

    fun isReceivedMessage() = type == Telephony.Sms.MESSAGE_TYPE_INBOX

    fun millis() = date * 1000L

    fun getSender(): SimpleContact? =
        participants.firstOrNull { it.doesHavePhoneNumber(senderPhoneNumber) }
            ?: participants.firstOrNull { it.name == senderName }
            ?: participants.firstOrNull()

    // TODO: Move this to some utils
    fun insertInAndroidMessages(context: Context): Message {
        val newMessageId = context.insertNewSMS(senderPhoneNumber, "", body, date.toLong() * 1000L, 0, threadId, type, subscriptionId)
        return Message(
            id = newMessageId,
            body = body,
            type = type,
            status = status,
            participants = participants,
            date = date,
            read = false,
            threadId = threadId,
            isMMS = false,
            attachment = attachment,
            senderPhoneNumber = senderPhoneNumber,
            senderName = senderName,
            senderPhotoUri = senderPhotoUri,
            subscriptionId = subscriptionId,
            isScheduled = false
        )
    }

}


private val BASE64_STRICT_REGEX = Regex("^(?:[A-Za-z0-9+/]{4})*(?:[A-Za-z0-9+/]{2}==|[A-Za-z0-9+/]{3}=)?$")
// Valid transport byte zero values have the signature bit set and all reserved
// bits clear, so they encode to one of these four first Base64 characters.
private val SHOUT_TRANSPORT_PREFIX_REGEX = Regex("^[QRYZ][A-Za-z0-9+/]*={0,2}$")

fun IncomingMessage.seemsLikeResendRequest(context: Context): Boolean {
    return this.body.seemsLikeResendRequest(context)
}

fun IncomingMessage.seemsLikeHandshake(context: Context): Boolean {
    return this.body.seemsLikeHandshake(context)
}

fun IncomingMessage.seemsLikeSecureMessage(): Boolean {
    return this.body.seemsLikeSecureMessage()
}

fun Message.seemsLikeResendRequest(context: Context): Boolean {
    return this.body.seemsLikeResendRequest(context)
}

fun Message.seemsLikeHandshake(context: Context): Boolean {
    return this.body.seemsLikeHandshake(context)
}

fun Message.seemsLikeSecureMessage(): Boolean {
    return this.body.seemsLikeSecureMessage()
}

fun String.seemsLikeResendRequest(context: Context): Boolean {
    return context.resendUtils.isResendRequest(this)
}

fun String.seemsLikeHandshake(context: Context): Boolean {
    return context.incomingHandshakeMessagesUtils.isShoutHandshake(this)
}

fun String.seemsLikeSecureMessage(): Boolean {
    try {
        val trimmed = this.trim()
        if (trimmed.isEmpty()) return false
        if (!BASE64_STRICT_REGEX.matches(trimmed)) return false
        if (!SHOUT_TRANSPORT_PREFIX_REGEX.matches(trimmed)) return false

        val receivedBytes = Base64.decode(trimmed, NO_WRAP)
        if (receivedBytes.size <= SHOUT_PREFIX_BYTES_LENGTH) {
            return false
        }
        val potentialHeader = receivedBytes.take(SHOUT_PREFIX_BYTES_LENGTH).toByteArray()
        val potentialTransportMeta = ShoutTransportMeta.fromBytes(potentialHeader)
        return potentialTransportMeta != null
    } catch (_: Exception) {
        return false
    }
}
