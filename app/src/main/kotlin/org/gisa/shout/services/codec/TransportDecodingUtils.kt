package org.gisa.shout.services.codec

import android.content.Context
import android.util.Base64
import android.util.Base64.NO_WRAP
import android.util.Log
import org.fossify.messages.extensions.decryptedMessageUtils
import org.fossify.messages.extensions.encryptionUtils
import org.fossify.messages.extensions.incomingHandshakeMessagesUtils
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.reassemblyUtils
import org.fossify.messages.extensions.shoutMessagePartsDB
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.extensions.shoutsDB
import org.fossify.messages.models.Message
import org.fossify.messages.models.shout.Shout
import org.fossify.messages.models.shout.ShoutOngoingStatus
import org.fossify.messages.models.shout.ShoutTransportMeta
import org.fossify.messages.models.shout.ThreadId
import org.gisa.shout.Constants
import org.gisa.shout.UtilMisc
import org.gisa.shout.models.ShoutMessageCompletionStatus
import org.gisa.shout.models.ShoutMessagePart
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.services.codec.models.ContentMeta
import org.gisa.shout.services.content.handlers.ShoutSMSCategory

typealias BufferId = Int
typealias Ciphertext = String


typealias SendableShoutString = String



//private val SHOUT_METADATA_REGEX_JUNIT = """^[<>\]*][0-9A-F]{5}"""
private val SHOUT_METADATA_REGEX = Regex("[||\\]][0-9A-F]{5}")
private const val POS_METADATA_FINISHES = 6
private const val POS_BODY_STARTS = 6
private const val SHOUT_PREFIX_LENGTH = 6

/**
 * Shout Utils for common Shout decoding tasks like checking
 * completion status
 *
 *  @property context Application context providing access to DBs.
 *
 */

fun Message.seemsLikeShoutHandshake(): Boolean {
    return try {
        val bytes = Base64.decode(this.body, Base64.NO_WRAP)
        val potentialContentMeta = ContentMeta.decodeAtStartOfBody(bytes)
        val category = potentialContentMeta.category
        category == ShoutSMSCategory.HANDSHAKE
    } catch(e: Exception) {
        false
    }
}

fun Message.seemsLikeShoutMessage(): Boolean {
    try {
        val potentialHeader = body.take(SHOUT_PREFIX_LENGTH)
        val decoded = Base64.decode(potentialHeader, Base64.DEFAULT).toString()

//        if(context != null && Build.VERSION.SDK_INT <= 30) {
//            SHOUT_METADATA_REGEX_JUNIT.toRegex().containsMatchIn(decoded)
//        }
//
        return SHOUT_METADATA_REGEX.containsMatchIn(decoded)
    }
    catch (e: Error) {
        return false
    }
}

// TODO: Handshake messages should be handled in a different routine

class TransportDecodingUtils(private val context: Context) {
    private val messagePartsDb = context.shoutMessagePartsDB
    private val shoutsDb = context.shoutsDB
    private val sessionsDb = context.sessionsDb
    private val reassemblyUtils = context.reassemblyUtils
    private val encryptionUtils = context.encryptionUtils
    private val decryptedMessageUtils = context.decryptedMessageUtils
    private val incomingHandshakeMessagesUtils = context.incomingHandshakeMessagesUtils
    private val loggingUtils = context.loggingUtils





    // Main handler flow for SMS messages that may constitute Shout message parts
    // TODO: Handle handshake messages separately

