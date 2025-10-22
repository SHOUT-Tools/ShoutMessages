package org.gisa.shout.services.codec

import android.content.Context
import org.fossify.commons.extensions.toInt
import org.fossify.messages.extensions.encryptionUtils
import org.fossify.messages.extensions.plaintextMetadataUtils
import org.fossify.messages.extensions.reassemblyUtils
import org.fossify.messages.extensions.shoutMessagePartsDB
import org.fossify.messages.extensions.shoutsDB
import org.fossify.messages.models.Message
import org.fossify.messages.models.shout.Shout
import org.fossify.messages.models.shout.ShoutTransportMeta
import org.gisa.shout.Constants
import org.gisa.shout.Util
import org.gisa.shout.models.ShoutMessageCompletionState
import org.gisa.shout.models.ShoutMessagePart
import org.gisa.shout.services.content.ShoutSMSCategory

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
    }


}
