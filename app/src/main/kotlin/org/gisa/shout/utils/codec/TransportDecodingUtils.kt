package org.gisa.shout.utils.codec

import android.content.Context
import android.util.Base64
import android.util.Base64.NO_WRAP
import org.fossify.messages.extensions.decryptedMessageUtils
import org.fossify.messages.extensions.deleteMessage
import org.fossify.messages.extensions.encryptionUtils
import org.fossify.messages.extensions.incomingHandshakeMessagesUtils
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.missingPartsUtils
import org.fossify.messages.extensions.reassemblyUtils
import org.fossify.messages.extensions.resendUtils
import org.fossify.messages.extensions.shoutMessagePartsDB
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.extensions.shoutMessageBufferDB
import org.fossify.messages.models.Message
import org.fossify.messages.models.shout.ShoutOngoingStatus
import org.fossify.messages.models.shout.ShoutTransportMeta
import org.fossify.messages.models.shout.ThreadId
import org.gisa.shout.Constants
import org.gisa.shout.models.ShoutMessageCompletionStatus
import org.gisa.shout.models.ShoutMessagePart
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.utils.misc.TimeUtils

typealias BufferId = Int
typealias Ciphertext = String
typealias SendableShoutString = String


private val SHOUT_METADATA_REGEX = Regex("[||\\]][0-9A-F]{5}")
private const val POS_METADATA_FINISHES = 6
private const val POS_BODY_STARTS = 6
private const val SHOUT_PREFIX_LENGTH = 6
private const val SHOUT_PREFIX_LENGTH_BASE64 = 8
private const val SHOUT_HANDSHAKE_IDENTIFIER_LENGTH = 1


/**
 * Shout Utils for common Shout decoding tasks like checking
 * completion status
 *
 *  @property context Application context providing access to DBs.
 *
 */

fun Message.seemsLikeResendRequest(context: Context): Boolean {
    return context.resendUtils.isResendRequest(this.body)
}

fun Message.seemsLikeShoutHandshake(context: Context): Boolean {
    return context.incomingHandshakeMessagesUtils.isShoutHandshake(this.body)
}

fun Message.seemsLikeShoutMessage(): Boolean {
    try {
        val potentialHeader = body.take(SHOUT_PREFIX_LENGTH_BASE64)
        val decodedBytes = Base64.decode(potentialHeader, NO_WRAP)
        val decodedText = String(decodedBytes, Charsets.UTF_8)
        return SHOUT_METADATA_REGEX.containsMatchIn(decodedText)
    }
    catch (e: Error) {
        return false
    }
}


class TransportDecodingUtils(private val context: Context) {
    private val messagePartsDb = context.shoutMessagePartsDB
    private val bufferDb = context.shoutMessageBufferDB
    private val sessionsDb = context.sessionsDb
    private val reassemblyUtils = context.reassemblyUtils
    private val encryptionUtils = context.encryptionUtils
    private val decryptedMessageUtils = context.decryptedMessageUtils
    private val loggingUtils = context.loggingUtils
    private val missingSomethingUtils = context.missingPartsUtils



    // Main handler flow for SMS messages that may constitute Shout message parts

    suspend fun handleShoutSMS(message: Message, phoneNumber: String, threadId: ThreadId) {
        try {
            val transportMeta = getTransportMetaFromBody(message.body) ?: throw Exception("Could not retrieve transport meta from SMS message body.")
            val messagePayload = getMessagePayloadFromBody(message.body)

            val newMessagePart = createMessagePart(transportMeta, messagePayload, phoneNumber) ?: throw Exception("Trouble creating a message part")
            if (!isDuplicate(newMessagePart)) {
                messagePartsDb.insertOrUpdate(newMessagePart)
            }
            else {
                return
            }

            val bufferId = newMessagePart.bufferId // Parent ID for the set of all parts we are trying to reassemble
            var completionState: ShoutMessageCompletionStatus? = null

            if (shouldCreateMessageBuffer(newMessagePart)) {
                createMessageBuffer(newMessagePart)
            }
            else {
                updateMessageBufferBecauseSuccessivePartCameIn(newMessagePart.bufferId)
            }

            if (newMessagePart.potentiallyCompletesShoutMessage()) {
                completionState = getCompletionStatus(bufferId)
            }

            deleteDecodedSMSMessage(message)
            val session = sessionsDb.getShoutSessionWithPhoneNumber(phoneNumber)

            when (completionState) {
                ShoutMessageCompletionStatus.CompleteStatus -> {
                    deleteBufferBecauseReassemblyIsComplete(bufferId)
                    decodeMessageUsingShoutTransportMeta(transportMeta, phoneNumber, session?.id, threadId)
                }
                is ShoutMessageCompletionStatus.IncompleteFinishedWithMissingParts -> {
                    handleIncompleteMessage(bufferId, completionState.missingPartsIndices)
                }
                is ShoutMessageCompletionStatus.IncompleteStillAwaitingFinishMarkerStatus -> return // Still waiting for remaining parts
                else -> { return }
            }
        } catch(e: Exception) {
            val errText = e.message ?: "Something went wrong in decoding this message."

            loggingUtils.log(errText)
            loggingUtils.log("Message from $phoneNumber was: $message")
        }
    }

