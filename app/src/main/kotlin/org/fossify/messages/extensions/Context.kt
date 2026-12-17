package org.fossify.messages.extensions

import android.Manifest
import tools.shout.mobile.utils.encryption.KeyAgreementUtils
import tools.shout.mobile.utils.emoji.EmojiUtils
import android.annotation.SuppressLint
import android.app.Application
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.database.sqlite.SQLiteException
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Debug
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract.PhoneLookup
import android.provider.OpenableColumns
import android.provider.Telephony.Mms
import android.provider.Telephony.MmsSms
import android.provider.Telephony.Sms
import android.provider.Telephony.Threads
import android.provider.Telephony.ThreadsColumns
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import android.text.TextUtils
import androidx.core.app.ActivityCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.request.RequestOptions
import com.google.android.mms.pdu_alt.PduHeaders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import me.leolin.shortcutbadger.ShortcutBadger
import org.fossify.commons.extensions.areDigitsOnly
import org.fossify.commons.extensions.getBlockedNumbers
import org.fossify.commons.extensions.getIntValue
import org.fossify.commons.extensions.getLongValue
import org.fossify.commons.extensions.getMyContactsCursor
import org.fossify.commons.extensions.getStringValue
import org.fossify.commons.extensions.hasPermission
import org.fossify.commons.extensions.isNumberBlocked
import org.fossify.commons.extensions.normalizeString
import org.fossify.commons.extensions.notificationManager
import org.fossify.commons.extensions.queryCursor
import org.fossify.commons.extensions.showErrorToast
import org.fossify.commons.extensions.toast
import org.fossify.commons.extensions.trimToComparableNumber
import org.fossify.commons.helpers.DAY_SECONDS
import org.fossify.commons.helpers.MONTH_SECONDS
import org.fossify.commons.helpers.MyContactsContentProvider
import org.fossify.commons.helpers.PERMISSION_READ_CONTACTS
import org.fossify.commons.helpers.SimpleContactsHelper
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.commons.helpers.isQPlus
import org.fossify.commons.models.PhoneNumber
import org.fossify.commons.models.SimpleContact
import org.fossify.messages.R
import org.fossify.messages.databases.MessagesDatabase
import org.fossify.messages.helpers.AttachmentUtils.parseAttachmentNames
import org.fossify.messages.helpers.Config
import org.fossify.messages.helpers.FILE_SIZE_NONE
import org.fossify.messages.helpers.MAX_MESSAGE_LENGTH
import org.fossify.messages.helpers.MESSAGES_LIMIT
import org.fossify.messages.helpers.NotificationHelper
import org.fossify.messages.helpers.ShortcutHelper
import org.fossify.messages.helpers.VIEWED_STANDARD_THREAD_IDS
import org.fossify.messages.helpers.generateRandomId
import org.fossify.messages.interfaces.AttachmentsDao
import org.fossify.messages.interfaces.ConversationsDao
import org.fossify.messages.interfaces.DraftsDao
import org.fossify.messages.interfaces.EmojiDao
import org.fossify.messages.interfaces.MessageAttachmentsDao
import org.fossify.messages.interfaces.MessagesDao
import org.fossify.messages.interfaces.ShoutAttachmentsDao
import org.fossify.messages.interfaces.SecureBuffersDao
import org.fossify.messages.interfaces.ShoutLogsDao
import org.fossify.messages.messaging.MessagingUtils
import org.fossify.messages.messaging.MessagingUtils.Companion.ADDRESS_SEPARATOR
import tools.shout.mobile.utils.codec.TransportDecodingUtils
import org.fossify.messages.messaging.SmsSender
import org.fossify.messages.models.Attachment
import org.fossify.messages.models.Conversation
import org.fossify.messages.models.Draft
import org.fossify.messages.models.Message
import org.fossify.messages.models.MessageAttachment
import org.fossify.messages.models.NamePhoto
import org.fossify.messages.models.RecycleBinMessage
import org.xmlpull.v1.XmlPullParserException
import java.io.FileNotFoundException
import org.fossify.messages.interfaces.ShoutsDao
import org.fossify.messages.interfaces.SessionsDao
import org.fossify.messages.interfaces.SecureMessageSegmentsDao
import org.fossify.messages.interfaces.ShoutSendingJobsDao
import tools.shout.mobile.debugging.LoggingUtils
import tools.shout.mobile.handshake.SecureKeystore
import tools.shout.mobile.models.ThreadId
import tools.shout.mobile.ratchets.RatchetsStatesDao
import tools.shout.mobile.services.content.handlers.ChatMessageUtils
import tools.shout.mobile.services.content.handlers.IncomingHandshakeMessagesUtils
import tools.shout.mobile.utils.encryption.SecureStorageUtils
import tools.shout.mobile.utils.sending.OutgoingShoutUtils
import tools.shout.mobile.utils.session.SessionUtils
import tools.shout.mobile.utils.codec.ReassemblyUtils
import tools.shout.mobile.utils.codec.TransportEncodingUtils
import tools.shout.mobile.utils.content.handlers.DecryptedMessageUtils
import tools.shout.mobile.utils.encryption.EncryptionUtils
import tools.shout.mobile.utils.encryption.KeyHelpers
import tools.shout.mobile.utils.content.handlers.DataMessageUtils
import tools.shout.mobile.utils.content.handlers.ErrorMessageUtils
import tools.shout.mobile.utils.content.handlers.OutgoingHandshakeUtils
import tools.shout.mobile.utils.encryption.KeyDerivationUtils
import tools.shout.mobile.utils.events.EventUtils
import tools.shout.mobile.utils.images.ImageUtils
import tools.shout.mobile.utils.notifications.NotificationUtils
import tools.shout.mobile.utils.phone.StandardizedPhoneNumberUtils
import tools.shout.mobile.utils.retry.MissingSegmentsUtils
import tools.shout.mobile.utils.retry.ResendUtils
import tools.shout.mobile.utils.sending.OutgoingSendQueueUtils
import tools.shout.mobile.models.seemsLikeHandshake
import tools.shout.mobile.models.seemsLikeResendRequest
import tools.shout.mobile.models.seemsLikeSecureMessage
import kotlin.math.abs

val coroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

val Context.config: Config
    get() = Config.newInstance(applicationContext)

fun Context.getMessagesDB() = MessagesDatabase.getInstance(this)

val Context.conversationsDB: ConversationsDao
    get() = getMessagesDB().ConversationsDao()

val Context.emojiDB: EmojiDao
    get() = getMessagesDB().EmojiDao()

val Context.sessionsDb: SessionsDao
    get() = getMessagesDB().SessionsDao()

val Context.buffersDb: SecureBuffersDao
    get() = getMessagesDB().SecureBuffersDao()

val Context.sessionUtils: SessionUtils
    get() = SessionUtils(this)

val Context.attachmentsDB: AttachmentsDao
    get() = getMessagesDB().AttachmentsDao()

val Context.messageAttachmentsDB: MessageAttachmentsDao
    get() = getMessagesDB().MessageAttachmentsDao()

val Context.messagesDb: MessagesDao
    get() = getMessagesDB().MessagesDao()

val Context.shoutsDb: ShoutsDao
    get() = getMessagesDB().ShoutsDao()

val Context.ratchetsDb: RatchetsStatesDao
    get() = getMessagesDB().RatchetsStatesDao()

