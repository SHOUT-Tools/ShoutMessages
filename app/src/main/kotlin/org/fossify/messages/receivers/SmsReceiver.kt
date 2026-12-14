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
import org.fossify.messages.models.Message
import tools.shout.mobile.models.ThreadId
import tools.shout.mobile.debugging.LoggingUtils
import tools.shout.mobile.models.IncomingMessage
import tools.shout.mobile.services.content.handlers.IncomingHandshakeMessagesUtils
import tools.shout.mobile.utils.codec.TransportDecodingUtils
import tools.shout.mobile.utils.codec.seemsLikeResendRequest
import tools.shout.mobile.utils.codec.seemsLikeShoutHandshake
import tools.shout.mobile.utils.codec.seemsLikeShoutMessage
import tools.shout.mobile.utils.retry.ResendUtils

class SmsReceiver : BroadcastReceiver() {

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
                        handleMessage(context, address, subject, body, date, read, threadId, type, subscriptionId, status)
                    }
                }
            } else {
                handleMessage(context, address, subject, body, date, read, threadId, type, subscriptionId, status)
            }
        }
    }

    private fun handleMessage(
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
        val bitmap = context.getNotificationBitmap(photoUri)

        Handler(Looper.getMainLooper()).post {
            if (!context.isNumberBlocked(address)) {
                val privateCursor = context.getMyContactsCursor(favoritesOnly = false, withPhoneNumbersOnly = true)
                ensureBackgroundThread {


                    // INSERT NEW ROUTINE FOR CLASSIFYING SHOUT MESSAGES

                    // TODO: Where to form the Message object? Can we attempt to do so earlier, here?

//                    if (message.seemsLikeResendRequest(context)) {
//                        handleRequestForResend(message, phoneNumberString)
//                        return
//                    }
//
//                    if (message.seemsLikeShoutHandshake(context)) {
//                        handleShoutHandshake(message, phoneNumberString, senderName)
//                        refreshMessages()
//                        return
//                    }


                    // TODO: If it's a handshake, handle as handshake.
                    // TODO: If it's a resend request, handle as resend request (with new anti-throttling)
                    // TODO: If it's an encrypted chat message, handle as a chat message.
                    // TODO: Logic to be like, "OTHERWISE......"
                    
                    val newIncomingMessage = IncomingMessage(
                        body = TODO(),
                        type = TODO(),
                        status = TODO(),
                        participants = TODO(),
                        date = TODO(),
                        read = TODO(),
                        threadId = TODO(),
                        attachment = TODO(),
                        senderPhoneNumber = TODO(),
                        senderName = TODO(),
                        senderPhotoUri = TODO(),
                        subscriptionId = TODO(),
                        isScheduled = TODO()
                    )
                    

                    // incomingMessage.insert()


                    val conversation = context.getConversations(threadId).firstOrNull() ?: return@ensureBackgroundThread
                    try {
                        context.insertOrUpdateConversation(conversation)
                    } catch (ignored: Exception) {
                    }

                    try {
                        context.updateUnreadCountBadge(context.conversationsDB.getUnreadConversations())
                    } catch (ignored: Exception) {
                    }

                    val senderName = context.getNameFromAddress(address, privateCursor)
                    val phoneNumber = PhoneNumber(address, 0, "", address)
                    val participant = SimpleContact(0, 0, senderName, photoUri, arrayListOf(phoneNumber), ArrayList(), ArrayList())
                    val participants = arrayListOf(participant)
                    val messageDate = (date / 1000).toInt()

                    val message =
                        Message(
                            newMessageId,
                            body,
                            type,
                            status,
                            participants,
                            messageDate,
                            false,
                            threadId,
                            false,
                            null,
                            address,
                            senderName,
                            photoUri,
                            subscriptionId
                        )
                    context.messagesDb.insertOrUpdate(message)

                    if (context.config.isArchiveAvailable) {
                        context.updateConversationArchivedStatus(threadId, false)
                    }

                    val phoneNumberString = phoneNumber.value


                    if (!message.seemsLikeShoutMessage()) {
                        context.showReceivedMessageNotification(newMessageId, address, body, threadId, bitmap)
                    }
                    else {
                        handleShoutMessage(message, phoneNumberString)
                    }

                    refreshMessages()
                }
            }
        }
    }

    val coroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private fun handleRequestForResend(message: Message, phoneNumber: String) {
        coroutineScope.launch {
            resendUtils.handleRequestForResend(message.body, phoneNumber)
        }
    }

    private fun handleShoutMessage(message: Message, phoneNumber: String) {

        coroutineScope.launch {
            transportDecodingUtils.handleShoutSMS(message, phoneNumber)
        }

    }

    private fun handleShoutHandshake(message: Message, phoneNumber: String, senderName: String) {

        coroutineScope.launch {
            incomingHandshakeMessagesUtils.handleHandshakeSMS(message, phoneNumber, senderName)
        }

    }

}
