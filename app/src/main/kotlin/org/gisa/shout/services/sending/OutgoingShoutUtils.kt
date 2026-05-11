package org.gisa.shout.services.sending

import android.content.Context
import android.provider.Telephony.Threads
import android.util.Log
import com.klinker.android.send_message.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.fossify.commons.extensions.toast
import org.fossify.messages.extensions.chatMessageUtils
import org.fossify.messages.extensions.getHandshakeSubId
import org.fossify.messages.extensions.transportEncodingUtils
import org.fossify.messages.extensions.messagingUtils
import org.fossify.messages.messaging.getSendMessageSettings
import org.fossify.messages.messaging.sendMessageCompat
import org.fossify.messages.models.Attachment
import org.gisa.shout.models.Shout
import org.fossify.messages.models.shout.ThreadId
import org.gisa.shout.services.codec.Ciphertext
import org.gisa.shout.services.content.handlers.ShoutConversationRecord
import org.gisa.shout.services.content.handlers.ShoutSMSCategory
import org.fossify.messages.extensions.phoneNumberUtils
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.extensions.toArrayList
import org.fossify.messages.models.MessageAttachment
import org.gisa.shout.models.ShoutSession


/**
 * These functions add Shoutified encrypted text and data and control messages to the default sending functions in Messaging.
 *
 * TODO: For resending we should be able to save as Message Parts, right? Or is that not recreated until the resend request?
 * TODO: Compression
 * TODO: Request resends.
 */

class OutgoingShoutUtils(val context: Context) {
    val transportEncodingUtils by lazy { context.transportEncodingUtils }
    val messagingUtils by lazy { context.messagingUtils }
    val chatMessageUtils by lazy { context.chatMessageUtils }
    val sessionsDb by lazy { context.sessionsDb }
    val standardizedPhoneNumberUtils by lazy { context.phoneNumberUtils }

    val settings by lazy { context.getSendMessageSettings() }

    val shouldSendChunksWithDelay = false

    suspend fun sendMessageNormallyOrViaShout(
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
        } else {
            context.sendMessageCompat(
                text,
                addresses.toList(),
                subscriptionId,
                attachments,
                messageId
            )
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
        val session = sessionsDb.getShoutSessionWithPhoneNumber(phoneNumber)
            ?: throw Error("Could not get session for outgoing shout message with phone number ${phoneNumber}.")

        require(session.id != null) { "Session was missing the ID we needed for sending an encrypted message" }

        // TODO: Bundle both text and attachment into one Shout sequence. Right now we just do one or the other, text or data message.

        if (text.isNotEmpty()) {
            val textAsSMSParts = transportEncodingUtils.encodeAndEncrypt(
                text,
                shoutSmsCategory,
                phoneNumber
            )

            for (smsText in textAsSMSParts) {

                messagingUtils.sendSmsMessage(
                    text = smsText,
                    addresses = setOf(phoneNumber),
                    subId = settings.subscriptionId,
                    requireDeliveryReport = settings.deliveryReports,
                    messageId = messageId
                )
            }
        }

        val threadId = Threads.getOrCreateThreadId(context, phoneNumber)

        if (attachments.isNotEmpty()) {
            sendAttachmentsAsSMSParts(text, threadId, addresses, subId, attachments)
        }

        // TODO: If a Shout failed to send, show in UI with, e.g., error badge and greyed-out block

        if (text.isNotEmpty()) {
            insertNewShoutForSentChatMessage(text, threadId, phoneNumber, session, attachments)
        }

        return threadId ?: 0        // TODO: Deprecate need for threadId
    }


    // If a Shout conversation has just started we may need to retrieve this

    suspend fun insertNewShoutForSentChatMessage(text: String, threadId: ThreadId, standardizedPhoneNumber: String, session: ShoutSession, attachments: List<Attachment>? = null) {

        // TODO: Retire this in favor of only needing the phone number.
        val newShoutConversationRecord = ShoutConversationRecord(
            threadId,
            standardizedPhoneNumber,
            session
        )


        val messageAttachment = if (attachments == null || attachments.isEmpty()) {
            null
        } else {
            MessageAttachment(0, "image", attachments.toArrayList())
        }

        val newShout = Shout.createNewShout(text, newShoutConversationRecord, null, messageAttachment, context, false)
        chatMessageUtils.updateDbWithNewShout(newShout) // So that the snippet updates too
    }

    // TODO: Intents that come back afterwards to manage sending progress.
    // TODO: Support more than one attachment.

    suspend fun sendAttachmentsAsSMSParts(
        text: String,
        threadId: ThreadId,
        addresses: Set<String>,
        subId: Int,
        attachments: List<Attachment>,
        messageId: Long? = null
    ) {

        try {
            val attachment = attachments[0]

            val uri = attachment.getUri()
            context.contentResolver.openInputStream(uri)?.use {
                val bytes = it.readBytes()

                val shoutTextsEncodingAttachment = transportEncodingUtils.encodeAndEncryptData(bytes, ShoutSMSCategory.DATA, addresses.first())

                val phoneNumber = addresses.toList().first()
                showLargeShoutProgressMessage(shoutTextsEncodingAttachment.count(), threadId, phoneNumber)

                for (text in shoutTextsEncodingAttachment) {
                    messagingUtils.sendSmsMessage(
                        text = text,
                        addresses = addresses.toSet(),
                        subId = subId, // TODO: Or settings.subscriptionId?
                        requireDeliveryReport = settings.deliveryReports,
                        messageId = messageId
                    )
                    if (shouldSendChunksWithDelay) {
                        delay(5000) // TODO: Replace with better queueing
                    }
                }
            }
        } catch (e: Exception) {
            Log.d("SHOUT", e.message!!)
            throw e
        }
    }

    // Handshakes are sent differently because they are not part of the same Shout transport protocol
    suspend fun sendHandshakeMessage(encodedHandshakeMessage: Ciphertext, address: String) {
        // TODO: Handshake validation.

        val standardizedPhoneNumber = standardizedPhoneNumberUtils.standardizeIntoE164(address)

        var subId = context.getHandshakeSubId(standardizedPhoneNumber)
        if(subId == -1) {
            subId = Settings.DEFAULT_SUBSCRIPTION_ID
        }

        messagingUtils.sendSmsMessage(
            text = encodedHandshakeMessage,
            addresses = setOf(standardizedPhoneNumber),
            subId = subId,
            requireDeliveryReport = false
        )

        // TODO: And update session snippet?
    }

    private suspend fun showLargeShoutProgressMessage(numSegments: Int, threadId: ThreadId, phoneNumber: String) {
        //
        // Refresh
        val session = sessionsDb.getShoutSessionWithPhoneNumber(phoneNumber) ?: throw Error("Could not get session needed for inserting message")

        insertNewShoutForSentChatMessage(
            "Sending image in $numSegments SMS text messages.",
            threadId, phoneNumber, session, null
        )

    }


}