val Context.shoutMessageSegmentsDb: SecureMessageSegmentsDao
    get() = getMessagesDB().SecureMessageSegmentsDao()

val Context.shoutBuffersDb: SecureBuffersDao
    get() = getMessagesDB().SecureBuffersDao()

val Context.shoutAttachmentsDb: ShoutAttachmentsDao
    get() = getMessagesDB().ShoutAttachmentsDao()

val Context.draftsDB: DraftsDao
    get() = getMessagesDB().DraftsDao()

val Context.outgoingShoutSendingJobsDb: ShoutSendingJobsDao
    get() = getMessagesDB().ShoutSendingJobsDao()

val Context.shoutLogsDb: ShoutLogsDao
    get() = getMessagesDB().ShoutLogsDao()

val Context.notificationHelper
    get() = NotificationHelper(this)

val Context.messagingUtils
    get() = MessagingUtils(this)

val Context.notificationUtils
    get() = NotificationUtils(this)

//val Context.typeConverterUtils
//    get() = DataProtectionUtils(this)

val Context.transportDecodingUtils
    get() = TransportDecodingUtils(this)

val Context.transportEncodingUtils
    get() = TransportEncodingUtils(this)

val Context.chatMessageUtils
    get() = ChatMessageUtils(this)

val Context.dataMessageUtils
    get() = DataMessageUtils(this)
//
//val Context.dataProtectionUtils
//    get() = DataProtectionUtils(this)

val Context.eventUtils
    get() = EventUtils(this)

val Context.incomingHandshakeMessagesUtils
    get() = IncomingHandshakeMessagesUtils(this)

val Context.outgoingHandshakeUtils
    get() = OutgoingHandshakeUtils(this)

val Context.phoneNumberUtils
    get() = StandardizedPhoneNumberUtils(this)

val Context.errorMessageUtils
    get() = ErrorMessageUtils(this)

val Context.keyUtils
    get() = KeyHelpers(this)

val Context.decryptedMessageUtils
    get() = DecryptedMessageUtils(this)

val Context.loggingUtils
    get() = LoggingUtils(this)

val Context.missingSegmentsUtils
    get() = MissingSegmentsUtils(this)

val Context.resendUtils
    get() = ResendUtils(this)

val Context.outgoingSecureMessageUtils
    get() = OutgoingShoutUtils(this)


val Context.outgoingSmsQueueUtils
    get() = OutgoingSendQueueUtils(this)

val Context.keyAgreementUtils
    get() = KeyAgreementUtils(this)

val Context.keyDerivationUtils
    get() = KeyDerivationUtils(this)

val Context.emojiUtils
    get() = EmojiUtils(this)

val Context.encryptionUtils
    get() = EncryptionUtils(this)

val Context.reassemblyUtils
    get() = ReassemblyUtils(this)

val Context.smsSender
    get() = SmsSender.getInstance(applicationContext as Application)

val Context.securePrefs
    get() = SecureStorageUtils(this)

val Context.imageUtils
    get() = ImageUtils(this)

val Context.shortcutHelper get() = ShortcutHelper(this)

