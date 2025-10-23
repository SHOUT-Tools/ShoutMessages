package org.gisa.shout.services.codec

import android.content.Context
import android.util.Log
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
import org.gisa.shout.models.ShoutMessageCompletionStatus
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
 * TODO: Are we still using, in Shout 2.0, the prepended number for image vs. text?
 * TODO: Any other questions about whether the Shout protocol is changing.
 * TODO: Image content becomes Shout attachment
 * TODO: Use a new utils class to handle the decoded Content or decoded Meta Message.
 */

class ShoutDecodingUtils(val context: Context) {
    private val messagePartsDb = context.shoutMessagePartsDB
    private val shoutsDb = context.shoutsDB
    private val reassemblyUtils = context.reassemblyUtils
    private val encryptionUtils = context.encryptionUtils
    private val plaintextMetadataUtils = context.plaintextMetadataUtils

    fun Message.seemsLikeShoutMessage(): Boolean {
        return SHOUT_METADATA_REGEX.containsMatchIn(this.body)
    }

    fun Message.getShoutTransportMeta(): ShoutTransportMeta? {
        // TODO: Use ShoutMeta in MessagePart for typesafety in parsing.
        return getTransportMetaFromBody(body)
    }

    // TODO: Placeholder stuff

    fun decode(message: Message, threadId: ThreadId) {
        try {
            // 1.
            if (!message.seemsLikeShoutMessage()) {
                throw Exception("Did not find valid Shout transport metadata")
            }

            val transportMeta = message.getShoutTransportMeta()
            if (transportMeta == null) {
                throw Exception("Trouble decoding transport metadata")
            }

            val newMessagePart = message.toMessagePart()
            if (newMessagePart == null) {
                throw Exception("Trouble creating a message part")
            }
            messagePartsDb.insertOrUpdate(newMessagePart)

            var completionState: ShoutMessageCompletionStatus

            if (newMessagePart.potentiallyCompletesShoutMessage()) {
                completionState = getCompletionStatus(newMessagePart.bufferId)
            }

            when (getCompletionStatus(newMessagePart.bufferId)) {
                ShoutMessageCompletionStatus.COMPLETE -> handleCompleteMessage(transportMeta, threadId)
                is ShoutMessageCompletionStatus.INCOMPLETE_FINISHED_WITH_MISSING_PARTS -> handleIncompleteMessage(messageId)
                is ShoutMessageCompletionStatus.INCOMPLETE_NO_TERMINAL_YET -> return // Still waiting for remaining parts
            }

        } catch (e: Exception) {
            print(e.message)
        }
    }

    private fun handleIncompleteMessage(bufferId: BufferId) {
        // TODO: Any other steps here
        requestAnyMissingMessageParts(bufferId)
    }

    private fun requestAnyMissingMessageParts(bufferId: BufferId) {
        TODO("Retry protocol not yet implemented")
    }

    private fun getCompletionStatus(messageId: BufferId): ShoutMessageCompletionStatus {
        return reassemblyUtils.checkForCompletion(messageId)
    }

    // TODO: Move implementation details into ShoutTransportMeta
    private fun getTransportMetaFromBody(body: String): ShoutTransportMeta {
        return ShoutTransportMeta.fromString(body.substring(0, POS_METADATA_FINISHES))
    }

    // TODO: Clarify if this is just one block of ciphertext or reassembled.
    private fun getCiphertextFromBody(body: String): Ciphertext {
        return body.substring(POS_BODY_STARTS, body.length)
    }

    // TODO: Move to content processing layer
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
            // At this point we are reassembling something that is still encrypted.
            val reassembledString = reassemblyUtils.reassembleMessageContentFromParts(meta.bufferId)
            if (reassembledString == null) {
                throw Error("Could not reassemble string")
            }

            // TODO: Do we know if this is still happening.
            val mediaType = getMediaType(reassembledString)
            val completeEncryptedMessageContent =
                reassembledString.substring(1)    // To pop off the first character, which is not content but rather a media type flag.

            // TODO: For Shout 2.0 messages, strip out 12-byte nonce at the beginning of the string.
            val decryptedString = encryptionUtils.decryptWithSecret(completeEncryptedMessageContent.toByteArray(), threadId)

            contentUtils.handleDecryptedMessage(decryptedString)

        } catch (e: Exception) {

        }
    }


    private fun handleMessageBasedOnCategory(plaintext: String, purpose: ShoutSMSCategory) {
        when (purpose) {
            ShoutSMSCategory.HANDSHAKE -> TODO()
            ShoutSMSCategory.RATCHET -> TODO()
            ShoutSMSCategory.ERROR -> TODO()
            ShoutSMSCategory.CONTENT_COMPRESSED -> TODO()
            ShoutSMSCategory.CONTENT_UNCOMPRESSED -> TODO()
            ShoutSMSCategory.DATA -> TODO()
        }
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

    // TODO: Any other placeholder-related duties

fun Message.toMessagePart(): ShoutMessagePart? {
    try {
        var smsBodyText = this.body   // This is potentially about to mutate
        val isResend = body.startsWith(Constants.THIS_IS_A_RESEND_SYMBOL)
        if (isResend) {
            smsBodyText = smsBodyText.substring(1) // Slice off first
        }

        val bufferId = Util.hexToInt(smsBodyText.substring(1, 3))
        val index = Util.hexToInt(smsBodyText.substring(3, 6))

        val cleanEncoded = smsBodyText.replace(Constants.METADATA_REGEX.toRegex(), "")
        val concludesMessage = smsBodyText.contains(Constants.END_SYMBOL)
        val ts = Util.timestamp()

        // TODO: Add type safety, using ShoutMeta?

        val newPart = ShoutMessagePart(
            bufferId = bufferId,
            index = index,
            concludesMessage = concludesMessage,
            timestamp = ts,
            content = cleanEncoded,
            direction = Constants.MESSAGE_DIRECTION_INCOMING,
            phone = this.senderPhoneNumber, // TODO: Correct format or should it be cleaned up?
            isResend = isResend
        )
        return newPart
    } catch (e: Exception) {
        Log.d(Constants.TAG, "Parse error: $e")
        return null
    }
}


