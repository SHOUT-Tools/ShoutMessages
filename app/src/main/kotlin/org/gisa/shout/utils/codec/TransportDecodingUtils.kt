package org.gisa.shout.utils.codec

import android.content.Context
import android.util.Base64
import android.util.Base64.NO_WRAP
import org.fossify.messages.extensions.decryptedMessageUtils
import org.fossify.messages.extensions.deleteMessage
import org.fossify.messages.extensions.encryptionUtils
import org.fossify.messages.extensions.incomingHandshakeMessagesUtils
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.missingSegmentsUtils
import org.fossify.messages.extensions.reassemblyUtils
import org.fossify.messages.extensions.resendUtils
import org.fossify.messages.extensions.shoutMessageSegmentsDb
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.extensions.shoutMessageBufferDB
import org.fossify.messages.models.Message
import org.gisa.shout.models.ShoutOngoingStatus
import org.gisa.shout.models.ShoutTransportMeta
import org.gisa.shout.models.ThreadId
import org.gisa.shout.MESSAGE_DIRECTION_INCOMING
import org.gisa.shout.models.ShoutIncomingMessageBuffer
import org.gisa.shout.models.ShoutMessageCompletionStatus
import org.gisa.shout.models.ShoutMessageSegment
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.utils.misc.Timestamp

typealias ParentMessageId = Int
typealias ParentId = Int

typealias Ciphertext = String

typealias SendableShoutString = String


const val SHOUT_PREFIX_BYTES_LENGTH = 5
const val SHOUT_PREFIX_LENGTH_DEPRECATED = 8