fun Context.getMessages(
    threadId: Long,
    getImageResolutions: Boolean,
    dateFrom: Int = -1,
    includeScheduledMessages: Boolean = true,
    limit: Int = MESSAGES_LIMIT,
): ArrayList<Message> {
    val uri = Sms.CONTENT_URI
    val projection = arrayOf(
        Sms._ID,
        Sms.BODY,
        Sms.TYPE,
        Sms.ADDRESS,
        Sms.DATE,
        Sms.READ,
        Sms.THREAD_ID,
        Sms.SUBSCRIPTION_ID,
        Sms.STATUS
    )

    val rangeQuery = if (dateFrom == -1) "" else "AND ${Sms.DATE} < ${dateFrom.toLong() * 1000}"
    val selection = "${Sms.THREAD_ID} = ? $rangeQuery"
    val selectionArgs = arrayOf(threadId.toString())
    val sortOrder = "${Sms.DATE} DESC LIMIT $limit"

    val blockStatus = HashMap<String, Boolean>()
    val blockedNumbers = getBlockedNumbers()
    var messages = ArrayList<Message>()
    queryCursor(uri, projection, selection, selectionArgs, sortOrder, showErrors = true) { cursor ->
        val senderNumber = cursor.getStringValue(Sms.ADDRESS) ?: return@queryCursor

        val isNumberBlocked = if (blockStatus.containsKey(senderNumber)) {
            blockStatus[senderNumber]!!
        } else {
            val isBlocked = isNumberBlocked(senderNumber, blockedNumbers)
            blockStatus[senderNumber] = isBlocked
            isBlocked
        }

        if (isNumberBlocked) {
            return@queryCursor
        }

        val id = cursor.getLongValue(Sms._ID)
        val body = cursor.getStringValue(Sms.BODY)
        if (body.seemsLikeResendRequest(this) ||
            body.seemsLikeHandshake(this) ||
            body.seemsLikeSecureMessage()
        ) {
            return@queryCursor
        }
        val type = cursor.getIntValue(Sms.TYPE)
        val namePhoto = getNameAndPhotoFromPhoneNumber(senderNumber)
        val senderName = namePhoto.name
        val photoUri = namePhoto.photoUri ?: ""
        val date = (cursor.getLongValue(Sms.DATE) / 1000).toInt()
        val read = cursor.getIntValue(Sms.READ) == 1
        val thread = cursor.getLongValue(Sms.THREAD_ID)
        val subscriptionId = cursor.getIntValue(Sms.SUBSCRIPTION_ID)
        val status = cursor.getIntValue(Sms.STATUS)

        val participants = senderNumber.split(ADDRESS_SEPARATOR).map { number ->
            val phoneNumber = PhoneNumber(number, 0, "", number)
            val participantPhoto = getNameAndPhotoFromPhoneNumber(number)
            SimpleContact(
                rawId = 0,
                contactId = 0,
                name = participantPhoto.name,
                photoUri = photoUri,
                phoneNumbers = arrayListOf(phoneNumber),
                birthdays = ArrayList(),
                anniversaries = ArrayList()
            )
        }
        val isMMS = false
        val message =
            Message(
                id = id,
                body = body,
                type = type,
                status = status,
                participants = ArrayList(participants),
                date = date,
                read = read,
                threadId = thread,
                isMMS = isMMS,
                attachment = null,
                senderPhoneNumber = senderNumber,
                senderName = senderName,
                senderPhotoUri = photoUri,
                subscriptionId = subscriptionId
            )
        messages.add(message)
    }

    messages.addAll(getMMS(threadId, getImageResolutions, sortOrder, dateFrom))

    if (includeScheduledMessages) {
        try {
            val scheduledMessages = messagesDb.getScheduledThreadMessages(threadId)
            messages.addAll(scheduledMessages)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    messages = messages
        .filter { it.participants.isNotEmpty() }
        .filterNot { it.isScheduled && it.millis() < System.currentTimeMillis() }
        .sortedWith(compareBy<Message> { it.date }.thenBy { it.id })
        .takeLast(limit)
        .toMutableList() as ArrayList<Message>

    return messages
}

// as soon as a message contains multiple recipients it counts as an MMS instead of SMS
fun Context.getMMS(
    threadId: Long? = null,
    getImageResolutions: Boolean = false,
    sortOrder: String? = null,
    dateFrom: Int = -1,
): ArrayList<Message> {
    val uri = Mms.CONTENT_URI
    val projection = arrayOf(
        Mms._ID,
        Mms.DATE,
        Mms.READ,
        Mms.MESSAGE_BOX,
        Mms.THREAD_ID,
        Mms.SUBSCRIPTION_ID,
        Mms.STATUS
    )

    var selection: String? = null
    var selectionArgs: Array<String>? = null

    if (threadId == null && dateFrom != -1) {
        // Should not multiply 1000 here, because date in mms's database is different from sms's.
        selection = "${Sms.DATE} < ${dateFrom.toLong()}"
    } else if (threadId != null && dateFrom == -1) {
        selection = "${Sms.THREAD_ID} = ?"
        selectionArgs = arrayOf(threadId.toString())
    } else if (threadId != null) {
        selection = "${Sms.THREAD_ID} = ? AND ${Sms.DATE} < ${dateFrom.toLong()}"
        selectionArgs = arrayOf(threadId.toString())
    }

    val messages = ArrayList<Message>()
    val contactsMap = HashMap<Int, SimpleContact>()
    val threadParticipants = HashMap<Long, ArrayList<SimpleContact>>()
    queryCursor(uri, projection, selection, selectionArgs, sortOrder, showErrors = true) { cursor ->
        val mmsId = cursor.getLongValue(Mms._ID)
        val type = cursor.getIntValue(Mms.MESSAGE_BOX)
        val date = cursor.getLongValue(Mms.DATE).toInt()
        val read = cursor.getIntValue(Mms.READ) == 1
        val threadId = cursor.getLongValue(Mms.THREAD_ID)
        val subscriptionId = cursor.getIntValue(Mms.SUBSCRIPTION_ID)
        val status = cursor.getIntValue(Mms.STATUS)
        val participants = if (threadParticipants.containsKey(threadId)) {
            threadParticipants[threadId]!!
        } else {
            val parts = getThreadParticipants(threadId, contactsMap)
            threadParticipants[threadId] = parts
            parts
        }

        val isMMS = true
        val attachment = getMmsAttachment(mmsId, getImageResolutions)
        val body = attachment.text
        var senderNumber = ""
        var senderName = ""
        var senderPhotoUri = ""

        if (type != Mms.MESSAGE_BOX_SENT && type != Mms.MESSAGE_BOX_FAILED) {
            senderNumber = getMMSSender(mmsId)
            val namePhoto = getNameAndPhotoFromPhoneNumber(senderNumber)
            senderName = namePhoto.name
            senderPhotoUri = namePhoto.photoUri ?: ""
        }

        val message =
            Message(
                id = mmsId,
                body = body,
                type = type,
                status = status,
                participants = participants,
                date = date,
                read = read,
                threadId = threadId,
                isMMS = isMMS,
                attachment = attachment,
                senderPhoneNumber = senderNumber,
                senderName = senderName,
                senderPhotoUri = senderPhotoUri,
                subscriptionId = subscriptionId
            )
        messages.add(message)

        participants.forEach {
            contactsMap[it.rawId] = it
        }
    }

    return messages
}

fun Context.getMMSSender(msgId: Long): String {
    val uri = "${Mms.CONTENT_URI}/$msgId/addr".toUri()
    val projection = arrayOf(
        Mms.Addr.ADDRESS
    )

    val selection = "${Mms.Addr.TYPE} = ?"
    val selectionArgs = arrayOf(PduHeaders.FROM.toString())

    try {
        val cursor = contentResolver.query(uri, projection, selection, selectionArgs, null)
        cursor?.use {
            if (it.moveToFirst()) {
                return it.getStringValue(Mms.Addr.ADDRESS)
            }
        }
    } catch (_: Exception) {
    }
    return ""
}

fun Context.getConversations(
    threadId: Long? = null,
    privateContacts: ArrayList<SimpleContact> = ArrayList(),
): ArrayList<Conversation> {
    val archiveAvailable = config.isArchiveAvailable

    val uri = "${Threads.CONTENT_URI}?simple=true".toUri()
    val projection = mutableListOf(
        Threads._ID,
        Threads.SNIPPET,
        Threads.DATE,
        Threads.READ,
        Threads.RECIPIENT_IDS,
    )

    if (archiveAvailable) {
        projection += Threads.ARCHIVED
    }

    var selection = "${Threads.MESSAGE_COUNT} > 0"
    var selectionArgs = arrayOf<String>()
    if (threadId != null) {
        selection += " AND ${Threads._ID} = ?"
        selectionArgs += threadId.toString()
    }

    val sortOrder = "${Threads.DATE} DESC"

    val conversations = ArrayList<Conversation>()
    val simpleContactHelper = SimpleContactsHelper(this)
    val blockedNumbers = getBlockedNumbers()
    val existingConversations = try {
        (conversationsDB.getNonArchived() + conversationsDB.getAllArchived())
            .filter { !it.isSecureInstance }
    } catch (_: Exception) {
        emptyList<Conversation>()
    }.associateBy { it.threadId }
    try {
        queryCursorUnsafe(
            uri,
            projection.toTypedArray(),
            selection,
            selectionArgs,
            sortOrder
        ) { cursor ->
            val id = cursor.getLongValue(Threads._ID)
            var snippet = cursor.getStringValue(Threads.SNIPPET) ?: ""
            if (snippet.seemsLikeResendRequest(this) ||
                snippet.seemsLikeHandshake(this) ||
                snippet.seemsLikeSecureMessage()
            ) {
                snippet = ""
            }
            if (snippet.isEmpty()) {
                snippet = getThreadSnippet(id)
            }

            var date = cursor.getLongValue(Threads.DATE)
            if (date.toString().length > 10) {
                date /= 1000
            }

            // drafts are stored locally they take priority over the original date
            val draft = draftsDB.getDraftById(id)
            if (draft != null) {
                date = draft.date / 1000
            }

            val rawIds = cursor.getStringValue(Threads.RECIPIENT_IDS)
            val recipientIds =
                rawIds.split(" ").filter { it.areDigitsOnly() }.map { it.toInt() }.toMutableList()
            val phoneNumbers = getThreadPhoneNumbers(recipientIds)
            if (phoneNumbers.isEmpty() || phoneNumbers.any {
                    isNumberBlocked(
                        it,
                        blockedNumbers
                    )
                }) {
                return@queryCursorUnsafe
            }

            val names = getThreadContactNames(phoneNumbers, privateContacts)
            val title = TextUtils.join(", ", names.toTypedArray())
            val contactName = title
            val photoUri =
                if (phoneNumbers.size == 1) simpleContactHelper.getPhotoUriFromPhoneNumber(
                    phoneNumbers.first()
                ) else ""
            val isGroupConversation = phoneNumbers.size > 1
            val read = cursor.getIntValue(Threads.READ) == 1
            val existingConv = existingConversations[id]
            val archived = existingConv?.isArchived ?: (if (archiveAvailable) cursor.getIntValue(Threads.ARCHIVED) == 1 else false)
            val secureArchived = existingConv?.isSecureArchived ?: false
            val conversation = Conversation(
                threadId = id,
                snippet = snippet,
                date = date.toInt(),
                isRead = read,
                title = title,
                contactName = contactName,
                photoUri = photoUri,
                isGroupConversation = isGroupConversation,
                phoneNumber = phoneNumbers.first(),
                isArchived = archived,
                isSecureArchived = secureArchived
            )
            conversations.add(conversation)
        }
    } catch (sqliteException: SQLiteException) {
        if (
            sqliteException.message?.contains("no such column: archived") == true
            && archiveAvailable
        ) {
            config.isArchiveAvailable = false
            return getConversations(threadId, privateContacts)
        } else {
            showErrorToast(sqliteException)
        }
    }
    catch (e: SecurityException) {
        // Do nothing, this just means our default SMS status is not ready yet.
    }
    catch (e: Exception) {
        showErrorToast(e)
    }

    conversations.sortByDescending { it.date }
    return conversations
}

private fun Context.queryCursorUnsafe(
    uri: Uri,
    projection: Array<String>,
    selection: String? = null,
    selectionArgs: Array<String>? = null,
    sortOrder: String? = null,
    callback: (cursor: Cursor) -> Unit,
) {
    val cursor = contentResolver.query(uri, projection, selection, selectionArgs, sortOrder)
    cursor?.use {
        if (cursor.moveToFirst()) {
            do {
                callback(cursor)
            } while (cursor.moveToNext())
        }
    }
}

fun Context.getConversationIds(): List<Long> {
    val uri = "${Threads.CONTENT_URI}?simple=true".toUri()
    val projection = arrayOf(Threads._ID)
    val selection = "${Threads.MESSAGE_COUNT} > 0"
    val sortOrder = "${Threads.DATE} ASC"
    val conversationIds = mutableListOf<Long>()
    queryCursor(uri, projection, selection, null, sortOrder, true) { cursor ->
        val id = cursor.getLongValue(Threads._ID)
        conversationIds.add(id)
    }
    return conversationIds
}

// based on https://stackoverflow.com/a/6446831/1967672
@SuppressLint("NewApi")
fun Context.getMmsAttachment(id: Long, getImageResolutions: Boolean): MessageAttachment {
    val uri = if (isQPlus()) {
        Mms.Part.CONTENT_URI
    } else {
        "content://mms/part".toUri()
    }

    val projection = arrayOf(
        Mms._ID,
        Mms.Part.CONTENT_TYPE,
        Mms.Part.TEXT
    )
    val selection = "${Mms.Part.MSG_ID} = ?"
    val selectionArgs = arrayOf(id.toString())
    val messageAttachment = MessageAttachment(id, "", arrayListOf())

    var attachmentNames: List<String>? = null
    var attachmentCount = 0
    queryCursor(uri, projection, selection, selectionArgs, showErrors = true) { cursor ->
        val partId = cursor.getLongValue(Mms._ID)
        val mimetype = cursor.getStringValue(Mms.Part.CONTENT_TYPE)
        if (mimetype == "text/plain") {
            messageAttachment.text = cursor
                .getStringValue(Mms.Part.TEXT)
                ?.take(MAX_MESSAGE_LENGTH)
                .orEmpty()
        } else if (mimetype.startsWith("image/") || mimetype.startsWith("video/")) {
            val fileUri = Uri.withAppendedPath(uri, partId.toString())
            var width = 0
            var height = 0

            if (getImageResolutions) {
                try {
                    val options = BitmapFactory.Options()
                    options.inJustDecodeBounds = true
                    BitmapFactory.decodeStream(
                        contentResolver.openInputStream(fileUri),
                        null,
                        options
                    )
                    width = options.outWidth
                    height = options.outHeight
                } catch (_: Exception) {
                }
            }

            messageAttachment.attachments.add(
                Attachment(
                    id = partId,
                    messageId = id,
                    uriString = fileUri.toString(),
                    mimetype = mimetype,
                    width = width,
                    height = height,
                    filename = ""
                )
            )
        } else if (mimetype != "application/smil") {
            val attachmentName = attachmentNames?.getOrNull(attachmentCount) ?: ""
            val attachment = Attachment(
                id = partId,
                messageId = id,
                uriString = Uri.withAppendedPath(uri, partId.toString()).toString(),
                mimetype = mimetype,
                width = 0,
                height = 0,
                filename = attachmentName
            )
            messageAttachment.attachments.add(attachment)
            attachmentCount++
        } else {
            val text = cursor.getStringValue(Mms.Part.TEXT)
            attachmentNames = try {
                parseAttachmentNames(text)
            } catch (e: XmlPullParserException) {
                e.printStackTrace()
                null
            }
        }
    }

    return messageAttachment
}

fun Context.getLatestMMS(): Message? {
    val sortOrder = "${Mms.DATE} DESC LIMIT 1"
    return getMMS(sortOrder = sortOrder).firstOrNull()
}

fun Context.getThreadSnippet(threadId: Long): String {
    val sortOrder = "${Mms.DATE} DESC LIMIT 1"
    val latestMms = getMMS(threadId, false, sortOrder).firstOrNull()
    var snippet = latestMms?.body ?: ""

    val uri = Sms.CONTENT_URI
    val projection = arrayOf(
        Sms.BODY
    )

    val selection = "${Sms.THREAD_ID} = ? AND ${Sms.DATE} > ?"
    val selectionArgs = arrayOf(
        threadId.toString(),
        latestMms?.date?.toString() ?: "0"
    )
    try {
        val cursor = contentResolver.query(uri, projection, selection, selectionArgs, sortOrder)
        cursor?.use {
            if (cursor.moveToFirst()) {
                do {
                val smsBody = cursor.getStringValue(Sms.BODY)
                if (!smsBody.seemsLikeResendRequest(this) &&
                    !smsBody.seemsLikeHandshake(this) &&
                    !smsBody.seemsLikeSecureMessage()
                ) {
                    snippet = smsBody
                    break
                }
                } while (cursor.moveToNext())
            }
        }
    } catch (_: Exception) {
    }
    return snippet
}

fun Context.getMessageRecipientAddress(messageId: Long): String {
    val uri = Sms.CONTENT_URI
    val projection = arrayOf(
        Sms.ADDRESS
    )

    val selection = "${Sms._ID} = ?"
    val selectionArgs = arrayOf(messageId.toString())

    try {
        val cursor = contentResolver.query(uri, projection, selection, selectionArgs, null)
        cursor?.use {
            if (cursor.moveToFirst()) {
                return cursor.getStringValue(Sms.ADDRESS)
            }
        }
    } catch (_: Exception) {
    }

    return ""
}

fun Context.getThreadParticipants(
    threadId: Long,
    contactsMap: HashMap<Int, SimpleContact>?,
): ArrayList<SimpleContact> {
    val uri = "${MmsSms.CONTENT_CONVERSATIONS_URI}?simple=true".toUri()
    val projection = arrayOf(
        ThreadsColumns.RECIPIENT_IDS
    )
    val selection = "${Mms._ID} = ?"
    val selectionArgs = arrayOf(threadId.toString())
    val participants = ArrayList<SimpleContact>()
    try {
        val cursor = contentResolver.query(uri, projection, selection, selectionArgs, null)
        cursor?.use {
            if (cursor.moveToFirst()) {
                val address = cursor.getStringValue(ThreadsColumns.RECIPIENT_IDS)
                address.split(" ").filter { it.areDigitsOnly() }.forEach {
                    val addressId = it.toInt()
                    if (contactsMap?.containsKey(addressId) == true) {
                        participants.add(contactsMap[addressId]!!)
                        return@forEach
                    }

                    val number = getPhoneNumberFromAddressId(addressId)
                    val namePhoto = getNameAndPhotoFromPhoneNumber(number)
                    val name = namePhoto.name
                    val photoUri = namePhoto.photoUri ?: ""
                    val phoneNumber = PhoneNumber(number, 0, "", number)
                    val contact = SimpleContact(
                        rawId = addressId,
                        contactId = addressId,
                        name = name,
                        photoUri = photoUri,
                        phoneNumbers = arrayListOf(phoneNumber),
                        birthdays = ArrayList(),
                        anniversaries = ArrayList()
                    )
                    participants.add(contact)
                }
            }
        }
    } catch (e: Exception) {
        showErrorToast(e)
    }
    return participants
}

fun Context.getThreadPhoneNumbers(recipientIds: List<Int>): ArrayList<String> {
    val numbers = ArrayList<String>()
    recipientIds.forEach {
        numbers.add(getPhoneNumberFromAddressId(it))
    }
    return numbers
}

fun Context.getThreadContactNames(
    phoneNumbers: List<String>,
    privateContacts: ArrayList<SimpleContact>,
): ArrayList<String> {
    val names = ArrayList<String>()
    phoneNumbers.forEach { number ->
        val name = SimpleContactsHelper(this).getNameFromPhoneNumber(number)
        if (name != number) {
            names.add(name)
        } else {
            val privateContact = privateContacts.firstOrNull { it.doesHavePhoneNumber(number) }
            if (privateContact == null) {
                names.add(name)
            } else {
                names.add(privateContact.name)
            }
        }
    }
    return names
}

fun Context.getPhoneNumberFromAddressId(canonicalAddressId: Int): String {
    val uri = Uri.withAppendedPath(MmsSms.CONTENT_URI, "canonical-addresses")
    val projection = arrayOf(
        Mms.Addr.ADDRESS
    )

    val selection = "${Mms._ID} = ?"
    val selectionArgs = arrayOf(canonicalAddressId.toString())
    try {
        val cursor = contentResolver.query(uri, projection, selection, selectionArgs, null)
        cursor?.use {
            if (cursor.moveToFirst()) {
                return cursor.getStringValue(Mms.Addr.ADDRESS)
            }
        }
    } catch (e: Exception) {
        showErrorToast(e)
    }
    return ""
}

fun Context.getSuggestedContacts(
    privateContacts: ArrayList<SimpleContact>,
): ArrayList<SimpleContact> {
    val contacts = ArrayList<SimpleContact>()
    val uri = Sms.CONTENT_URI
    val projection = arrayOf(
        Sms.ADDRESS
    )

    val sortOrder = "${Sms.DATE} DESC LIMIT 50"
    val blockedNumbers = getBlockedNumbers()

    queryCursor(uri, projection, null, null, sortOrder, showErrors = true) { cursor ->
        val senderNumber = cursor.getStringValue(Sms.ADDRESS) ?: return@queryCursor
        val namePhoto = getNameAndPhotoFromPhoneNumber(senderNumber)
        var senderName = namePhoto.name
        var photoUri = namePhoto.photoUri ?: ""
        if (isNumberBlocked(senderNumber, blockedNumbers)) {
            return@queryCursor
        } else if (namePhoto.name == senderNumber) {
            if (privateContacts.isNotEmpty()) {
                val privateContact = privateContacts.firstOrNull {
                    it.phoneNumbers.first().normalizedNumber == senderNumber
                }
                if (privateContact != null) {
                    senderName = privateContact.name
                    photoUri = privateContact.photoUri
                } else {
                    return@queryCursor
                }
            } else {
                return@queryCursor
            }
        }

        val phoneNumber = PhoneNumber(senderNumber, 0, "", senderNumber)
        val contact = SimpleContact(
            rawId = 0,
            contactId = 0,
            name = senderName,
            photoUri = photoUri,
            phoneNumbers = arrayListOf(phoneNumber),
            birthdays = ArrayList(),
            anniversaries = ArrayList()
        )
        if (!contacts.map { it.phoneNumbers.first().normalizedNumber.trimToComparableNumber() }
                .contains(senderNumber.trimToComparableNumber())) {
            contacts.add(contact)
        }
    }

    return contacts
}

fun Context.getNameAndPhotoFromPhoneNumber(number: String): NamePhoto {
    if (!hasPermission(PERMISSION_READ_CONTACTS)) {
        return NamePhoto(number, null)
    }

    val uri = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
    val projection = arrayOf(
        PhoneLookup.DISPLAY_NAME,
        PhoneLookup.PHOTO_URI
    )

    try {
        val cursor = contentResolver.query(uri, projection, null, null, null)
        cursor.use {
            if (cursor?.moveToFirst() == true) {
                val name = cursor.getStringValue(PhoneLookup.DISPLAY_NAME)
                val photoUri = cursor.getStringValue(PhoneLookup.PHOTO_URI)
                return NamePhoto(name, photoUri)
            }
        }
    } catch (_: Exception) {
    }

    return NamePhoto(number, null)
}

fun Context.insertNewSMS(
    address: String,
    subject: String,
    body: String,
    date: Long,
    read: Int,
    threadId: Long,
    type: Int,
    subscriptionId: Int,
): Long {
    val uri = Sms.CONTENT_URI
    val contentValues = ContentValues().apply {
        put(Sms.ADDRESS, address)
        put(Sms.SUBJECT, subject)
        put(Sms.BODY, body)
        put(Sms.DATE, date)
        put(Sms.READ, read)
        put(Sms.THREAD_ID, threadId)
        put(Sms.TYPE, type)
        put(Sms.SUBSCRIPTION_ID, subscriptionId)
    }

    return try {
        val newUri = contentResolver.insert(uri, contentValues)
        newUri?.lastPathSegment?.toLong() ?: 0L
    } catch (_: Exception) {
        0L
    }
}

fun Context.removeAllArchivedConversations(callback: (() -> Unit)? = null) {
    ensureBackgroundThread {
        try {
            for (conversation in conversationsDB.getAllArchived()) {
                coroutineScope.launch(Dispatchers.IO) {
                    deleteConversation(conversation)
                }
            }
            toast(R.string.archive_emptied_successfully)
            callback?.invoke()
        } catch (_: Exception) {
            toast(org.fossify.commons.R.string.unknown_error_occurred)
        }
    }
}

fun Context.deleteConversation(conversation: Conversation) {
    deleteConversationByThreadId(conversation.threadId, conversation)
}

fun Context.deleteConversationByThreadId(threadId: ThreadId, conversation: Conversation? = null) {
    if (conversation == null) {
        deleteStandardConversation(threadId)
        return
    }

    conversation.apply {
        if (isSecureInstance) {
            coroutineScope.launch(Dispatchers.IO) {
                deleteSecureConversation(conversation)
                return@launch
            }
        }
        else if (isParentOfSecureInstance) {
            coroutineScope.launch(Dispatchers.IO) {
                deleteBothConversations(conversation)
            }
        }
        else {
            deleteStandardConversation(threadId)
        }
    }
}

suspend fun Context.deleteBothConversations(conversation: Conversation) {
    deleteStandardConversation(conversation.threadId)
    deleteSecureConversation(conversation)
}



fun Context.deleteStandardConversation(threadId: ThreadId) {
    val uri = ContentUris.withAppendedId(Threads.CONTENT_URI, threadId)
    try {
        contentResolver.delete(uri, null, null)
    } catch (e: Exception) {
        showErrorToast(e)
        return
    }
    ensureBackgroundThread {
        conversationsDB.deleteThreadId(threadId)
        messagesDb.deleteThreadMessages(threadId)
    }

    if (config.customNotifications.contains(threadId.toString())) {
        config.removeCustomNotificationsByThreadId(threadId)
        notificationManager.deleteNotificationChannel(threadId.toString())
    }
    if (shortcutHelper.getShortcut(threadId) != null) {
        shortcutHelper.removeShortcutForThread(threadId)
    }
}


suspend fun Context.deleteSecureConversation(conversation: Conversation) {
    val dbContext = this
    val threadId = conversation.threadId
    val phoneNumber = conversation.phoneNumber

    val shouts = shoutsDb.getAllShoutsForThread(threadId)
    val attachmentIds = mutableListOf<Long>()
    for (shout in shouts) {
        shout.attachment?.attachments?.forEach { attachment ->
            attachment.id?.takeIf { it > 0 }?.let {
                attachmentIds.add(it)
            }
        }
    }

    conversation.phoneNumber.also {
        val safePhoneNumber = phoneNumberUtils.standardizeIntoE164(it)
        val adjustedThreadId = -(abs(threadId))

        sessionsDb.getSessionWithPhoneNumber(safePhoneNumber)?.also { session ->
            sessionsDb.deleteSessionWithPhoneNumber(safePhoneNumber)
            shoutsDb.deleteShoutsFromPhoneNumber(safePhoneNumber)
            ratchetsDb.delete(safePhoneNumber)
            draftsDB.delete(adjustedThreadId)
            SecureKeystore.clear(dbContext, safePhoneNumber)
        }
    }
    shoutsDb.deleteThreadMessages(threadId)

    if (!phoneNumber.isNullOrEmpty()) {
        val standardPhone = phoneNumberUtils.standardizeIntoE164(phoneNumber)
        outgoingShoutSendingJobsDb.deleteJobsForPhoneNumber(standardPhone)
        outgoingShoutSendingJobsDb.deleteJobsForPhoneNumber(phoneNumber)
    }

    if (attachmentIds.isNotEmpty()) {
        shoutAttachmentsDb.deleteAttachments(attachmentIds)
    }
}

fun Context.checkAndDeleteOldRecycleBinMessages(callback: (() -> Unit)? = null) {
    if (
        config.useRecycleBin
        && config.lastRecycleBinCheck < System.currentTimeMillis() - DAY_SECONDS * 1000
    ) {
        config.lastRecycleBinCheck = System.currentTimeMillis()
        ensureBackgroundThread {
            try {
                messagesDb.getOldRecycleBinMessages(
                    timestamp = System.currentTimeMillis() - MONTH_SECONDS * 1000L
                ).forEach { message ->
                    deleteMessage(message.id, message.isMMS)
                }
                callback?.invoke()
            } catch (_: Exception) {
            }
        }
    }
}

fun Context.emptyMessagesRecycleBin() {
    val messages = messagesDb.getAllRecycleBinMessages()
    for (message in messages) {
        deleteMessage(message.id, message.isMMS)
    }
}

fun Context.emptyMessagesRecycleBinForConversation(threadId: Long) {
    val messages = messagesDb.getThreadMessagesFromRecycleBin(threadId)
    for (message in messages) {
        deleteMessage(message.id, message.isMMS)
    }
}

fun Context.restoreAllMessagesFromRecycleBinForConversation(threadId: Long) {
    messagesDb.deleteThreadMessagesFromRecycleBin(threadId)
}

fun Context.moveMessageToRecycleBin(id: Long) {
    try {
        messagesDb.insertRecycleBinEntry(RecycleBinMessage(id, System.currentTimeMillis()))
    } catch (e: Exception) {
        showErrorToast(e)
    }
}

fun Context.restoreMessageFromRecycleBin(id: Long) {
    try {
        messagesDb.deleteFromRecycleBin(id)
    } catch (e: Exception) {
        showErrorToast(e)
    }
}

fun Context.updateConversationArchivedStatus(threadId: Long, archived: Boolean, isSecure: Boolean = false) {
    if (!isSecure) {
        val uri = Threads.CONTENT_URI
        val values = ContentValues().apply {
            put(Threads.ARCHIVED, archived)
        }
        val selection = "${Threads._ID} = ?"
        val selectionArgs = arrayOf(threadId.toString())
        try {
            contentResolver.update(uri, values, selection, selectionArgs)
        } catch (sqliteException: SQLiteException) {
            if (
                sqliteException.message?.contains("no such column: archived") == true
                && config.isArchiveAvailable
            ) {
                config.isArchiveAvailable = false
                return
            } else {
                throw sqliteException
            }
        }
    }
    if (isSecure) {
        if (archived) {
            conversationsDB.moveSecureToArchive(threadId)
        } else {
            conversationsDB.unarchiveSecure(threadId)
        }
    } else {
        if (archived) {
            conversationsDB.moveToArchive(threadId)
        } else {
            conversationsDB.unarchive(threadId)
        }
    }
}

fun Context.deleteMessage(id: Long, isMMS: Boolean, isSecureMessage: Boolean = false) {
    if (isSecureMessage) {
        deleteSecureMessage(id)
    }
    val uri = if (isMMS) Mms.CONTENT_URI else Sms.CONTENT_URI
    val selection = "${Sms._ID} = ?"
    val selectionArgs = arrayOf(id.toString())
    try {
        contentResolver.delete(uri, selection, selectionArgs)
        messagesDb.delete(id)
    } catch (e: Exception) {
        showErrorToast(e)
    }
}

fun Context.deleteSecureMessage(id: Long) {
    coroutineScope.launch(Dispatchers.IO) {
        shoutsDb.delete(id)
    }
}

fun Context.deleteScheduledMessage(messageId: Long) {
    try {
        messagesDb.delete(messageId)
    } catch (e: Exception) {
        showErrorToast(e)
    }
}

fun Context.clearConversationToKeepAsEncryptedParent(conversation: Conversation) {
    coroutineScope.launch(Dispatchers.IO) {
        conversation.isCleared = true
        messagesDb.deleteThreadMessages(conversation.threadId)
        conversationsDB.insertOrUpdate(conversation)
    }
}

fun Context.markMessageRead(id: Long, isMMS: Boolean) {
    val uri = if (isMMS) Mms.CONTENT_URI else Sms.CONTENT_URI
    val contentValues = ContentValues().apply {
        put(Sms.READ, 1)
        put(Sms.SEEN, 1)
    }
    val selection = "${Sms._ID} = ?"
    val selectionArgs = arrayOf(id.toString())
    contentResolver.update(uri, contentValues, selection, selectionArgs)
    messagesDb.markRead(id)
}

fun Context.markThreadMessagesRead(threadId: Long) {
    arrayOf(Sms.CONTENT_URI, Mms.CONTENT_URI).forEach { uri ->
        val contentValues = ContentValues().apply {
            put(Sms.READ, 1)
            put(Sms.SEEN, 1)
        }
        val selection = "${Sms.THREAD_ID} = ?"
        val selectionArgs = arrayOf(threadId.toString())
        contentResolver.update(uri, contentValues, selection, selectionArgs)
    }
    messagesDb.markThreadRead(threadId)
}

fun Context.markThreadMessagesUnread(threadId: Long) {
    arrayOf(Sms.CONTENT_URI, Mms.CONTENT_URI).forEach { uri ->
        val contentValues = ContentValues().apply {
            put(Sms.READ, 0)
            put(Sms.SEEN, 0)
        }
        val selection = "${Sms.THREAD_ID} = ?"
        val selectionArgs = arrayOf(threadId.toString())
        contentResolver.update(uri, contentValues, selection, selectionArgs)
    }
}

fun Context.updateUnreadCountBadge(conversations: List<Conversation>) {
    val unreadCount = conversations.count { !it.isRead }
    try {
        if (unreadCount == 0) {
            ShortcutBadger.removeCount(this)
        } else {
            ShortcutBadger.applyCount(this, unreadCount)
        }
    } catch (_: Throwable) {

    }
}

@SuppressLint("NewApi")
fun Context.getThreadId(address: String): Long {
    return try {
        Threads.getOrCreateThreadId(this, address)
    } catch (_: Exception) {
        0L
    }
}

@SuppressLint("NewApi")
fun Context.getThreadId(addresses: Set<String>): Long {
    return try {
        Threads.getOrCreateThreadId(this, addresses)
    } catch (_: Exception) {
        0L
    }
}


fun Context.showReceivedMessageNotification(
    messageId: Long,
    address: String,
    body: String,
    threadId: Long,
    bitmap: Bitmap?,
) {
    val privateCursor = getMyContactsCursor(favoritesOnly = false, withPhoneNumbersOnly = true)
    ensureBackgroundThread {
        val senderName = getNameFromAddress(address, privateCursor)

        Handler(Looper.getMainLooper()).post {

            notificationHelper.showMessageNotification(
                messageId = messageId,
                address = address,
                body = body,
                threadId = threadId,
                bitmap = bitmap,
                sender = senderName
            )
        }
    }
}

fun Context.getNameFromAddress(address: String, privateCursor: Cursor?): String {
    var sender = getNameAndPhotoFromPhoneNumber(address).name
    if (address == sender) {
        val privateContacts = MyContactsContentProvider.getSimpleContacts(this, privateCursor)
        sender = privateContacts.firstOrNull { it.doesHavePhoneNumber(address) }?.name ?: address
    }
    return sender
}

fun Context.getContactFromAddress(address: String, callback: ((contact: SimpleContact?) -> Unit)) {
    val privateCursor = getMyContactsCursor(false, true)
    SimpleContactsHelper(this).getAvailableContacts(false) {
        val contact = it.firstOrNull { it.doesHavePhoneNumber(address) }
        if (contact == null) {
            val privateContacts = MyContactsContentProvider.getSimpleContacts(this, privateCursor)
            val privateContact = privateContacts.firstOrNull { it.doesHavePhoneNumber(address) }
            callback(privateContact)
        } else {
            callback(contact)
        }
    }
}

fun Context.getNotificationBitmap(photoUri: String): Bitmap? {
    val size = resources.getDimension(R.dimen.notification_large_icon_size).toInt()
    if (photoUri.isEmpty()) {
        return null
    }

    val options = RequestOptions()
        .diskCacheStrategy(DiskCacheStrategy.RESOURCE)
        .centerCrop()

    return try {
        Glide.with(this)
            .asBitmap()
            .load(photoUri)
            .apply(options)
            .apply(RequestOptions.circleCropTransform())
            .into(size, size)
            .get()
    } catch (_: Exception) {
        null
    }
}

fun Context.removeDiacriticsIfNeeded(text: String): String {
    return if (config.useSimpleCharacters) text.normalizeString() else text
}

fun Context.getSmsDraft(threadId: Long, isSecure: Boolean = false): String {
    val actualThreadId = if (isSecure) -threadId else threadId
    val draft = try {
        draftsDB.getDraftById(actualThreadId)
    } catch (_: Exception) {
        null
    }

    return draft?.body.orEmpty()
}

fun Context.getAllDrafts(): HashMap<Long, String> {
    val drafts = HashMap<Long, String>()
    try {
        draftsDB.getAll().forEach {
            drafts[it.threadId] = it.body
        }
    } catch (e: Exception) {
        e.printStackTrace()
    }

    return drafts
}



fun Context.saveSmsDraft(body: String, threadId: Long, isSecure: Boolean = false) {
    val actualThreadId = if (isSecure) -threadId else threadId
    val draft = Draft(
        threadId = actualThreadId,
        body = body,
        date = System.currentTimeMillis()
    )

    try {
        draftsDB.insertOrUpdate(draft)
    } catch (e: Exception) {
        e.printStackTrace()
        showErrorToast(e)
    }
}

fun Context.deleteSmsDraft(threadId: Long, isSecure: Boolean = false) {
    val actualThreadId = if (isSecure) -threadId else threadId
    try {
        draftsDB.delete(actualThreadId)
    } catch (e: Exception) {
        e.printStackTrace()
        showErrorToast(e)
    }
}

// Revert changes done by version 1.1.1 (https://github.com/FossifyOrg/Messages/issues/274)
fun Context.clearSystemDrafts() {
    ensureBackgroundThread {
        val uri = Sms.Draft.CONTENT_URI
        val projection = arrayOf(Sms._ID, Sms.BODY)
        queryCursor(uri = uri, projection = projection) { cursor ->
            val draftId = cursor.getLongValue(Sms._ID)
            val body = cursor.getStringValue(Sms.BODY) ?: return@queryCursor
            if (body.isEmpty() || body.isBlank()) {
                val draftUri = Uri.withAppendedPath(Sms.CONTENT_URI, "/${draftId}")
                contentResolver.delete(draftUri, null, null)
                return@queryCursor
            }
        }
    }
}

fun Context.updateLastConversationMessage(threadId: Long) {
    updateLastConversationMessage(setOf(threadId))
}

fun Context.updateLastConversationMessage(threadIds: Iterable<Long>) {
    // update the date and the snippet of the threads, by triggering the
    // following Android code (which runs even if no messages are deleted):
    // https://android.googlesource.com/platform/packages/providers/TelephonyProvider/+/android14-release/src/com/android/providers/telephony/MmsSmsProvider.java#1409
    val uri = Threads.CONTENT_URI
    val selection =
        "1 = 0" // always-false condition, because we don't actually want to delete any messages
    try {
        contentResolver.delete(uri, selection, null)
        for (threadId in threadIds) {
            val newConversation = getConversations(threadId)[0]
            insertOrUpdateConversation(newConversation)
        }
    } catch (_: Exception) {
    }
}

fun Context.getFileSizeFromUri(uri: Uri): Long {
    val assetFileDescriptor = try {
        contentResolver.openAssetFileDescriptor(uri, "r")
    } catch (_: FileNotFoundException) {
        null
    }

    // uses ParcelFileDescriptor#getStatSize underneath if failed
    val length = assetFileDescriptor?.use { it.length } ?: FILE_SIZE_NONE
    if (length != -1L) {
        return length
    }

    // if "content://" uri scheme, try contentResolver table
    if (uri.scheme.equals(ContentResolver.SCHEME_CONTENT)) {
        return contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                // maybe shouldn't trust ContentResolver for size:
                // https://stackoverflow.com/questions/48302972/content-resolver-returns-wrong-size
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (sizeIndex == -1) {
                    return@use FILE_SIZE_NONE
                }
                cursor.moveToFirst()
                return try {
                    cursor.getLong(sizeIndex)
                } catch (_: Throwable) {
                    FILE_SIZE_NONE
                }
            } ?: FILE_SIZE_NONE
    } else {
        return FILE_SIZE_NONE
    }
}


fun Context.subscriptionManagerCompat(): SubscriptionManager {
    return getSystemService(SubscriptionManager::class.java)
}

fun Context.insertOrUpdateConversation(
    conversation: Conversation,
    cachedConv: Conversation? = conversationsDB.getConversationWithThreadId(conversation.threadId),
) {
    var updatedConv = conversation
    if (cachedConv != null) {
        if (cachedConv.usesCustomTitle) {
            updatedConv = updatedConv.copy(
                title = cachedConv.title,
                usesCustomTitle = true
            )
        }
        if (cachedConv.contactName.isNotEmpty()) {
            updatedConv = updatedConv.copy(
                contactName = cachedConv.contactName
            )
        }
        if (cachedConv.isCleared) {
            updatedConv = updatedConv.copy(
                isCleared = true
            )
        }
        if (cachedConv.isArchived) {
            updatedConv = updatedConv.copy(
                isArchived = true
            )
        }
        if (cachedConv.isSecureArchived) {
            updatedConv = updatedConv.copy(
                isSecureArchived = true
            )
        }
    }
    conversationsDB.insertOrUpdate(updatedConv)
}

fun Context.renameConversation(conversation: Conversation, newTitle: String): Conversation {
    val updatedConv = conversation.copy(title = newTitle, usesCustomTitle = true)
    try {
        conversationsDB.insertOrUpdate(updatedConv)
        ensureBackgroundThread {
            shortcutHelper.createOrUpdateShortcut(updatedConv)
        }
    } catch (e: Exception) {
        e.printStackTrace()
    }
    return updatedConv
}

fun Context.createTemporaryThread(
    message: Message,
    threadId: Long = generateRandomId(),
    cachedConv: Conversation?,
) {
    val simpleContactHelper = SimpleContactsHelper(this)
    val addresses = message.participants.getAddresses()
    val photoUri = if (addresses.size == 1) {
        simpleContactHelper.getPhotoUriFromPhoneNumber(addresses.first())
    } else {
        ""
    }

    val title = if (cachedConv != null && cachedConv.usesCustomTitle) {
        cachedConv.title
    } else {
        message.participants.getThreadTitle()
    }

    val contactName = if (cachedConv != null && cachedConv.contactName.isNotEmpty()) {
        cachedConv.contactName
    } else {
        message.participants.getThreadTitle()
    }

    val conversation = Conversation(
        threadId = threadId,
        snippet = message.body,
        date = message.date,
        isRead = true,
        title = title,
        contactName = contactName,
        photoUri = photoUri,
        isGroupConversation = addresses.size > 1,
        phoneNumber = addresses.first(),
        isScheduled = true,
        usesCustomTitle = cachedConv?.usesCustomTitle == true,
        isArchived = false
    )
    try {
        conversationsDB.insertOrUpdate(conversation)
    } catch (e: Exception) {
        e.printStackTrace()
    }
}

fun Context.updateScheduledMessagesThreadId(messages: List<Message>, newThreadId: Long) {
    val scheduledMessages = messages.map { it.copy(threadId = newThreadId) }.toTypedArray()
    messagesDb.insertMessages(*scheduledMessages)
}

fun Context.clearExpiredScheduledMessages(threadId: Long, messagesToDelete: List<Message>? = null) {
    val messages = messagesToDelete ?: messagesDb.getScheduledThreadMessages(threadId)
    val now = System.currentTimeMillis() + 500L

    try {
        messages.filter { it.isScheduled && it.millis() < now }.forEach { msg ->
            messagesDb.delete(msg.id)
        }
        if (messages.filterNot { it.isScheduled && it.millis() < now }.isEmpty()) {
            // delete empty temporary thread
            val conversation = conversationsDB.getConversationWithThreadId(threadId)
            if (conversation != null && conversation.isScheduled) {
                conversationsDB.deleteThreadId(threadId)
            }
        }
    } catch (e: Exception) {
        e.printStackTrace()
        return
    }
}

fun Context.getDefaultKeyboardHeight(): Int {
    return resources.getDimensionPixelSize(R.dimen.default_keyboard_height)
}

fun Context.isAndroidJUnitTest() = try {
    Class.forName("androidx.test.runner.AndroidJUnitRunner")
    true
} catch (e: ClassNotFoundException) {
    Debug.isDebuggerConnected() ||
        System.getProperty("debug.instrumentation.run")?.contains("true") == true
}

fun Context.isDualSim(): Boolean {
    val manager = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        manager.activeModemCount > 1
    } else manager.getPhoneCount() > 1
}

