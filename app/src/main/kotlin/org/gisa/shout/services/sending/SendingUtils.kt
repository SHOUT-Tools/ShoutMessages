package org.gisa.shout.services.sending

import android.content.Context
import org.fossify.messages.extensions.encodingUtils
import org.fossify.messages.extensions.getThreadId
import org.fossify.messages.extensions.messagingUtils
import org.fossify.messages.messaging.getSendMessageSettings
import org.fossify.messages.messaging.sendMessageCompat
import org.fossify.messages.models.Attachment
import org.gisa.shout.services.content.ShoutSMSCategory

/**
 * These functions add Shoutified encrypted text and data and control messages to the default sending functions in Messaging.
 *
 * TODO: Support all kinds of message.
 * TODO: Compression y/n
 */

class SendingUtils(val context: Context) {

    val encodingUtils = context.encodingUtils
    val messagingUtils = context.messagingUtils
    val settings = context.getSendMessageSettings()

    fun sendMessageNormallyOrViaShout(
                                      text: String,
                                      addresses: Set<String>,
                                      subscriptionId: Int,
                                      attachments: List<Attachment>,
                                      messageId: Long? = null,
                                      isShout: Boolean
                                      ) {

        if (isShout) {
            sendMessageAsShout(text, addresses, subscriptionId, attachments, messageToResend, isSendingShoutMessages)
        }
        else {
            context.sendMessageCompat(text, addresses.toList(), subscriptionId, attachments, messageToResend, isSendingShoutMessages)
        }

    }

    private fun sendMessageAsShout(
        text: String,
        addresses: Set<String>,
        subId: Int,
        requireDeliveryReport: Boolean,
        messageId: Long? = null,
        shoutSmsCategory: ShoutSMSCategory
    ) {
        if (messageId == null) {
            throw Exception("No message ID available for sending.")
        }

        val threadId = context.getThreadId(addresses.toSet()) // Does this get our threadId?

        val shoutTexts = encodingUtils.encodeAndEncrypt(text, shoutSmsCategory, threadId)

        for (text in shoutTexts) {
            messagingUtils.sendSmsMessage(
                text = text,
                addresses = addresses.toSet(),
                subId = settings.subscriptionId,
                requireDeliveryReport = settings.deliveryReports,
                messageId = messageId
            )
        }
    }

    // TODO: Determine needs for attachment
    fun sendDataMessage() {

    }

    fun sendHandshakeMessage() {

    }

    fun sendRatchetMessage() {

    }

    fun sendErrorMessage() {

    }

}
