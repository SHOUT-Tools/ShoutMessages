package org.gisa.shout.services.sending

import android.content.Context
import com.klinker.android.send_message.Settings
import org.fossify.commons.R
import org.fossify.commons.extensions.showErrorToast
import org.fossify.messages.extensions.transportDecodingUtils
import org.fossify.messages.extensions.transportEncodingUtils
import org.fossify.messages.extensions.getThreadId
import org.fossify.messages.extensions.messagingUtils
import org.fossify.messages.messaging.getSendMessageSettings
import org.fossify.messages.messaging.sendMessageCompat
import org.fossify.messages.models.Attachment
import org.fossify.messages.models.shout.ShoutTransportMeta
import org.gisa.shout.services.codec.Ciphertext
import org.gisa.shout.services.content.handlers.ShoutSMSCategory

/**
 * These functions add Shoutified encrypted text and data and control messages to the default sending functions in Messaging.
 *
 * TODO: For resending we should be able to save as Message Parts, right? Or is that not recreated until the resend request?
 * TODO: Compression
 * TODO: Request resends.
 */

class OutgoingShoutUtils(val context: Context) {

    val transportEncodingUtils = context.transportEncodingUtils
    val transportDecodingUtils = context.transportDecodingUtils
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

        val shoutTexts = transportEncodingUtils.encodeAndEncrypt(text, shoutSmsCategory, threadId)

        for (text in shoutTexts) {

            validateOutgoingMessage(text, addresses.first())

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

                val threadId = context.getThreadId(addresses.toSet()) // Does this get our threadId?
                val shoutTextsEncodingAttachment = transportEncodingUtils.encodeAndEncryptData(bytes, ShoutSMSCategory.DATA, threadId)

                for (text in shoutTextsEncodingAttachment) {
                    messagingUtils.sendSmsMessage(
                        text = text,
                        addresses = addresses.toSet(),
                        subId = settings.subscriptionId,
                        requireDeliveryReport = settings.deliveryReports,
                        messageId = messageId
                    )
                }

            }
        } catch (e: Exception) {
            context.showErrorToast(e)
        } catch (e: Error) {
            context.showErrorToast(e.localizedMessage ?: context.getString(R.string.unknown_error_occurred))
        }

    }

    // TODO: Determine if message ID even matters here
    fun sendHandshakeMessage(encryptedHandshakeMessage: Ciphertext, address: String, messageId: Long) {
        val subId = Settings.DEFAULT_SUBSCRIPTION_ID

        validateOutgoingMessage(encryptedHandshakeMessage, phoneNumber = address)

        messagingUtils.sendSmsMessage(
            text = encryptedHandshakeMessage,
            addresses = setOf(address),
            subId = subId,
            requireDeliveryReport = false
        )
    }

    fun sendRatchetMessage() {

    }

    fun sendErrorMessage() {

    }

    // MARK: Validation

    private fun validateOutgoingMessage(outgoingString: String, phoneNumber: String) {
        val validTransportMetadata = hasValidTransportMetadata(outgoingString) == true
        if (!validTransportMetadata) {
            throw Exception("Outgoing message lacked valid transport metadata")
        }
        val canFormValidMessagePart = canFormValidMessagePart(outgoingString, phoneNumber)
        if (!canFormValidMessagePart) {
            throw Exception("Could not form valid message part.")
        }
    }

    private fun hasValidTransportMetadata(outgoingString: String): Boolean {
        ShoutTransportMeta.fromString(outgoingString)?.let {
            return true
        }
        return false
    }

    private fun canFormValidMessagePart(outgoingString: String, phoneNumber: String): Boolean {
        val newMessagePart = transportDecodingUtils.bodyTextToMessagePart(outgoingString, message=null, phoneNumber=phoneNumber)
        return (newMessagePart != null)
    }


}