fun Context.getSimCardInformation(): MutableList<SubscriptionInfo>? {
    val subscriptionManager =
        getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as SubscriptionManager
    if (ActivityCompat.checkSelfPermission(
            this,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
    ) {
        return subscriptionManager.getActiveSubscriptionInfoList()
    }
    return null
}

fun Context.getDefaultSimSubscription(): Long? {
    val subId = SubscriptionManager.getDefaultSmsSubscriptionId()
    if (subId == SubscriptionManager.INVALID_SUBSCRIPTION_ID)  //            return getSimCardInformation(context).get(0).getSubscriptionId();
        return null
    return subId.toLong()
}

fun Context.getSubscriptionName(subscriptionId: Long): String {
    val subscriptionId = subscriptionId.toInt()
    val subscriptionInfos = getSimCardInformation()
    subscriptionInfos?.also {
        for (subscriptionInfo in subscriptionInfos)
            if (subscriptionInfo.subscriptionId == subscriptionId) {
                if (subscriptionInfo.carrierName != null) {
                    return subscriptionInfo.displayName.toString()
                }
            }
    }
    return ""
}

fun Context.getSubscriptionBitmap(subscriptionId: Int): Bitmap? {
    val subscriptionInfos = getSimCardInformation() ?: return null

    for (subscriptionInfo in subscriptionInfos)
        if (subscriptionInfo.subscriptionId == subscriptionId) {
            return subscriptionInfo.createIconBitmap(this)
        }
    return null
}

fun Context.setHandshakeSubId(address: String, subId: Int) {
    getSharedPreferences( "Handshake_settings", Context.MODE_PRIVATE).edit {
        putInt("$address _handshake_subId", subId)
        apply()
    }
}
fun Context.getHandshakeSubId(address: String) : Int {
    return getSharedPreferences( "Handshake_settings", Context.MODE_PRIVATE)
        .getInt("$address _handshake_subId", -1)
}

fun Context.markThreadIsViewed(threadId: Long) {
    val preferences = getSharedPreferences("Thread_settings", Context.MODE_PRIVATE)
    val threadIds = preferences.getStringSet(VIEWED_STANDARD_THREAD_IDS, emptySet()).orEmpty()
    val threadIdString = threadId.toString()
    if (threadIdString in threadIds) {
        return
    } else {
        preferences.edit {
            putStringSet(VIEWED_STANDARD_THREAD_IDS, threadIds + threadIdString)
        }
    }
}

fun Context.getThreadWasViewedPreviously(threadId: Long): Boolean {
    val preferences = getSharedPreferences("Thread_settings", Context.MODE_PRIVATE)
    val threadIds = preferences.getStringSet(VIEWED_STANDARD_THREAD_IDS, emptySet()).orEmpty()
    val threadIdString = threadId.toString()
    return threadIdString in threadIds
}
