package org.gisa.shout.services.codec

import android.content.Context
import android.util.Base64
import android.util.Base64.NO_WRAP
import android.util.Log
import org.fossify.messages.extensions.textMessageUtils
import org.fossify.messages.extensions.dataMessageUtils
import org.fossify.messages.extensions.decryptedMessageUtils
import org.fossify.messages.extensions.encryptionUtils
import org.fossify.messages.extensions.errorMessageUtils
import org.fossify.messages.extensions.handshakeMessageUtils
import org.fossify.messages.extensions.reassemblyUtils
import org.fossify.messages.extensions.shoutMessagePartsDB
import org.fossify.messages.extensions.shoutsDB
import org.fossify.messages.models.Message
import org.fossify.messages.models.shout.Shout
import org.fossify.messages.models.shout.ShoutTransportMeta
import org.gisa.shout.Constants
import org.gisa.shout.UtilMisc
import org.gisa.shout.models.ShoutMessageCompletionStatus
import org.gisa.shout.models.ShoutMessagePart
import org.gisa.shout.services.encryption.KeyUtils

typealias BufferId = Int
typealias Ciphertext = String
typealias ThreadId = Long


typealias SendableShoutString = String

enum class ShoutMediaType {
    TEXT_COMPRESSED,
    TEXT_UNCOMPRESSED,
    DATA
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
 * TODO: Any other questions about whether the Shout protocol is changing.
 */

class DecodingUtils(val context: Context) {
    private val messagePartsDb = context.shoutMessagePartsDB
    private val shoutsDb = context.shoutsDB
    private val reassemblyUtils = context.reassemblyUtils
    private val encryptionUtils = context.encryptionUtils
    private val decryptedMessageUtils = context.decryptedMessageUtils
    private val contentMessageUtils = context.textMessageUtils
    private val dataMessageUtils = context.dataMessageUtils
    private val handshakeMessageUtils = context.handshakeMessageUtils
    private val errorMessageUtils = context.errorMessageUtils

    fun Message.seemsLikeShoutMessage(): Boolean {
        return SHOUT_METADATA_REGEX.containsMatchIn(this.body)
    }

    fun Message.getShoutTransportMeta(): ShoutTransportMeta? {
        // TODO: Use ShoutMeta in MessagePart for typesafety in parsing.
        return getTransportMetaFromBody(body)
    }

    // TODO: Placeholder stuff

    fun decode(message: Message, threadId: ThreadId) {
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


        val bufferId = newMessagePart.bufferId // Parent ID for the set of all parts we are trying to reassemble
        var completionState: ShoutMessageCompletionStatus? = null

        if (newMessagePart.potentiallyCompletesShoutMessage()) {
            completionState = getCompletionStatus(bufferId)
        }

        when (completionState) {
            ShoutMessageCompletionStatus.COMPLETE -> handleCompleteMessage(transportMeta, threadId)
            is ShoutMessageCompletionStatus.INCOMPLETE_FINISHED_WITH_MISSING_PARTS -> handleIncompleteMessage(bufferId)
            is ShoutMessageCompletionStatus.INCOMPLETE_NO_TERMINAL_YET -> return // Still waiting for remaining parts
            else -> { return }
        }
    }

    private fun handleIncompleteMessage(bufferId: BufferId) {
        // TODO: Any other steps here
        requestAnyMissingMessageParts(bufferId)
    }

    private fun requestAnyMissingMessageParts(bufferId: BufferId) {
        TODO("Retry protocol not yet implemented")
    }

    private fun getCompletionStatus(bufferId: BufferId): ShoutMessageCompletionStatus {
        return reassemblyUtils.checkForCompletion(bufferId)
    }

    // TODO: Move implementation details into ShoutTransportMeta
    private fun getTransportMetaFromBody(body: String): ShoutTransportMeta {
        return ShoutTransportMeta.fromString(body.substring(0, POS_METADATA_FINISHES))
    }

    // TODO: Clarify if this is just one block of ciphertext or reassembled.
    private fun getCiphertextFromBody(body: String): Ciphertext {
        return body.substring(POS_BODY_STARTS, body.length)
    }

    // TODO: Implement the same encoding on the other end.

    private fun handleCompleteMessage(meta: ShoutTransportMeta, threadId: ThreadId) {
        try {
            // At this point we are reassembling something that is still encrypted and sandwiched between nonce, auth tag.

            val completeEncryptedString = reassemblyUtils.reassembleEncryptedStringFromParts(meta.bufferId) ?: throw Error("Could not reassemble string")
            val allEncryptedBytes: ByteArray = Base64.decode(completeEncryptedString, NO_WRAP)
            val bytesMinusNonce = allEncryptedBytes.drop(12)
            val messageAuth = bytesMinusNonce.takeLast(16)  // TODO: Feed this into the double ratchet?
            val remainingBytes = bytesMinusNonce.dropLast(16)
            val ciphertext = remainingBytes.toByteArray()
            val decryptedString = encryptionUtils.decryptWithSecret(ciphertext, threadId)


            decryptedMessageUtils.handleFreshlyDecryptedMessage(decryptedString, threadId)

        } catch (e: Exception) {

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
            date = UtilMisc.timestamp().toInt(),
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

        val bufferId = UtilMisc.hexToInt(smsBodyText.substring(1, 3))
        val index = UtilMisc.hexToInt(smsBodyText.substring(3, 6))

        val cleanEncoded = smsBodyText.replace(Constants.METADATA_REGEX.toRegex(), "")
        val concludesMessage = smsBodyText.contains(Constants.END_SYMBOL)
        val ts = UtilMisc.timestamp()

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
