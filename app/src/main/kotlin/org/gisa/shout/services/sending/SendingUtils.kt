package org.gisa.shout.services.sending

import android.content.Context
import org.fossify.commons.extensions.showErrorToast
import org.fossify.messages.extensions.encodingUtils
import org.fossify.messages.extensions.getThreadId
import org.fossify.messages.extensions.isPlainTextMimeType
import org.fossify.messages.extensions.messagingUtils
import org.fossify.messages.messaging.getSendMessageSettings
import org.fossify.messages.messaging.sendMessageCompat
import org.fossify.messages.models.Attachment
import org.gisa.shout.services.content.ShoutSMSCategory

/**
 * These functions add Shoutified encrypted text and data and control messages to the default sending functions in Messaging.
 *
 * TODO: Support all kinds of message.
 * TODO: Compression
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
            sendChatMessageAsShout(
                text,
                addresses,
                subscriptionId,
                attachments,
                messageId,
                ShoutSMSCategory.CONTENT_UNCOMPRESSED
            )
        }
        else {
            context.sendMessageCompat(
                text,
                addresses.toList(),
                subscriptionId,
                attachments,
                messageId)
        }
    }

    private fun sendChatMessageAsShout(
        text: String,
        addresses: Set<String>,
        subId: Int,
        attachments: List<Attachment>,
        messageId: Long? = null,
        shoutSmsCategory: ShoutSMSCategory
    ) {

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

    // TODO: Determine whether we need special MMS-style intents afterwards to know that it was sent.

    fun sendAttachmentAsShoutData( text: String,
                                   addresses: Set<String>,
                                   subId: Int,
                                   attachment: Attachment,
                                   messageId: Long? = null) {

        try {
            val uri = attachment.getUri()
            context.contentResolver.openInputStream(uri)?.use {
                val bytes = it.readBytes()
                val mimeType = if (attachment.mimetype.isPlainTextMimeType()) {
                    "application/txt"
                } else {
                    attachment.mimetype
                }
                val name = attachment.filename

                val threadId = context.getThreadId(addresses.toSet()) // Does this get our threadId?

                val shoutTextsEncodingAttachment = encodingUtils.encodeAndEncryptData(bytes)

                // TODO: And just send that stuff as if it were texts!
            }
        } catch (e: Exception) {
            context.showErrorToast(e)
        } catch (e: Error) {
            context.showErrorToast(e.localizedMessage ?: context.getString(org.fossify.commons.R.string.unknown_error_occurred))
        }


    }

    fun sendHandshakeMessage() {

    }

    fun sendRatchetMessage() {

    }

    fun sendErrorMessage() {

    }

}
