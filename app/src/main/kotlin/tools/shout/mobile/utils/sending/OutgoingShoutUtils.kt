package tools.shout.mobile.utils.sending

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Telephony
import com.klinker.android.send_message.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.fossify.messages.extensions.chatMessageUtils
import org.fossify.messages.extensions.getHandshakeSubId
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.transportEncodingUtils
import org.fossify.messages.extensions.messagingUtils
import org.fossify.messages.extensions.outgoingShoutSendingJobsDb
import org.fossify.messages.messaging.SmsException
import org.fossify.messages.messaging.getSendMessageSettings
import org.fossify.messages.messaging.sendMessageCompat
import org.fossify.messages.models.Attachment
import tools.shout.mobile.models.Shout
import org.fossify.messages.extensions.phoneNumberUtils
import org.fossify.messages.extensions.ratchetsDb
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.extensions.shoutAttachmentsDb
import org.fossify.messages.extensions.toArrayList
import org.fossify.messages.models.MessageAttachment
import tools.shout.mobile.models.SecureAttachment
import tools.shout.mobile.models.ShoutSendingJob
import tools.shout.mobile.models.Session
import tools.shout.mobile.utils.codec.Ciphertext
import tools.shout.mobile.utils.content.handlers.ShoutSMSCategory
import tools.shout.mobile.utils.misc.Timestamp
import kotlin.time.Duration.Companion.seconds


/**
 * These functions add Shout encrypted text and data and control messages to the default sending functions in Messaging.
 *
 */

typealias ShoutAttachmentId = Long

enum class HandshakeSendResult {
    SENT,
    PERMISSIONS_REQUIRED,
    FAILED
}

val SIMULATE_DROPPED_SEGMENTS = false

class OutgoingShoutUtils(val context: Context) {


    companion object {
        var jobSendingSegments: Job? = null
    }

    val transportEncodingUtils by lazy { context.transportEncodingUtils }
    val messagingUtils by lazy { context.messagingUtils }
    val chatMessageUtils by lazy { context.chatMessageUtils }
    val sessionsDb by lazy { context.sessionsDb }
    val standardizedPhoneNumberUtils by lazy { context.phoneNumberUtils }
    val shoutAttachmentsDb by lazy { context.shoutAttachmentsDb }
    val shoutSendingJobsDb by lazy { context.outgoingShoutSendingJobsDb }

