package org.gisa.shout.services

import android.app.PendingIntent
import android.content.Context
import android.util.Log
import org.fossify.commons.extensions.toInt
import org.fossify.messages.extensions.encryptionUtils
import org.fossify.messages.extensions.plaintextMetadataUtils
import org.fossify.messages.extensions.reassemblyUtils
import org.fossify.messages.extensions.shoutMessagePartsDB
import org.fossify.messages.extensions.shoutRelationshipsDB
import org.fossify.messages.extensions.shoutsDB
import org.fossify.messages.models.Message
import org.fossify.messages.models.shout.Shout
import org.fossify.messages.models.shout.ShoutTransportMeta
import org.gisa.shout.Constants
import org.gisa.shout.Util
import org.gisa.shout.models.ShoutMessageCompletionState
import org.gisa.shout.models.ShoutMessagePart
import org.gisa.shout.models.ShoutRelationship
import java.text.MessageFormat

typealias BufferId = Int
typealias Ciphertext = String
typealias ThreadId = Long


typealias SendableShoutString = String

enum class ShoutMediaType(val number: Int) {
    TEXT(0),
    IMAGE(1),
    AUDIO(2)        // TODO: Experimental
}


private val SHOUT_METADATA_REGEX = Regex("[||\\]][0-9A-F]{5}")
private const val POS_METADATA_FINISHES = 5
private const val POS_BODY_STARTS = 6
private const val MAX_CONTENT_LENGTH_PER_PART = 100 // TODO: Let's see how much we need for encryption keys

/**
 * Shout Utils for common Shout decoding tasks like checking
 * completion status
 *
 *  @property context Application context providing access to DBs.
 *
 * TODO: See if we can do retries with Work tasks rather than intents/alarmManger. SDK level OK for this?
 * TODO: Move byte parsing into a utils helper class.
 * TODO: Move encoding into a separate ShoutEncodingUtils.
 *
 */

class ShoutDecodingUtils(val context: Context) {
    private var messagePartsDb = context.shoutMessagePartsDB
    private var shoutsDb = context.shoutsDB
    private var reassemblyUtils = context.reassemblyUtils
    private var encryptionUtils = context.encryptionUtils
    private var plaintextMetadataUtils = context.plaintextMetadataUtils


    fun isShoutMessage(body: String): Boolean {
        return SHOUT_METADATA_REGEX.containsMatchIn(body)
    }

    fun decode(message: Message, threadId: ThreadId) {
        try {
            // Breaking this down into clear stages...

            // 1. Interpret transport meta.
            // - Check if valid
            // - If so, fashion a new Message Part.
            // - Check if message part potentially completes Shout message.
            // - Placeholder. TODO.
            //
            // 2. Deal with completed messages.
            // - Interpret purpose of message (content vs. meta)
            // - If content, create a new Shout from it that will get scooped up by the DB.
            // - If meta, deal with it as handshake, ratchet, or error.
            //
            // 3. Deal with incomplete messages.
            // - Activate retry protocol.


            val transportMeta = getTransportMetaFromBody(message.body)     // TODO: Use ShoutMeta in MessagePart for typesafety in parsing.

            val newMessagePart = ShoutMessagePart.Companion.fromMessage(message)
            val messageId = message.id.toInt()
            newMessagePart?.let {
                messagePartsDb.insertOrUpdate(it)
                if (newMessagePart.potentiallyCompletesShoutMessage()) {
                    when (getCompletionStatus(messageId)) {
                        ShoutMessageCompletionState.COMPLETE -> handleCompleteMessage(transportMeta, threadId)
                        is ShoutMessageCompletionState.INCOMPLETE_FINISHED_WITH_MISSING_PARTS -> handleIncompleteMessage(messageId)
                        is ShoutMessageCompletionState.INCOMPLETE_NO_TERMINAL_YET -> return // Still waiting for remaining parts
                    }
                }
            }
        } catch (e: Error) {
            print(e.message)
        }
    }

