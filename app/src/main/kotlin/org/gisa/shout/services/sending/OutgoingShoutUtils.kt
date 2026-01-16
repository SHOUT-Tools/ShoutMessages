package org.gisa.shout.services.sending

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.provider.Telephony
import com.klinker.android.send_message.Settings
import kotlinx.coroutines.runBlocking
import org.fossify.commons.R
import org.fossify.commons.extensions.showErrorToast
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.extensions.chatMessageUtils
import org.fossify.messages.extensions.transportDecodingUtils
import org.fossify.messages.extensions.transportEncodingUtils
import org.fossify.messages.extensions.getThreadId
import org.fossify.messages.extensions.messagingUtils
import org.fossify.messages.extensions.shoutSessionsDb
import org.fossify.messages.extensions.shoutsDB
import org.fossify.messages.helpers.FILE_SIZE_NONE
import org.fossify.messages.messaging.getSendMessageSettings
import org.fossify.messages.messaging.sendMessageCompat
import org.fossify.messages.models.Attachment
import org.fossify.messages.models.shout.Shout
import org.fossify.messages.models.shout.ShoutTransportMeta
import org.fossify.messages.models.shout.ThreadId
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.services.codec.Ciphertext
import org.gisa.shout.services.content.handlers.ShoutConversation
import org.gisa.shout.services.content.handlers.ShoutSMSCategory
import androidx.core.net.toUri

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
    val chatMessageUtils = context.chatMessageUtils

    val settings = context.getSendMessageSettings()

    suspend fun sendMessageNormallyOrViaShout(
                                      text: String,
                                      threadId: ThreadId,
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
        }
        else {
            context.sendMessageCompat(
                text,
                addresses.toList(),
                subscriptionId,
                attachments,
                messageId)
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

        val threadIdForEncoding = context.getThreadId(addresses.toSet()) // Does this get our threadId? Don't we really want session ID instead?

        // TODO: Should this not be Session ID? How is it finding the Session?
        val shoutTexts = transportEncodingUtils.encodeAndEncrypt(text, shoutSmsCategory, threadIdForEncoding)

        for (text in shoutTexts) {

            validateOutgoingMessage(text, addresses.first())

            messagingUtils.sendSmsMessage(
                text = text,
                addresses = addresses.toSet(),
                subId = settings.subscriptionId,
                requireDeliveryReport = settings.deliveryReports,
                messageId = messageId
            )


            // TODO: Can we get the threadID here?
        }

        // TODO: If a Shout failed to send, stick an error badge on the UI representation of the message

        val threadId = getThreadIdFromLastSentMessage()
        if (threadId == null) { throw Error("Could not find threadID from last sent Shout SMS") }
        createNewShoutForSentMessage(text, threadId, addresses.first())
        return threadId
    }

    // If a Shout conversation has just started we may need to retrieve this
    suspend fun getThreadIdFromLastSentMessage(): ThreadId? {
        val content_uri = "content://sms/sent".toUri()
        val sortOrder = "date DESC LIMIT 1"

        var threadId:Long? = null

        val cursor = context.contentResolver.query(content_uri, null, null, null, sortOrder)?.use {
            if (it.moveToFirst()) {
                val body = it.getString(it.getColumnIndexOrThrow("body"))
                threadId = it.getLong(it.getColumnIndexOrThrow("thread_id"))
            }
        }

        return threadId
    }

    suspend fun createNewShoutForSentMessage(text: String, threadId: ThreadId, phoneNumber: String) {
        var session = ShoutSession.attemptToFindExistingShoutSession(threadId, phoneNumber, context) ?: throw Error("Could not find Shout session when creating a new Shout ")

        val newShoutConversation = ShoutConversation(
            threadId,
            phoneNumber,
            session
        )

        val newShout = Shout.createNewShout(text, newShoutConversation, null, context)

        chatMessageUtils.updateDbWithNewShout(newShout) // So that the snippet goes in too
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

    fun sendHandshakeMessage(encodedHandshakeMessage: Ciphertext, address: String) {
        val subId = Settings.DEFAULT_SUBSCRIPTION_ID

        // TODO: Handshake validation. It does not use Shout transport data so it needs different validation

        messagingUtils.sendSmsMessage(
            text = encodedHandshakeMessage,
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

    // TODO: DRY, is there a good utility class for this?


}