// TODO: Deprecate
private val SHOUT_METADATA_REGEX = Regex("[||\\]][0-9A-F]{$SHOUT_PREFIX_LENGTH_DEPRECATED}")
private const val POS_METADATA_FINISHES = 6
private const val POS_BODY_STARTS = 6
private const val SHOUT_PREFIX_LENGTH_BASE64 = 10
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
    private val messagePartsDb = context.shoutMessageSegmentsDb
    private val bufferDb = context.shoutMessageBufferDB
    private val sessionsDb = context.sessionsDb
    private val reassemblyUtils = context.reassemblyUtils
    private val encryptionUtils = context.encryptionUtils
    private val decryptedMessageUtils = context.decryptedMessageUtils
    private val loggingUtils = context.loggingUtils
    private val missingSegmentsUtils = context.missingSegmentsUtils


    suspend fun handleShoutSMS(message: Message, phoneNumber: String, threadId: ThreadId) {
        try {
            val decodedFromBase64 = Base64.decode(message.body, Base64.NO_WRAP)
            val transportBytes = decodedFromBase64.take(SHOUT_PREFIX_LENGTH_DEPRECATED).toByteArray()

            // Is it all encoded in base64? It is right?

            val transportMeta = ShoutTransportMeta.fromBytes(transportBytes) ?: throw Exception("Could not retrieve transport meta from SMS message body.")

            val messagePayload = getMessagePayloadFromBody(message.body)
            val newMessageSegment = createMessageSegment(transportMeta, messagePayload, phoneNumber) ?: throw Exception("Trouble creating a message part")

            if (!isDuplicate(newMessageSegment)) {
                messagePartsDb.insertOrUpdate(newMessageSegment)
            }
            else {
                return
            }

            val parentId = newMessageSegment.parentId
            var completionState: ShoutMessageCompletionStatus? = null
            var buffer: ShoutIncomingMessageBuffer? = null

            if (shouldCreateMessageBuffer(newMessageSegment)) {
                buffer = createMessageBuffer(newMessageSegment)
            }
            else {
                buffer = bufferDb.getBuffer(newMessageSegment.parentId)
                updateMessageBufferBecauseSuccessivePartCameIn(newMessageSegment)
            }

            require(buffer != null) { throw Exception("Could not get needed buffer") }

            if (newMessageSegment.concludesMessage || buffer.hasConcluded) {
                completionState = getCompletionStatus(parentId)
            }

            deleteDecodedSMSMessage(message)
            val session = sessionsDb.getShoutSessionWithPhoneNumber(phoneNumber)

            when (completionState) {
                ShoutMessageCompletionStatus.CompleteStatus -> {
                    deleteBufferBecauseReassemblyIsComplete(parentId)
                    decodeMessageUsingShoutTransportMeta(transportMeta, phoneNumber, session?.id, threadId)
                }
                is ShoutMessageCompletionStatus.IncompleteFinishedWithMissingParts -> {
                    handleIncompleteMessage(parentId, completionState.missingPartsIndices)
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

    private suspend fun handleIncompleteMessage(bufferId: ParentMessageId, missingIndices: List<Int>) {
        missingSegmentsUtils.requestMissingSegments(bufferId, missingIndices)
    }

    private fun getCompletionStatus(bufferId: ParentMessageId): ShoutMessageCompletionStatus {
        val completionState = reassemblyUtils.checkForCompletion(bufferId)
        return completionState
    }

    private suspend fun decodeMessageUsingShoutTransportMeta(meta: ShoutTransportMeta, phoneNumber: String, sessionId: ShoutSessionId?, threadId: ThreadId) {
        try {
            val completePayloadString = reassemblyUtils.reassemblePayloadStringFromParts(meta.parentMessageId) ?: throw Error("Could not reassemble string")
            deletePartsWeUsedToAssemblePayload(meta.parentMessageId)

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
    
    private suspend fun createMessageBuffer(messageSegment: ShoutMessageSegment): ShoutIncomingMessageBuffer {
        val newBuffer = messageSegment.toBuffer()
        bufferDb.insertOrUpdate(newBuffer)
        return newBuffer
    }

    private suspend fun updateMessageBufferBecauseSuccessivePartCameIn(newSegment: ShoutMessageSegment) {
        val oldBuffer = bufferDb.getBuffer(newSegment.parentId)
        oldBuffer?.also {
            it.latestPartReceivedMs = Timestamp.inMs()
            it.numPartsReceived += 1

            if (newSegment.concludesMessage) {
                it.hasConcluded = true
            }

            bufferDb.insertOrUpdate(it)
        } ?: throw Error("Couldn't find existing message buffer for arriving part")
    }


    private suspend fun deleteBufferBecauseReassemblyIsComplete(bufferId: ParentMessageId) {
        bufferDb.deleteShoutMessageBuffer(bufferId)
    }

    private fun deletePartsWeUsedToAssemblePayload(bufferId: ParentMessageId) {
        messagePartsDb.deleteIncomingMessageSegments(bufferId)
    }

    fun createMessageSegment(transportMeta: ShoutTransportMeta, payloadText: String, phoneNumber: String): ShoutMessageSegment {
        val bufferId = transportMeta.parentMessageId
        val index = transportMeta.segmentIndex
        val concludesMessage = transportMeta.ongoingStatus == ShoutOngoingStatus.MESSAGE_CONCLUDES

        val newPart = ShoutMessageSegment(
            parentId = bufferId,
            index = index,
            concludesMessage = concludesMessage,
            timestampMs = Timestamp.inMs(),
            content = payloadText,
            direction = MESSAGE_DIRECTION_INCOMING,
            phone = phoneNumber
        )
        return newPart
    }

    private fun getMessagePayloadFromBody(body: String): String {
        return body.substring(SHOUT_PREFIX_LENGTH_BASE64)
    }

    suspend fun deleteDecodedSMSMessage(message: Message) {
        context.deleteMessage(message.id, false)
    }

    suspend fun isDuplicate(newMessagePart: ShoutMessageSegment): Boolean {
        val partWeAlreadyHave = messagePartsDb.getIncomingMessageSegment(newMessagePart.parentId, newMessagePart.index)
        partWeAlreadyHave?.also {
            return true
        }
        return false
    }

    private suspend fun shouldCreateMessageBuffer(newMessagePart: ShoutMessageSegment): Boolean {
        val alreadyExistingMessageBuffer = bufferDb.getBuffer(newMessagePart.parentId)
        if (alreadyExistingMessageBuffer != null) {
            return false
        }
        if (newMessagePart.warrantsNewMessageBuffer()) {
            return true
        }
        return false
    }


}