    // TODO: Shout 2.0 features.
    // TODO: Are we still using the prepended number for image vs. text?


    private fun indicateImageOrNotWithPrependedNumber(plaintext: String, mediaType: ShoutMediaType): String {
        return "${mediaType.number}${plaintext}"
    }


    private fun getCompletionStatus(messageId: BufferId): ShoutMessageCompletionState {
        return reassemblyUtils.checkForCompletion(messageId)
    }


    private fun handleIncompleteMessage(messageId: BufferId) {
        TODO("Have not yet implemented Shout resend protocol. How is this implemented in the original?!")
    }

    private fun getTransportMetaFromBody(body: String): ShoutTransportMeta {
        return ShoutTransportMeta.fromString(body.substring(0, POS_METADATA_FINISHES))
    }

    private fun getCiphertextFromBody(body: String): Ciphertext {
        return body.substring(POS_BODY_STARTS, body.length)
    }

    private fun getMediaType(reassembledString: String): ShoutMediaType {
        val mediaTypeInt = reassembledString.substring(0, 1).toInt()
        return when (mediaTypeInt) {
            Constants.TYPE_TEXT_MSG -> ShoutMediaType.TEXT
            Constants.TYPE_IMAGE_MSG -> ShoutMediaType.IMAGE
            else -> {
                throw Error("Could not determine a valid Shout media type from the string ${reassembledString}")
            }
        }
    }

    private fun handleCompleteMessage(meta: ShoutTransportMeta, threadId: ThreadId) {
        try {
            val reassembledString = reassemblyUtils.reassembleMessageContentFromParts(meta.bufferId)
            if (reassembledString == null) {
                throw Error("Could not reassemble string")
            }

            val mediaType = getMediaType(reassembledString)
            val completeEncryptedMessageContent =
                reassembledString.substring(1)    // To pop off the first character, which is not content but rather a media type flag.


            // TODO: For Shout 2.0 messages, strip out 12-byte nonce at the beginning of the string.
            val decryptedString = encryptionUtils.decryptWithSecret(completeEncryptedMessageContent.toByteArray(), threadId)

            // TODO: For Shout 2.0.
//          val length = metadataUtils.getLength(decryptedString)

            // TODO: We can build this into our Shout 1.5 test so that we can handle, at minimum, handshakes.
            val category: ShoutSMSCategory = plaintextMetadataUtils.discernMessageCategory(decryptedString)
            handleMessageBasedOnCategory(decryptedString,category)

            // TODO: Media type switch
            // TODO: Metadata vs. content switch.

            buildAndInsertNewShout(meta, decryptedString, mediaType)

        } catch (e: Exception) {

        }
    }


    private fun handleMessageBasedOnCategory(plaintext: String, purpose: ShoutSMSCategory) {
        when(purpose) {
            ShoutSMSCategory.HANDSHAKE -> TODO()
            ShoutSMSCategory.RATCHET -> TODO()
            ShoutSMSCategory.ERROR -> TODO()
            ShoutSMSCategory.CONTENT_COMPRESSED -> TODO()
            ShoutSMSCategory.CONTENT_UNCOMPRESSED -> TODO()
            ShoutSMSCategory.DATA -> TODO()
        }
    }



    private fun buildAndInsertNewShout(meta: ShoutTransportMeta, reassembledContent: String, mediaType: ShoutMediaType): Shout? {
        val newShout = Shout(
            id = TODO(),
            body = TODO(),
            type = TODO(),
            status = TODO(),
            participants = TODO(),
            date = TODO(),
            read = TODO(),
            threadId = TODO(),
            isMMS = TODO(),
            attachment = TODO(),
            senderPhoneNumber = TODO(),
            senderName = TODO(),
            senderPhotoUri = TODO(),
            subscriptionId = TODO(),
            isScheduled = false,
            bufferId = TODO(),
            isPlaceholder = TODO(),
            numParts = TODO()
        )
        return newShout
    }


