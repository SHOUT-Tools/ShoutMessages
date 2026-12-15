package org.fossify.messages.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.fossify.commons.extensions.baseConfig
import org.fossify.commons.extensions.getMyContactsCursor
import org.fossify.commons.extensions.isNumberBlocked
import org.fossify.commons.helpers.SimpleContactsHelper
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.commons.models.PhoneNumber
import org.fossify.commons.models.SimpleContact
import org.fossify.messages.extensions.*
import org.fossify.messages.helpers.ReceiverUtils.isMessageFilteredOut
import org.fossify.messages.helpers.refreshMessages
import tools.shout.mobile.models.ThreadId
import tools.shout.mobile.debugging.LoggingUtils
import tools.shout.mobile.models.IncomingMessage
import tools.shout.mobile.utils.content.handlers.IncomingHandshakeMessagesUtils
import tools.shout.mobile.utils.codec.TransportDecodingUtils
import tools.shout.mobile.models.seemsLikeSecureMessage
import tools.shout.mobile.models.seemsLikeResendRequest
import tools.shout.mobile.models.seemsLikeHandshake
import tools.shout.mobile.utils.retry.ResendUtils

class SmsReceiver : BroadcastReceiver() {

    enum class SmsType {
        DEFAULT_SMS,
        HANDSHAKE,
        SECURE_CHAT,
        RESEND_REQUEST
    }

    private lateinit var transportDecodingUtils: TransportDecodingUtils
    private lateinit var incomingHandshakeMessagesUtils: IncomingHandshakeMessagesUtils
    private lateinit var resendUtils: ResendUtils
    private var loggingUtils: LoggingUtils? = null


    override fun onReceive(context: Context, intent: Intent) {
        this.transportDecodingUtils = context.transportDecodingUtils
        this.incomingHandshakeMessagesUtils = context.incomingHandshakeMessagesUtils
        this.loggingUtils = context.loggingUtils
        this.resendUtils = context.resendUtils

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        var address = ""
        var body = ""
        var subject = ""
        var date = 0L
        var threadId = 0L
        var status = Telephony.Sms.STATUS_NONE
        val type = Telephony.Sms.MESSAGE_TYPE_INBOX
        val read = 0
        val subscriptionId = intent.getIntExtra("subscription", -1)

        val privateCursor = context.getMyContactsCursor(false, true)
        ensureBackgroundThread {
            messages.forEach {
                address = it.originatingAddress ?: ""
                subject = it.pseudoSubject
                status = it.status
                body += it.messageBody
                date = System.currentTimeMillis()
                threadId = context.getThreadId(address)
            }

            if (context.baseConfig.blockUnknownNumbers) {
                val simpleContactsHelper = SimpleContactsHelper(context)
                simpleContactsHelper.exists(address, privateCursor) { exists ->
                    if (exists) {
                        categorizeAndHandleMessage(context, address, subject, body, date, read, threadId, type, subscriptionId, status)
                    }
                }
            } else {
                categorizeAndHandleMessage(context, address, subject, body, date, read, threadId, type, subscriptionId, status)
            }
        }
    }

    private fun categorizeAndHandleMessage(
        context: Context,
        address: String,
        subject: String,
        body: String,
        date: Long,
        read: Int,
        threadId: ThreadId,
        type: Int,
        subscriptionId: Int,
        status: Int
    ) {
        loggingUtils?.secureLog("Received SMS from $address")
        if (isMessageFilteredOut(context, body)) {
            return
        }
        val photoUri = SimpleContactsHelper(context).getPhotoUriFromPhoneNumber(address)

        Handler(Looper.getMainLooper()).post {
            if (!context.isNumberBlocked(address)) {
                val privateCursor = context.getMyContactsCursor(favoritesOnly = false, withPhoneNumbersOnly = true)
                ensureBackgroundThread {

                    val senderName = context.getNameFromAddress(address, privateCursor)
                    val phoneNumber = PhoneNumber(address, 0, "", address)

                    val participant = SimpleContact(0, 0, senderName, photoUri, arrayListOf(phoneNumber), ArrayList(), ArrayList())
                    val participants = arrayListOf(participant)
                    val messageDate = (date / 1000).toInt()

                    val newIncomingMessage = IncomingMessage(
                        body = body,
                        type = type,
                        status = status,
                        participants = participants,
                        date = messageDate,
                        threadId = threadId,
                        attachment = null,
                        senderPhoneNumber = phoneNumber.value,
                        senderName = senderName,
                        senderPhotoUri = photoUri,
                        subscriptionId = subscriptionId,
                    )

                    var smsType: SmsType? = null

                    if (newIncomingMessage.seemsLikeResendRequest(context)) {
                        smsType = SmsType.RESEND_REQUEST
                    }

                    if (newIncomingMessage.seemsLikeSecureMessage()) {
                        smsType = SmsType.SECURE_CHAT
                    }

                    if (newIncomingMessage.seemsLikeHandshake(context)) {
                        smsType = SmsType.HANDSHAKE
                    }

                    if (smsType == null) {
                        smsType = SmsType.DEFAULT_SMS
                    }

                    when (smsType) {
                        SmsType.DEFAULT_SMS -> handleDefaultSMSChatMessage(newIncomingMessage, context)
                        SmsType.HANDSHAKE -> handleShoutHandshake(newIncomingMessage)
                        SmsType.SECURE_CHAT -> handleSecureChatMessage(newIncomingMessage)
                        SmsType.RESEND_REQUEST -> handleRequestForResend(newIncomingMessage)
                    }
                }
            }
        }
    }

    val coroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private fun handleDefaultSMSChatMessage(incomingMessage: IncomingMessage, context: Context) {
        val newMessage = incomingMessage.insertInAndroidMessages(context)
        context.messagesDb.insertOrUpdate(newMessage)

        if (context.config.isArchiveAvailable) {
            context.updateConversationArchivedStatus(newMessage.threadId, false)
        }

        val notificationBitmap = context.getNotificationBitmap(photoUri)
        context.showReceivedMessageNotification(newMessage.id, newMessage.senderPhoneNumber, newMessage.body, newMessage.threadId, notificationBitmap)
        refreshMessages()

        val conversation = context.getConversations(newMessage.threadId).firstOrNull() ?: return
        try {
            context.insertOrUpdateConversation(conversation)
        } catch (ignored: Exception) {
        }

        try {
            context.updateUnreadCountBadge(context.conversationsDB.getUnreadConversations())
        } catch (ignored: Exception) {
        }
    }

    private fun handleRequestForResend(message: IncomingMessage) {
        coroutineScope.launch {
            resendUtils.handleRequestForResend(message.body, message.senderPhoneNumber)
        }
    }

    private fun handleSecureChatMessage(message: IncomingMessage) {
        coroutineScope.launch {
            transportDecodingUtils.handleShoutSMS(message)
        }

    }

    private fun handleShoutHandshake(message: IncomingMessage) {
        coroutineScope.launch {
            incomingHandshakeMessagesUtils.handleHandshakeSMS(message)
        }
    }

}
