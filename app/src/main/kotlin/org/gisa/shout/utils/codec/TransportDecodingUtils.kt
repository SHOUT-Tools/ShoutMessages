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
import org.gisa.shout.models.ShoutMessageReassemblyBuffer
import org.gisa.shout.models.ShoutMessageCompletionStatus
import org.gisa.shout.models.ShoutMessageSegment
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.utils.misc.Timestamp

typealias BufferId = Long
typealias ParentMessageId = Int
typealias ParentId = Int
typealias Ciphertext = String
typealias SendableShoutString = String


const val SHOUT_PREFIX_BYTES_LENGTH = 5



fun Message.seemsLikeResendRequest(context: Context): Boolean {
    return context.resendUtils.isResendRequest(this.body)
}

fun Message.seemsLikeShoutHandshake(context: Context): Boolean {
    return context.incomingHandshakeMessagesUtils.isShoutHandshake(this.body)
}

fun Message.seemsLikeShoutMessage(): Boolean {
    try {
        val receivedBytes = Base64.decode(this.body, NO_WRAP)
        if (receivedBytes.count() > SHOUT_PREFIX_BYTES_LENGTH) {
            val potentialHeader = receivedBytes.take(SHOUT_PREFIX_BYTES_LENGTH).toByteArray()
            val potentialTransportMeta = ShoutTransportMeta.fromBytes(potentialHeader)
            if (potentialTransportMeta != null) {
                return true
            }
        }
        return false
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
            val decodedFromBase64 = Base64.decode(message.body, NO_WRAP)
            val transportBytes = decodedFromBase64.take(SHOUT_PREFIX_BYTES_LENGTH).toByteArray()
            val transportMeta = ShoutTransportMeta.fromBytes(transportBytes) ?: throw Exception("Could not retrieve transport meta from SMS message body.")
            val payloadBytes = decodedFromBase64.drop(SHOUT_PREFIX_BYTES_LENGTH).toByteArray()
            val payloadBytesBase64 = Base64.encodeToString(payloadBytes, NO_WRAP)

            var newSegment = createMessageSegment(transportMeta, payloadBytesBase64, phoneNumber) ?: throw Exception("Trouble creating a message part")

            if ((!isDuplicate(newSegment, phoneNumber)) && shouldCreateMessageReassemblyBuffer(newSegment, phoneNumber)) {
                val reassemblyBufferId = insertMessageBuffer(newSegment)
                newSegment.reassemblyBufferId = reassemblyBufferId
            }

            if (!isDuplicate(newSegment, phoneNumber)) {
                messagePartsDb.insertOrUpdate(newSegment)
            }
            else {
                return
            }

            val parentId = newSegment.parentMessageId
            var completionState: ShoutMessageCompletionStatus? = null

            var buffer: ShoutMessageReassemblyBuffer? = null
            newSegment.reassemblyBufferId?.also {
                buffer = bufferDb.getBufferById(it)
            }

            if (newSegment.index > 0) {
                updateMessageBufferBecauseSuccessivePartCameIn(newSegment)
            }

            if (newSegment.concludesMessage || (buffer != null && buffer.hasConcluded)) {
                completionState = getCompletionStatus(parentId, phoneNumber)
            }

            deleteDecodedSMSMessage(message)
            val session = sessionsDb.getShoutSessionWithPhoneNumber(phoneNumber)

            when (completionState) {
                ShoutMessageCompletionStatus.CompleteStatus -> {
                    deleteAnyBufferBecauseReassemblyIsComplete(newSegment)
                    decodeMessageUsingShoutTransportMeta(transportMeta, phoneNumber, session?.id, threadId)
                }
                is ShoutMessageCompletionStatus.IncompleteFinishedWithMissingParts -> {
                    handleIncompleteMessage(newSegment, completionState.missingPartsIndices)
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

    private suspend fun handleIncompleteMessage(segment: ShoutMessageSegment, missingIndices: List<Int>) {
        segment.reassemblyBufferId?.also {
            missingSegmentsUtils.requestMissingSegments(it, missingIndices)
        }
    }

    private fun getCompletionStatus(parentId: ParentMessageId, phoneNumber: String): ShoutMessageCompletionStatus {
        val completionState = reassemblyUtils.checkForCompletion(parentId, phoneNumber)
        return completionState
    }

    private suspend fun decodeMessageUsingShoutTransportMeta(meta: ShoutTransportMeta, phoneNumber: String, sessionId: ShoutSessionId?, threadId: ThreadId) {
        try {
            val completePayloadString = reassemblyUtils.reassemblePayloadStringFromParts(meta.parentMessageId, phoneNumber) ?: throw Error("Could not reassemble string")
            deleteSegmentsWeUsedToAssemblePayload(meta.parentMessageId, phoneNumber)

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
        val decryptedBytes = encryptionUtils.decryptMessage(allEncryptedBytes, address)
        return decryptedBytes.bytes
    }

    // Creates buffer used for keeping track of reassembly process
    
    private fun insertMessageBuffer(messageSegment: ShoutMessageSegment): Long? {
        val newBuffer = messageSegment.toReassemblyBuffer()
        return bufferDb.insertOrUpdate(newBuffer)

    }

    private fun updateMessageBufferBecauseSuccessivePartCameIn(newSegment: ShoutMessageSegment) {
        require(newSegment.reassemblyBufferId != null) { "Needed buffer ID to update reassembly progress, couldn't find it" }

        val oldBuffer = bufferDb.getBufferById(newSegment.reassemblyBufferId!!)
        oldBuffer.latestPartReceivedMs = Timestamp.inMs()
        oldBuffer.numPartsReceived += 1

        if (newSegment.concludesMessage) {
            oldBuffer.hasConcluded = true
        }

        bufferDb.insertOrUpdate(oldBuffer)
    }


    private fun deleteAnyBufferBecauseReassemblyIsComplete(messageSegment: ShoutMessageSegment) {
        messageSegment.reassemblyBufferId?.also {
            bufferDb.deleteShoutMessageBuffer(it)
        }
    }

    private fun deleteSegmentsWeUsedToAssemblePayload(bufferId: ParentMessageId, phoneNumber: String) {
        messagePartsDb.deleteIncomingMessageSegments(bufferId, phoneNumber)
    }

    fun createMessageSegment(transportMeta: ShoutTransportMeta, payloadText: String, phoneNumber: String): ShoutMessageSegment {
        val parentId = transportMeta.parentMessageId
        val index = transportMeta.segmentIndex
        val concludesMessage = transportMeta.ongoingStatus == ShoutOngoingStatus.MESSAGE_CONCLUDES

        val newSegment = ShoutMessageSegment(
            parentMessageId = parentId,
            index = index,
            concludesMessage = concludesMessage,
            timestampMs = Timestamp.inMs(),
            content = payloadText,
            direction = MESSAGE_DIRECTION_INCOMING,
            phone = phoneNumber,
            reassemblyBufferId = null
        )
        return newSegment
    }

    suspend fun deleteDecodedSMSMessage(message: Message) {
        context.deleteMessage(message.id, false)
    }

    suspend fun isDuplicate(newMessagePart: ShoutMessageSegment, phoneNumber: String): Boolean {
        val partWeAlreadyHave = messagePartsDb.getIncomingMessageSegment(newMessagePart.parentMessageId, newMessagePart.index, phoneNumber)
        partWeAlreadyHave?.also {
            return true
        }
        return false
    }

    private fun shouldCreateMessageReassemblyBuffer(newMessagePart: ShoutMessageSegment, phoneNumber: String): Boolean {
        newMessagePart.reassemblyBufferId?.also {
            return false
        }

        if (newMessagePart.warrantsNewMessageBuffer()) {
            return true
        }
        return false
    }

}
