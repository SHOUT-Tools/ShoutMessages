package org.gisa.shout.utils.sending

import android.content.Context
import android.util.Log
import com.klinker.android.send_message.Settings
import org.fossify.messages.extensions.chatMessageUtils
import org.fossify.messages.extensions.getHandshakeSubId
import org.fossify.messages.extensions.getThreadId
import org.fossify.messages.extensions.transportEncodingUtils
import org.fossify.messages.extensions.messagingUtils
import org.fossify.messages.extensions.outgoingSmsQueueUtils
import org.fossify.messages.messaging.getSendMessageSettings
import org.fossify.messages.messaging.sendMessageCompat
import org.fossify.messages.models.Attachment
import org.gisa.shout.models.Shout
import org.fossify.messages.models.shout.ThreadId
import org.gisa.shout.utils.codec.Ciphertext
import org.gisa.shout.utils.content.handlers.ShoutSMSCategory
import org.fossify.messages.extensions.phoneNumberUtils
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.extensions.toArrayList
import org.fossify.messages.models.MessageAttachment
import org.gisa.shout.models.ShoutSessionId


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
    val messagingUtils by lazy { context.messagingUtils }
    val chatMessageUtils by lazy { context.chatMessageUtils }
    val sessionsDb by lazy { context.sessionsDb }
    val standardizedPhoneNumberUtils by lazy { context.phoneNumberUtils }
    val outgoingTimeReleaseSendUtils by lazy { context.outgoingSmsQueueUtils }


    val settings by lazy { context.getSendMessageSettings() }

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
            return
        }
    }

    private suspend fun sendChatMessageAsShout(
        text: String,
        addresses: Set<String>,
        subId: Int,
        attachments: List<Attachment>,
        messageId: Long? = null,
        shoutSmsCategory: ShoutSMSCategory
    ) {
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

            outgoingTimeReleaseSendUtils.queueTextsForSending(textAsSMSParts, phoneNumber)

        }

        val threadId = context.getThreadId(phoneNumber)

        if (attachments.isNotEmpty()) {
            sendAttachmentsAsSMSParts(text, threadId, addresses, subId, attachments)
        }

        // TODO: If a Shout failed to send, show in UI with, e.g., error badge and greyed-out block

        if (text.isNotEmpty()) {
            insertNewShoutForSentChatMessage(text, threadId, phoneNumber, session.id, attachments)
        }

        return
    }


    // If a Shout conversation has just started we may need to retrieve this

    suspend fun insertNewShoutForSentChatMessage(text: String, threadId: ThreadId, standardizedPhoneNumber: String, sessionId: ShoutSessionId, attachments: List<Attachment>? = null) {

        val messageAttachment = if (attachments == null || attachments.isEmpty()) {
            null
        } else {
            MessageAttachment(0, "image", attachments.toArrayList())
        }

        val newShout = Shout.createNewShout(
            plaintext = text,
            phoneNumber = standardizedPhoneNumber,
            sessionId = sessionId,
            isIncoming = false,
            photoUri = "#",
            attachment = messageAttachment,
            isPlaceholder = false,
            subId = context.getHandshakeSubId(standardizedPhoneNumber),
            context = context
        )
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
            val phoneNumber = addresses.toList()[0]
            val attachment = attachments[0]

            val uri = attachment.getUri()
            context.contentResolver.openInputStream(uri)?.use {
                val bytes = it.readBytes()

                val shoutTextsEncodingAttachment = transportEncodingUtils.encodeAndEncryptData(bytes, ShoutSMSCategory.DATA, addresses.first())

                    outgoingTimeReleaseSendUtils.queueTextsForSending(
                        shoutTextsEncodingAttachment,
                        phoneNumber
                    )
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




}
