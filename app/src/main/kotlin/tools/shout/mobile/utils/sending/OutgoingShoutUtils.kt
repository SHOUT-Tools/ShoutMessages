package tools.shout.mobile.services.sending

import android.content.Context
import com.klinker.android.send_message.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.fossify.messages.activities.shout.ThreadActivityViewModel
import org.fossify.messages.extensions.chatMessageUtils
import org.fossify.messages.extensions.getHandshakeSubId
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.transportEncodingUtils
import org.fossify.messages.extensions.messagingUtils
import org.fossify.messages.messaging.getSendMessageSettings
import org.fossify.messages.messaging.sendMessageCompat
import org.fossify.messages.models.Attachment
import tools.shout.mobile.models.Shout
import tools.shout.mobile.models.ThreadId
import org.fossify.messages.extensions.phoneNumberUtils
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.extensions.toArrayList
import org.fossify.messages.models.MessageAttachment
import tools.shout.mobile.models.ShoutSession
import tools.shout.mobile.utils.codec.Ciphertext
import tools.shout.mobile.utils.content.handlers.ShoutSMSCategory
import kotlin.math.log
import kotlin.time.Duration.Companion.seconds


/**
 * These functions add Shoutified encrypted text and data and control messages to the default sending functions in Messaging.
 *
 */


class OutgoingShoutUtils(val context: Context) {
    val transportEncodingUtils by lazy { context.transportEncodingUtils }
    val messagingUtils by lazy { context.messagingUtils }
    val chatMessageUtils by lazy { context.chatMessageUtils }
    val sessionsDb by lazy { context.sessionsDb }
    val standardizedPhoneNumberUtils by lazy { context.phoneNumberUtils }
    val settings by lazy { context.getSendMessageSettings() }
    val loggingUtils = context.loggingUtils

    suspend fun sendMessageNormallyOrViaShout(
        text: String,
        addresses: Set<String>,
        subscriptionId: Int,
        attachments: List<Attachment>,
        messageId: Long? = null,
        isShout: Boolean,
        viewModelForProgressBars: ThreadActivityViewModel
    ) {

        if (isShout) {
            sendChatMessageAsShout(
                text,
                addresses,
                subscriptionId,
                attachments,
                messageId,
                ShoutSMSCategory.CONTENT_COMPRESSED,
                viewModelForProgressBars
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
        viewModel: ThreadActivityViewModel
    ) {
        val phoneNumber = addresses.first()
        val session = sessionsDb.getShoutSessionWithPhoneNumber(phoneNumber)
            ?: throw Error("Could not get session for outgoing shout message with phone number ${phoneNumber}.")

        require(session.id != null) { "Session was missing the ID we needed for sending an encrypted message" }

        if (text.isNotEmpty()) {
            val outgoingMessageSequence = transportEncodingUtils.encodeAndEncryptText(
                text,
                shoutSmsCategory,
                phoneNumber,
            )

            for (smsText in outgoingMessageSequence.sendableTexts) {
                messagingUtils.sendSmsMessage(
                    text = smsText,
                    addresses = setOf(phoneNumber),
                    subId = settings.subscriptionId,
                    requireDeliveryReport = settings.deliveryReports,
                    messageId = messageId
                )
            }
        }

        if (attachments.isNotEmpty()) {
            queueAttachmentsForSMSChunking(
                text,
                phoneNumber, subId, attachments, messageId, viewModel
            )
        }

        if (text.isNotEmpty()) {
            insertNewShoutForSentChatMessage(
                text = text,
                standardizedPhoneNumber = phoneNumber,
                session = session,
                attachments = null
            )
        }

        return

    }


    suspend fun insertNewShoutForSentChatMessage(text: String, standardizedPhoneNumber: String, session: ShoutSession, attachments: List<Attachment>? = null) {

        val messageAttachment = if (attachments.isNullOrEmpty()) {
            null
        } else {
            MessageAttachment(0, "image", attachments.toArrayList())
        }

        require(session.id != null) { "Needed session ID " }

        val newShout = Shout.createNewShout(
            plaintext = text,
            phoneNumber = standardizedPhoneNumber,
            sessionId = session.id,
            isIncoming = false,
            photoUri = null,
            attachment = messageAttachment,
            subId = getSubId(standardizedPhoneNumber),
            context = context
        )
        chatMessageUtils.updateDbWithNewShout(newShout) // So that the snippet updates too
    }

    suspend fun queueAttachmentsForSMSChunking(
        text: String,
        phoneNumber: String,
        subId: Int,
        attachments: List<Attachment>,
        messageId: Long? = null,
        viewModel: ThreadActivityViewModel
    ) {

        try {
            val attachment = attachments[0]
            val uri = attachment.getUri()
            context.contentResolver.openInputStream(uri)?.use {
                val bytes = it.readBytes()
                val sequence = transportEncodingUtils.encodeAndEncryptData(bytes, ShoutSMSCategory.DATA, phoneNumber, true)

                loggingUtils.log("Queuing up ${sequence.sendableTexts.count()} total texts to send for this image")
                val fireAndForgetScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

                var numSent = 0

                fireAndForgetScope.launch(Dispatchers.IO) {
                    viewModel.outgoingProgressBarState.value = ThreadActivityViewModel.OutgoingBarState(
                        sequence.id,
                        0, sequence.total
                    )

                    sequence.sendableTexts.forEach { text ->
                        messagingUtils.sendSmsMessage(
                            text = text,
                            addresses = setOf(phoneNumber),
                            subId = settings.subscriptionId,
                            requireDeliveryReport = settings.deliveryReports,
                            messageId = messageId
                        )
                        numSent += 1

                        loggingUtils.log("Sent $numSent of ${sequence.total} texts")

                        if (numSent >=  sequence.total) {
                            viewModel.outgoingProgressBarState.value = null
                        }
                        else {
                            viewModel.outgoingProgressBarState.value = ThreadActivityViewModel.OutgoingBarState(
                                sequence.id, numSent, sequence.total
                            )
                        }

                        delay(5.seconds)
                    }


                }


            }
        } catch (e: Exception) {
            throw e
        }
    }


    fun sendHandshakeMessage(encodedHandshakeMessage: Ciphertext, address: String) {
        val standardizedPhoneNumber = standardizedPhoneNumberUtils.standardizeIntoE164(address)

        var subId = context.getHandshakeSubId(standardizedPhoneNumber)
        if (subId == -1) {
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

    private fun getSubId(phone: String): Int {
        return context.getHandshakeSubId(phone)
    }

}