    // TODO: Move this to retry utilities

    fun recheckIntent(checksStartTs: Long): PendingIntent? {
        var checksStartTs = checksStartTs
        if (checksStartTs == 0L) checksStartTs = Util.timestamp()
        val requestCode = 100 // TODO Confirm OK to not regenerate
        return null
        TODO("Check if we want to do this this way")

//        val broadcastReceiverIntent: Intent = Intent(this.context, CompletionRecheckBroadcastReceiver::class.java)
//        broadcastReceiverIntent.putExtra("checksStartTs", checksStartTs)
//        return PendingIntent.getBroadcast(context, requestCode, broadcastReceiverIntent, PendingIntent.FLAG_UPDATE_CURRENT)
    }

    // Creates blank initial message. Used in testing and message completion checks.
    private fun createPlaceholder(phone: String, numParts: Int): Message {
        // TODO: Fill this in based on below old placeholder

        val newPlaceholderShout = Shout(
            id = TODO(),
            body = TODO(),
            type = TODO(),
            status = TODO(),
            participants = TODO(),
            date = Util.timestamp().toInt(),
            read = TODO(),
            threadId = TODO(),
            isMMS = TODO(),
            attachment = TODO(),
            senderPhoneNumber = phone,
            senderName = TODO(),
            isPlaceholder = true,
            numParts = numParts,
            senderPhotoUri = TODO(),
            subscriptionId = TODO(),
            isScheduled = TODO(),
            bufferId = TODO()
        )
        shoutsDb.insertOrUpdate(newPlaceholderShout)

//        return tools.shout.mobile.db.MessageModel(
//            tools.shout.mobile.db.MessageModel.MessageKey(fromContact.cleanPhone(), ts),
//            message_id,
//            fromContact.cleanPhone(), fromContact.contactId, ts,
//            TYPE_UNKNOWN, DIRECTION_IN, Constants.MSG_STATUS_FIRST,
//            "", "",
//            0, 0, n_parts
//        )
    }

    // TODO: Move this to retry utils

    fun scheduleRechecks() {
        // TODO: Make this a pref, etc. eventually #lowpriority
        val checkStyle = Constants.CompletionCheckStyle.WINDOWS

        // Schedule broadcast receiver run via AlarmManager
//        val workManager = getWorkManager()
        if (checkStyle === Constants.CompletionCheckStyle.WINDOWS) {
            Log.d(
                Constants.TAG, MessageFormat.format(
                    "[COMPLETION CHECKS] Scheduling first recheck window to run in {0} within a {1} seconds window",
                    Constants.WINDOW_RECHECK_INTERVAL_SEC, Constants.WINDOW_RECHECK_INTERVAL_SEC
                )
            )
            val delayMs = 1000L * Constants.WINDOW_RECHECK_INTERVAL_SEC
            val lengthMs = 1000L * Constants.WINDOW_RECHECK_INTERVAL_SEC
//            workManager.setWindow(AlarmManager.ELAPSED_REALTIME_WAKEUP, delayMs, lengthMs, this.recheckIntent(0)!!)
        } else if (checkStyle === Constants.CompletionCheckStyle.REPEATING) {
            Log.d(
                Constants.TAG, MessageFormat.format(
                    "[COMPLETION CHECKS] Scheduling rechecks to run at intervals of {0} after {1} seconds from now",
                    Constants.RECHECK_INTERVAL_SEC, Constants.RECHECK_INTERVAL_SEC
                )
            )
            val delayMs = 1000L * Constants.RECHECK_INTERVAL_SEC
            val intervalMs = 1000L * Constants.RECHECK_INTERVAL_SEC
//            workManager.setInexactRepeating(AlarmManager.ELAPSED_REALTIME_WAKEUP, delayMs, intervalMs, this.recheckIntent(0)!!)
        }
    }


}
