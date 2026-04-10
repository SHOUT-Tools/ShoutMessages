package org.gisa.shout.services.sending

import android.content.Context
import android.provider.Telephony.Threads
import com.klinker.android.send_message.Settings
import org.fossify.commons.R
import org.fossify.commons.extensions.showErrorToast
import org.fossify.messages.extensions.chatMessageUtils
import org.fossify.messages.extensions.transportDecodingUtils
import org.fossify.messages.extensions.transportEncodingUtils
import org.fossify.messages.extensions.messagingUtils
import org.fossify.messages.messaging.getSendMessageSettings
import org.fossify.messages.messaging.sendMessageCompat
import org.fossify.messages.models.Attachment
import org.fossify.messages.models.shout.Shout
import org.fossify.messages.models.shout.ShoutTransportMeta
import org.fossify.messages.models.shout.ThreadId
import org.gisa.shout.services.codec.Ciphertext
import org.gisa.shout.services.content.handlers.ShoutConversationRecord
import org.gisa.shout.services.content.handlers.ShoutSMSCategory
import org.fossify.messages.extensions.phoneNumberUtils
import org.fossify.messages.extensions.sessionsDb
import org.gisa.shout.models.ShoutSession

/**
 * These functions add Shoutified encrypted text and data and control messages to the default sending functions in Messaging.
 *
 * TODO: Handle attachments sent by user.
 * TODO: For resending we should be able to save as Message Parts, right? Or is that not recreated until the resend request?
 * TODO: Compression
 * TODO: Request resends.
 */

class OutgoingShoutUtils(val context: Context) {

    val transportEncodingUtils by lazy { context.transportEncodingUtils }
    val transportDecodingUtils by lazy { context.transportDecodingUtils }
    val messagingUtils by lazy { context.messagingUtils }
    val chatMessageUtils by lazy { context.chatMessageUtils }
    val sessionsDb by lazy { context.sessionsDb }
    val standardizedPhoneNumberUtils by lazy { context.phoneNumberUtils }

    val settings by lazy { context.getSendMessageSettings() }

    suspend fun sendMessageNormallyOrViaShout(
        text: String,
        addresses: Set<String>,
        subscriptionId: Int,
        attachments: List<Attachment>,
        messageId: Long? = null,
        isShout: Boolean
    ): ThreadId? {

        if (isShout) {
            return sendChatMessageAsShout(
                text,
                addresses,
                subscriptionId,
                attachments,
                messageId,
                ShoutSMSCategory.CONTENT_UNCOMPRESSED
            )
        } else {
            context.sendMessageCompat(
                text,
                addresses.toList(),
                subscriptionId,
                attachments,
                messageId
            )
            return null
        }
    }

    private suspend fun sendChatMessageAsShout(
        text: String,
        addresses: Set<String>,
        subId: Int,
        attachments: List<Attachment>,
        messageId: Long? = null,
        shoutSmsCategory: ShoutSMSCategory
    ): ThreadId {
        val phoneNumber = addresses.first()
        val session = getSessionForPhoneNumber(phoneNumber)
        require(session.id != null) { "Session was missing the ID we needed for sending an encrypted message" }

        // TODO: Bundle both text and attachment into one Shout sequence. Right now we just do one or the other, text or data message.

        if (text.isNotEmpty()) {
            val textAsSMSParts = transportEncodingUtils.encodeAndEncrypt(text, shoutSmsCategory, session.id)

            for (smsText in textAsSMSParts) {

                messagingUtils.sendSmsMessage(
                    text = smsText,
                    addresses = setOf(addresses.first()),
                    subId = settings.subscriptionId,
                    requireDeliveryReport = settings.deliveryReports,
                    messageId = messageId
                )
            }
        }

        if (attachments.isNotEmpty()) {
            sendAttachmentsAsSMSParts(text, addresses, subId, attachments)
        }

        // TODO: If a Shout failed to send, show in UI with, e.g., error badge and greyed-out block

        val threadId = Threads.getOrCreateThreadId(context, phoneNumber)

        if (text.isNotEmpty()) {
            insertNewShoutForSentChatMessage(text, threadId, phoneNumber, session)
        }
        if (attachments.isNotEmpty()) {
            // TODO: Insert new shout for sent image.
        }

        return threadId ?: 0        // TODO: Improve this
    }


    // If a Shout conversation has just started we may need to retrieve this

    suspend fun insertNewShoutForSentChatMessage(text: String, threadId: ThreadId, standardizedPhoneNumber: String, session: ShoutSession) {

        val newShoutConversation = ShoutConversationRecord(
            threadId,
            standardizedPhoneNumber,
            session
        )

        val newShout = Shout.createNewShout(text, newShoutConversation, null, null, context, false)

        chatMessageUtils.updateDbWithNewShout(newShout) // So that the snippet goes in too
    }

    // TODO: Determine whether we need special MMS-style intents afterwards to know that it was sent.
    // TODO: Support more than one attachment.
    // TODO: Support alternative subId if needed

    fun sendAttachmentsAsSMSParts(
        text: String,
        addresses: Set<String>,
        subId: Int,
        attachments: List<Attachment>,
        messageId: Long? = null
    ) {
        try {
            val phoneNumber = addresses.first()
            val session = getSessionForPhoneNumber(phoneNumber)
            require(session.id != null) { "Session was missing the ID we needed for sending an encrypted message" }

            val attachment = attachments[0] // TODO: More than one attachment goes out
            val uri = attachment.getUri()
            context.contentResolver.openInputStream(uri)?.use {
                val bytes = it.readBytes()

                val shoutTexts = transportEncodingUtils.encodeAndEncryptData(bytes, ShoutSMSCategory.DATA, session.id)

                TODO("Sending is not ready yet")

                // TODO: Show progress in UI -- perhaps offload to some "sending image" progress activity.
                // Or at least have some new kind of IMAGE_SENDING cell show up in the table.

                // TODO: 5-second delay.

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
        } catch (e: Exception) {
            context.showErrorToast(e)
        } catch (e: Error) {
            context.showErrorToast(e.localizedMessage ?: context.getString(R.string.unknown_error_occurred))
        }

    }

    // Handshakes are sent differently because they are not part of the same Shout transport protocol
    suspend fun sendHandshakeMessage(encodedHandshakeMessage: Ciphertext, address: String) {
        val subId = Settings.DEFAULT_SUBSCRIPTION_ID

        // TODO: Handshake validation.

        val standardizedPhoneNumber = standardizedPhoneNumberUtils.standardizeIntoE164(address)

        messagingUtils.sendSmsMessage(
            text = encodedHandshakeMessage,
            addresses = setOf(standardizedPhoneNumber),
            subId = subId,
            requireDeliveryReport = false
        )

        // TODO: And update session snippet?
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
        val newMessagePart = transportDecodingUtils.bodyTextToMessagePart(outgoingString, message = null, phoneNumber = phoneNumber)
        return (newMessagePart != null)
    }

    private fun getSessionForPhoneNumber(phoneNumber: String): ShoutSession {
        return sessionsDb.getShoutSessionWithPhoneNumber(phoneNumber)
            ?: throw Error("Could not get session for outgoing shout message with phone number ${phoneNumber}.")

    }

}
