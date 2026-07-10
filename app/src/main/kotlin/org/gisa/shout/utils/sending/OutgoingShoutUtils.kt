package org.gisa.shout.services.sending

import android.content.Context
import android.provider.Telephony.Threads
import android.util.Log
import com.klinker.android.send_message.Settings
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import org.fossify.messages.activities.shout.ThreadActivityViewModel
import org.fossify.messages.extensions.chatMessageUtils
import org.fossify.messages.extensions.getHandshakeSubId
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.transportEncodingUtils
import org.fossify.messages.extensions.messagingUtils
import org.fossify.messages.messaging.getSendMessageSettings
import org.fossify.messages.messaging.sendMessageCompat
import org.fossify.messages.models.Attachment
import org.gisa.shout.models.Shout
import org.gisa.shout.models.ThreadId
import org.fossify.messages.extensions.phoneNumberUtils
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.extensions.toArrayList
import org.fossify.messages.models.MessageAttachment
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.utils.codec.Ciphertext
import org.gisa.shout.utils.content.handlers.ShoutSMSCategory
import kotlin.time.Duration.Companion.milliseconds


/**
 * These functions add Shoutified encrypted text and data and control messages to the default sending functions in Messaging.
 *
 */

typealias UIStateForOutgoingSMS = MutableStateFlow<ThreadActivityViewModel.OutgoingSmsUiState?>

class OutgoingShoutUtils(val context: Context) {
    val transportEncodingUtils by lazy { context.transportEncodingUtils }
    val messagingUtils by lazy { context.messagingUtils }
    val chatMessageUtils by lazy { context.chatMessageUtils }
    val sessionsDb by lazy { context.sessionsDb }
    val standardizedPhoneNumberUtils by lazy { context.phoneNumberUtils }
    val settings by lazy { context.getSendMessageSettings() }
    val loggingUtils = context.loggingUtils

    val shouldSendChunksWithDelay = false

    suspend fun sendMessageNormallyOrViaShout(
        text: String,
        addresses: Set<String>,
        subscriptionId: Int,
        attachments: List<Attachment>,
        messageId: Long? = null,
        isShout: Boolean,
        uiOutgoingSMSState: UIStateForOutgoingSMS,
    ) {

        if (isShout) {
            sendChatMessageAsShout(
                text,
                addresses,
                subscriptionId,
                attachments,
                messageId,
                ShoutSMSCategory.CONTENT_UNCOMPRESSED,
                uiOutgoingSMSState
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
        shoutSmsCategory: ShoutSMSCategory,
        uiState: UIStateForOutgoingSMS
    ): ThreadId {
        val phoneNumber = addresses.first()
        val session = sessionsDb.getShoutSessionWithPhoneNumber(phoneNumber)
            ?: throw Error("Could not get session for outgoing shout message with phone number ${phoneNumber}.")

        require(session.id != null) { "Session was missing the ID we needed for sending an encrypted message" }


        if (text.isNotEmpty()) {
            val textAsSMSParts = transportEncodingUtils.encodeAndEncryptText(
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

                if (textAsSMSParts.count() > 1) {
                    delay(5000.milliseconds)
                }

                uiState.value?.also {
                    it.numPartsSent += 1
                    if (it.numPartsSent == it.numTotalParts) {
                        delay(2000.milliseconds)
                        uiState.value = null
                    }
                }
            }

        }

        val threadId = Threads.getOrCreateThreadId(context, phoneNumber)

        if (attachments.isNotEmpty()) {
            sendAttachmentsAsSMSParts(text, threadId, addresses, subId, attachments, messageId, uiState)
        }

        if (text.isNotEmpty()) {
            insertNewShoutForSentChatMessage(
                text = text,
                standardizedPhoneNumber = phoneNumber,
                session = session,
                attachments = null
            )
        }

        return threadId ?: 0        // TODO: Deprecate need for threadId
    }


    // If a Shout conversation has just started we may need to retrieve this

    suspend fun insertNewShoutForSentChatMessage(text: String, standardizedPhoneNumber: String, session: ShoutSession, attachments: List<Attachment>? = null) {

         val messageAttachment = if (attachments.isNullOrEmpty()) {
            null
        } else {
            MessageAttachment(0, "image", attachments.toArrayList())
        }

        require(session.id != null) { "Needed session ID "}

        val newShout = Shout.createNewShout(plaintext = text,
            phoneNumber = standardizedPhoneNumber,
            sessionId = session.id,
            isIncoming = false,
            photoUri = null,
            attachment = messageAttachment,
            subId = context.getHandshakeSubId(standardizedPhoneNumber),
            context = context)
        chatMessageUtils.updateDbWithNewShout(newShout) // So that the snippet updates too
    }


    private fun updateProgressUI(messageId: Int?, numPartsSent: Int, numTotalParts: Int,
                                 uiState: UIStateForOutgoingSMS
    ) {
        uiState.value = ThreadActivityViewModel.OutgoingSmsUiState(
            messageId?.toLong() ?: 0,
            numPartsSent,
            numTotalParts
        )
    }

    private fun clearProgressUI(uiState: UIStateForOutgoingSMS) {
        uiState.value = null
    }


    suspend fun sendAttachmentsAsSMSParts(
        text: String,
        threadId: ThreadId,
        addresses: Set<String>,
        subId: Int,
        attachments: List<Attachment>,
        messageId: Long? = null,
        uiState: UIStateForOutgoingSMS
    ) {

        try {
            val attachment = attachments[0]

            val uri = attachment.getUri()
            context.contentResolver.openInputStream(uri)?.use {
                val bytes = it.readBytes()

                val smsChunks = transportEncodingUtils.encodeAndEncryptData(bytes, ShoutSMSCategory.DATA, addresses.first())

                var numPartsSent = 0
                val numTotalParts = smsChunks.count()

                for (text in smsChunks) {
                    updateProgressUI(
                        messageId?.toInt(),
                        numPartsSent,
                        numTotalParts,
                        uiState
                    )
                    messagingUtils.sendSmsMessage(
                        text = text,
                        addresses = addresses.toSet(),
                        subId = subId,
                        requireDeliveryReport = settings.deliveryReports,
                        messageId = messageId
                    )
                    if (shouldSendChunksWithDelay) {
                        delay(5000.milliseconds)
                    }
                    numPartsSent += 1
                    if (numPartsSent == numTotalParts) {
                       clearProgressUI(uiState)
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
        val standardizedPhoneNumber = standardizedPhoneNumberUtils.standardizeIntoE164(address)

        var subId = context.getHandshakeSubId(standardizedPhoneNumber)
        if(subId == -1) {
            subId = Settings.DEFAULT_SUBSCRIPTION_ID
        }

        loggingUtils.log("Our outgoing handshake SMS: $encodedHandshakeMessage")

        messagingUtils.sendSmsMessage(
            text = encodedHandshakeMessage,
            addresses = setOf(standardizedPhoneNumber),
            subId = subId,
            requireDeliveryReport = false
        )
    }

    private suspend fun showLargeShoutProgressMessage(numSegments: Int, threadId: ThreadId, phoneNumber: String) {
        //
        // Refresh
        val session = sessionsDb.getShoutSessionWithPhoneNumber(phoneNumber) ?: throw Error("Could not get session needed for inserting message")

        insertNewShoutForSentChatMessage(
            "Sending image in $numSegments SMS text messages.",
            phoneNumber, session, null
        )

    }


}