    private suspend fun handleIncompleteMessage(bufferId: BufferId, missingIndices: List<Int>) {
        missingSomethingUtils.requestMissingSegments(bufferId, missingIndices)
    }

    private fun getCompletionStatus(bufferId: BufferId): ShoutMessageCompletionStatus {
        val completionState = reassemblyUtils.checkForCompletion(bufferId)
        return completionState
    }

    // TODO: Move implementation details into ShoutTransportMeta
    fun getTransportMetaFromBody(body: String): ShoutTransportMeta? {
        val transportPrefix = body.take(SHOUT_PREFIX_LENGTH_BASE64)
        val decoded = Base64.decode(transportPrefix, NO_WRAP)
        val ascii = String(decoded)

        return ShoutTransportMeta.fromString(ascii)
    }

    private suspend fun decodeMessageUsingShoutTransportMeta(meta: ShoutTransportMeta, phoneNumber: String, sessionId: ShoutSessionId?, threadId: ThreadId) {
        try {
            val completePayloadString = reassemblyUtils.reassemblePayloadStringFromParts(meta.bufferId) ?: throw Error("Could not reassemble string")
            deletePartsWeUsedToAssemblePayload(meta.bufferId)

            require(sessionId != null) { "We received an encrypted message but had no session ID available to decrypt with" }

            val decryptedBytes = decryptReassembledString(completePayloadString, sessionId, phoneNumber)
            decryptedMessageUtils.handleFreshlyDecryptedMessage(decryptedBytes, phoneNumber)

        }
        catch(e: Error) {
            throw e
        }
    }

    fun decryptReassembledString(completeEncryptedString: String, sessionId: ShoutSessionId, address: String): ByteArray {
        val allEncryptedBytes = Base64.decode(completeEncryptedString, NO_WRAP)
        val decryptedBytes = encryptionUtils.decrypt(allEncryptedBytes, address)
        return decryptedBytes.bytes
    }

    // Creates buffer used for keeping track of reassembly process
    
    private suspend fun createMessageBuffer(messagePart: ShoutMessagePart) {
        bufferDb.insertOrUpdate(messagePart.toBuffer())
    }

    private suspend fun updateMessageBufferBecauseSuccessivePartCameIn(bufferId: BufferId) {
        val oldBuffer = bufferDb.getBuffer(bufferId)
        oldBuffer?.also {
            it.timeLatestPartReceived = TimeUtils.getTimestampNow().toInt()
            it.numPartsReceived += 1
            bufferDb.insertOrUpdate(it)
        } ?: throw Error("Couldn't find existing message buffer for arriving part")
    }


    private suspend fun deleteBufferBecauseReassemblyIsComplete(bufferId: BufferId) {
        bufferDb.deleteShoutMessageBuffer(bufferId)
    }

    private fun deletePartsWeUsedToAssemblePayload(bufferId: BufferId) {
        messagePartsDb.deleteMessageParts(bufferId)
    }

    fun createMessagePart(transportMeta: ShoutTransportMeta, payloadText: String, phoneNumber: String): ShoutMessagePart {
        val bufferId = transportMeta.bufferId
        val index = transportMeta.segmentIndex
        val concludesMessage = transportMeta.ongoingStatus == ShoutOngoingStatus.MESSAGE_CONCLUDES
        val isResend = transportMeta.isResend

        val newPart = ShoutMessagePart(
            bufferId = bufferId,
            index = index,
            concludesMessage = concludesMessage,
            timestamp = TimeUtils.getTimestampNow(),
            content = payloadText,
            direction = Constants.MESSAGE_DIRECTION_INCOMING,
            phone = phoneNumber,
            isResend = isResend
        )
        return newPart
    }

    private fun getMessagePayloadFromBody(body: String): String {
        return body.substring(SHOUT_PREFIX_LENGTH_BASE64)
    }

    suspend fun deleteDecodedSMSMessage(message: Message) {
        context.deleteMessage(message.id, false)
    }

    suspend fun isDuplicate(newMessagePart: ShoutMessagePart): Boolean {
        val partWeAlreadyHave = messagePartsDb.getMessagePart(newMessagePart.bufferId, newMessagePart.index)
        partWeAlreadyHave?.also {
            return true
        }
        return false
    }

    private suspend fun shouldCreateMessageBuffer(newMessagePart: ShoutMessagePart): Boolean {
        val alreadyExistingMessageBuffer = bufferDb.getBuffer(newMessagePart.bufferId)
        if (alreadyExistingMessageBuffer != null) {
            return false
        }
        if (newMessagePart.warrantsNewMessageBuffer()) {
            return true
        }
        return false
    }

}
