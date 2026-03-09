package org.gisa.shout.services.sending

import android.content.Context
import android.provider.Telephony.Threads
import com.klinker.android.send_message.Settings
import org.fossify.commons.R
import org.fossify.commons.extensions.showErrorToast
import org.fossify.messages.extensions.chatMessageUtils
import org.fossify.messages.extensions.transportDecodingUtils
import org.fossify.messages.extensions.transportEncodingUtils
import org.fossify.messages.extensions.getThreadId
import org.fossify.messages.extensions.messagingUtils
import org.fossify.messages.messaging.getSendMessageSettings
import org.fossify.messages.messaging.sendMessageCompat
import org.fossify.messages.models.Attachment
import org.fossify.messages.models.shout.Shout
import org.fossify.messages.models.shout.ShoutTransportMeta
import org.fossify.messages.models.shout.ThreadId
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.services.codec.Ciphertext
import org.gisa.shout.services.content.handlers.ShoutConversationRecord
import org.gisa.shout.services.content.handlers.ShoutSMSCategory
import org.fossify.messages.extensions.getSessionId
import org.fossify.messages.extensions.incomingHandshakeMessagesUtils
import org.fossify.messages.extensions.shoutSessionsDb
import org.gisa.shout.handshake.HandshakeUIEvent
import org.gisa.shout.models.ShoutSessionId
import org.greenrobot.eventbus.EventBus

/**
 * These functions add Shoutified encrypted text and data and control messages to the default sending functions in Messaging.
 *
 * TODO: Handle attachments sent by user.
 * TODO: For resending we should be able to save as Message Parts, right? Or is that not recreated until the resend request?
 * TODO: Compression
 * TODO: Request resends.
 */

class OutgoingShoutUtils(val context: Context) {

    val transportEncodingUtils = context.transportEncodingUtils
    val transportDecodingUtils = context.transportDecodingUtils
    val messagingUtils = context.messagingUtils
    val chatMessageUtils = context.chatMessageUtils
    val shoutSessionsDb = context.shoutSessionsDb

    val settings = context.getSendMessageSettings()

    suspend fun sendMessageNormallyOrViaShout(
                                      text: String,
                                      threadId: ThreadId?,
                                      addresses: Set<String>,
                                      subscriptionId: Int,
                                      attachments: List<Attachment>,
                                      messageId: Long? = null,
                                      isShout: Boolean
                                      ): ThreadId? {

        if (isShout) {

            return sendChatMessageAsShout(
                text,
                threadId,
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
        threadId: ThreadId?,
        addresses: Set<String>,
        subId: Int,
        attachments: List<Attachment>,
        messageId: Long? = null,                // TODO: Understand if needed
        shoutSmsCategory: ShoutSMSCategory
    ): ThreadId {

        val session = lookupSession(
            threadId = threadId,
            addresses = addresses
        ) ?: throw Error("Could not get session for outgoing shout message to $addresses[0].")
        require(session.id != null) { "Session was missing the ID we needed for sending" }

        // TODO: Bundle both text and attachment into one Shout sequence. Right now we just do one or the other, text or data message.

        if (text.isNotEmpty()) {
            val textAsSMSParts = transportEncodingUtils.encodeAndEncrypt(text, shoutSmsCategory, session.id)

            for (text in textAsSMSParts) {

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

        if (attachments.isNotEmpty()) {
            sendAttachmentsAsSMSParts(text, addresses, subId, attachments)
        }

        // TODO: If a Shout failed to send, show in UI with, e.g., error badge and greyed-out block

        val reliableThreadId = threadId ?: Threads.getOrCreateThreadId(context, addresses)

        if (text.isNotEmpty()) {
            insertNewShoutForSentChatMessage(text, reliableThreadId, addresses.first())
        }
        if (attachments.isNotEmpty()) {
            // TODO: Insert new shout for sent image.
        }

        return threadId ?: 0        // TODO: Improve this
    }


    // TODO: Put this into a utils function. It's like the one in Context but it is equipped with E.164
    private fun lookupSession(threadId: ThreadId?, addresses: Set<String>): ShoutSession {
        var shoutSession: ShoutSession?

        for (address in addresses) {
            if (address != null) {
                val foundSession = shoutSessionsDb.getShoutSessionWithPhoneNumber(address)
                if (foundSession != null) {
                    return foundSession
                }
            }
        }

        if (threadId != null) {
            val foundSessionFromKnownThreadId = shoutSessionsDb.getShoutSessionWithThreadId(threadId)
            if (foundSessionFromKnownThreadId != null) {
                return foundSessionFromKnownThreadId
            }
        }

        val normalizedThreadId = Threads.getOrCreateThreadId(context, addresses)
        val foundSessionFromNormalizedThreadId = shoutSessionsDb.getShoutSessionWithThreadId(normalizedThreadId)

        if (foundSessionFromNormalizedThreadId != null) {
            return foundSessionFromNormalizedThreadId
        }
        // TODO. E164ify the number.

        throw Exception("Could not look up threadID for number $addresses[0]")

    }

    // If a Shout conversation has just started we may need to retrieve this

    suspend fun insertNewShoutForSentChatMessage(text: String, threadId: ThreadId, phoneNumber: String) {
        val session = ShoutSession.attemptToFindExistingShoutSession(threadId, phoneNumber, context) ?: throw Error("Could not find Shout session when creating a new Shout ")

        val newShoutConversation = ShoutConversationRecord(
            threadId,
            phoneNumber,
            session
        )

        val newShout = Shout.createNewShout(text, newShoutConversation, null, null, context, false)

        chatMessageUtils.updateDbWithNewShout(newShout) // So that the snippet goes in too
    }

    // TODO: Determine whether we need special MMS-style intents afterwards to know that it was sent.
    // TODO: Support more than one attachment.


    fun sendAttachmentsAsSMSParts(text: String,
                                  addresses: Set<String>,
                                  subId: Int,
                                  attachments: List<Attachment>,
                                  messageId: Long? = null) {

        try {
            val attachment = attachments[0] // TODO: More than one attachment goes out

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

    // Handshakes are sent differently because they are not part of the same Shout transport protocol
    suspend fun sendHandshakeMessage(encodedHandshakeMessage: Ciphertext, address: String) {
        val subId = Settings.DEFAULT_SUBSCRIPTION_ID

        // TODO: Handshake validation.

        messagingUtils.sendSmsMessage(
            text = encodedHandshakeMessage,
            addresses = setOf(address),
            subId = subId,
            requireDeliveryReport = false
        )

        // TODO: And update session snippet?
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