    suspend fun handleInShoutDecoder(message: Message, phoneNumber: String, threadId: ThreadId) {
        try {
            val transportMeta = getTransportMetaFromBody(message.body) ?: throw Exception("Could not retrieve transport meta from SMS message body.")
            val index = transportMeta.segmentIndex

            val newMessagePart = messageToMessagePart(message) ?: throw Exception("Trouble creating a message part")
            messagePartsDb.insertOrUpdate(newMessagePart)

            val parentId = newMessagePart.parentId // Parent ID for the set of all parts we are trying to reassemble
            var completionState: ShoutMessageCompletionStatus? = null

            if (newMessagePart.potentiallyCompletesShoutMessage()) {
                completionState = getCompletionStatus(parentId)
            }

            val session = sessionsDb.getShoutSessionWithPhoneNumber(phoneNumber)

            Log.d("SHOUT", "Part $index came in of parent message $parentId. Status: ${completionState.toString()}")

            when (completionState) {
                ShoutMessageCompletionStatus.CompleteStatus -> decodeMessageUsingShoutTransportMeta(transportMeta, phoneNumber, session?.id, threadId)
                is ShoutMessageCompletionStatus.IncompleteFinishedWithMissingParts -> handleIncompleteMessage(parentId)
                is ShoutMessageCompletionStatus.IncompleteStillAwaitingFinishMarkerStatus -> return // Still waiting for remaining parts
                else -> { return }
            }
        } catch(e: Exception) {
            val errText = e.message ?: "Something went wrong in decoding this message."

            loggingUtils.logShoutProblem(errText)
            loggingUtils.logShoutProblem("Message from $phoneNumber was: $message")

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
        val completionState = reassemblyUtils.checkForCompletion(bufferId)
        return completionState
    }

    // TODO: Move implementation details into ShoutTransportMeta
    fun getTransportMetaFromBody(body: String): ShoutTransportMeta? {
        return ShoutTransportMeta.fromString(body.substring(0, POS_METADATA_FINISHES))
    }

    // TODO: Implement the same encoding on the other end.

    private suspend fun decodeMessageUsingShoutTransportMeta(meta: ShoutTransportMeta, phoneNumber: String, sessionId: ShoutSessionId?, threadId: ThreadId) {
        try {
            val completePayloadString = reassemblyUtils.reassemblePayloadStringFromParts(meta.bufferId) ?: throw Error("Could not reassemble string")
            deletePartsWeUsedToAssemblePayload(meta.bufferId)

            if (sessionId == null) {
                throw Error("We received an encrypted message but had no session ID available to decrypt with")
            }
            val decryptedBytes = decryptReassembledString(completePayloadString, sessionId, phoneNumber)
            decryptedMessageUtils.handleFreshlyDecryptedMessage(decryptedBytes, phoneNumber, threadId, sessionId)

        }
        catch(e: Error) {
            throw e
        }
    }

    fun decryptReassembledString(completeEncryptedString: String, sessionId: ShoutSessionId, address: String): ByteArray {
        val allEncryptedBytes = Base64.decode(completeEncryptedString, NO_WRAP)

        // TODO: Reinstate nonce and auth, we've disabled those for testing.

//        val bytesMinusNonce = allEncryptedBytes.drop(MESSAGE_NONCE_LENGTH)
//        val messageAuth = bytesMinusNonce.takeLast(MESSAGE_AUTH_LENGTH).toByteArray()
//        doStuffWithMessageAuth(messageAuth)
//        val remainingBytes = bytesMinusNonce.dropLast(MESSAGE_AUTH_LENGTH)

        val ciphertext = allEncryptedBytes

        val decryptedBytes = encryptionUtils.decrypt(ciphertext, address)
        return decryptedBytes.bytes
    }

    private fun doStuffWithMessageAuth(auth: ByteArray) {
        // TODO: Feed this into the double ratchet or perform whatever other needed authentication.
    }

    // Creates blank initial message. Used in testing and message completion checks.
    private fun createPlaceholder(phone: String, numParts: Int) {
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
            sessionId = TODO(),
            bufferId = TODO()
        )
        shoutsDb.insertOrUpdate(newPlaceholderShout)
    }

    fun messageToMessagePart(message: Message): ShoutMessagePart? {
        val smsBodyText = message.body
        return bodyTextToMessagePart(smsBodyText, message)
    }

    private fun deletePartsWeUsedToAssemblePayload(bufferId: BufferId) {
        messagePartsDb.deleteMessageParts(bufferId)
    }

    fun bodyTextToMessagePart(body: String, message: Message?, phoneNumber: String? = null): ShoutMessagePart? {
        val shoutTransportMeta = ShoutTransportMeta.fromString(body) ?: return null

        val bufferId = shoutTransportMeta.bufferId
        val index = shoutTransportMeta.segmentIndex
        val concludesMessage = shoutTransportMeta.ongoingStatus == ShoutOngoingStatus.MESSAGE_CONCLUDES
        val isResend = shoutTransportMeta.isResend

        // TODO: Make sure this completely strips the body of transport-level metadata
        val regex = Constants.METADATA_REGEX.toRegex()
        val remainingSmsText = body.replace(regex, "")

        val ts = UtilMisc.timestamp()

        val newPart = ShoutMessagePart(
            parentId = bufferId,
            index = index,
            concludesMessage = concludesMessage,
            timestamp = ts,
            content = remainingSmsText,
            direction = Constants.MESSAGE_DIRECTION_INCOMING,
            phone = phoneNumber,
            isResend = isResend
        )
        return newPart
    }

}