    val settings by lazy { context.getSendMessageSettings() }
    val loggingUtils = context.loggingUtils
    val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())


    suspend fun sendMessageNormallyOrSecurely(
        text: String,
        addresses: Set<String>,
        subscriptionId: Int,
        attachments: List<Attachment>,
        messageId: Long? = null,
        isSecure: Boolean
    ) {

        if (isSecure) {
            sendSecureChatMessage(
                text,
                addresses,
                subscriptionId,
                attachments,
                messageId,
                ShoutSMSCategory.CONTENT_COMPRESSED,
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

    private suspend fun sendSecureChatMessage(
        text: String,
        addresses: Set<String>,
        subId: Int,
        attachments: List<Attachment>,
        messageId: Long? = null,
        shoutSmsCategory: ShoutSMSCategory
    ) {
        try {
            val phoneNumber = addresses.first()
            val session = sessionsDb.getSessionWithPhoneNumber(phoneNumber)
                ?: throw Error("Could not get session for outgoing shout message with phone number ${phoneNumber}.")

            require(session.id != null) { "Session was missing the ID we needed for sending an encrypted message" }

            val ratchetState = context.ratchetsDb.fetch(session.phoneNumber)
            require(ratchetState != null) { "Tried to send message but encryption system was not set up"}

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
                    phoneNumber, attachments, messageId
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
        catch(e: Exception) {
            loggingUtils.secureLog(e.message ?: "Something went wrong in OutgoingShoutUtils.")
        }
    }

    suspend fun insertNewShoutForSentChatMessage(text: String, standardizedPhoneNumber: String, session: Session, attachments: List<Attachment>? = null) {

        val messageAttachment = if (attachments.isNullOrEmpty()) {
            null
        } else {
            MessageAttachment(0, "image", attachments.toArrayList())
        }

        require(session.id != null) { "Needed session ID " }

        val newShout = Shout.createNewShout(
            plaintext = text,
            phoneNumber = standardizedPhoneNumber,
            senderName = session.senderName,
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
        attachments: List<Attachment>,
        messageId: Long? = null
    ) {

        try {
            val attachment = attachments[0]
            val uri = attachment.getUri()
            attachment.id = saveAttachmentToDB(attachment)

            context.contentResolver.openInputStream(uri)?.use {
                val bytes = it.readBytes()
                val sequence = transportEncodingUtils.encodeAndEncryptData(bytes, ShoutSMSCategory.DATA, phoneNumber, true)

                var numPartsSent = 0

                jobSendingSegments = scope.launch(Dispatchers.IO) {

//                    // TODO: Move to a viewModel poll and instead just update DB state from here
//                    viewModel.outgoingProgressBarState.value = ThreadActivityViewModel.OutgoingBarState(
//                        sequence.id,
//                        0, sequence.total,
//                    )

                    val newSendingJob = ShoutSendingJob(
                        id = 0,
                        phoneNumber = phoneNumber,
                        total = sequence.total
                    )
                    val sendingJobId = shoutSendingJobsDb.insertOrUpdate(newSendingJob)
                    require(sendingJobId != null) { "Could not get ID for sending job" }

                    sequence.sendableTexts.forEachIndexed { index, smsText ->
                        val segmentIndex = index + 1
                        val simulateDroppedMessage = SIMULATE_DROPPED_SEGMENTS && (Math.random() < 0.10)

                        if (!simulateDroppedMessage) {
                            messagingUtils.sendSmsMessage(
                                text = smsText,
                                addresses = setOf(phoneNumber),
                                subId = settings.subscriptionId,
                                requireDeliveryReport = settings.deliveryReports,
                                messageId = messageId
                            )
                            loggingUtils.secureLog("Sent attachment segment $segmentIndex of ${sequence.total} to $phoneNumber")
                        } else {
                            loggingUtils.secureLog("Simulated dropping attachment segment $segmentIndex of ${sequence.total} to $phoneNumber")
                        }
                        numPartsSent += 1

                        shoutSendingJobsDb.updateProgress(sendingJobId, numPartsSent)

                        val isComplete = (numPartsSent >= sequence.total)

                        if (isComplete) {
                            val session = sessionsDb.getSessionWithPhoneNumber(phoneNumber) ?: throw Exception("Could not retrieve session")
                            insertNewShoutForSentChatMessage("Image", phoneNumber, session, attachments)
                            shoutSendingJobsDb.delete(sendingJobId)
                            loggingUtils.secureLog("Completed sending all ${sequence.total} segments for attachment to $phoneNumber")
                        }

                        delay(5.seconds)
                    }
                }


            }
        } catch (e: Exception) {
            loggingUtils.secureLog("Error in queueAttachmentsForSMSChunking: ${e.message}")
            throw e
        }
    }

    private fun saveAttachmentToDB(attachment: Attachment): ShoutAttachmentId? {
        try {
            context.contentResolver.openInputStream(attachment.getUri())?.use { inputStream ->
                val imageBytes = inputStream.readBytes()
                val newSecureAttachment = SecureAttachment(
                    id = 0,
                    filename = attachment.filename,
                    mimetype = attachment.mimetype,
                    bytes = imageBytes,
                    date = Timestamp.inMs()
                )
                return shoutAttachmentsDb.insertOrUpdate(newSecureAttachment)
            }
        }
        catch(e: Exception) {
            e.printStackTrace()
            return null
        }
        return null
    }


    fun hasSmsSendingAccess(): Boolean {
        val hasDefaultSmsRole = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_SMS) == true
        } else {
            Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
        }
        val hasSmsPermissions =
            context.checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED &&
                context.checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED

        return hasDefaultSmsRole && hasSmsPermissions
    }

    fun sendHandshakeMessage(encodedHandshakeMessage: Ciphertext, address: String): HandshakeSendResult {
        if (!hasSmsSendingAccess()) {
            return HandshakeSendResult.PERMISSIONS_REQUIRED
        }

        val standardizedPhoneNumber = standardizedPhoneNumberUtils.standardizeIntoE164(address)

        var subId = context.getHandshakeSubId(standardizedPhoneNumber)
        if (subId == -1) {
            subId = Settings.DEFAULT_SUBSCRIPTION_ID
        }

        try {
            messagingUtils.sendSmsMessage(
                text = encodedHandshakeMessage,
                addresses = setOf(standardizedPhoneNumber),
                subId = subId,
                requireDeliveryReport = false
            )
        } catch (exception: Exception) {
            if (exception.hasSecurityExceptionCause()) {
                return HandshakeSendResult.PERMISSIONS_REQUIRED
            }
            if (exception is SmsException) {
                return HandshakeSendResult.FAILED
            }
            throw exception
        }
        return HandshakeSendResult.SENT
    }

    private fun Throwable.hasSecurityExceptionCause(): Boolean {
        var cause: Throwable? = this
        while (cause != null) {
            if (cause is SecurityException) {
                return true
            }
            cause = cause.cause
        }
        return false
    }


    private fun getSubId(phone: String): Int {
        return context.getHandshakeSubId(phone)
    }

    fun cancelMultipartSendingTask(id: Long) {
        jobSendingSegments?.cancel()

        scope.launch(Dispatchers.IO) {
            shoutSendingJobsDb.cancel(id)
        }


    }

}
