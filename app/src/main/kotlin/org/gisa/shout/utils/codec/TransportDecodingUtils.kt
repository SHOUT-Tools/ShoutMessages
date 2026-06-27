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
import org.fossify.messages.extensions.reassemblyProjectDb
import org.fossify.messages.extensions.reassemblyUtils
import org.fossify.messages.extensions.resendUtils
import org.fossify.messages.extensions.shoutMessageSegmentsDb
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.models.Message
import org.gisa.shout.models.ShoutOngoingStatus
import org.gisa.shout.models.ShoutTransportMeta
import org.gisa.shout.MESSAGE_DIRECTION_INCOMING
import org.gisa.shout.models.ShoutMessageReassemblyBuffer
import org.gisa.shout.models.ShoutMessageCompletionStatus
import org.gisa.shout.models.ShoutMessageSegment
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.utils.misc.Timestamp

typealias BufferId = Long
typealias MessageIdentityId = Int
typealias Ciphertext = String
typealias SendableShoutString = String


const val SHOUT_PREFIX_BYTES_LENGTH = 5


class TransportDecodingUtils(private val context: Context) {
    private val messageSegmentsDb = context.shoutMessageSegmentsDb
    private val sessionsDb = context.sessionsDb
    private val reassemblyProjectDb = context.reassemblyProjectDb
    private val reassemblyUtils = context.reassemblyUtils
    private val encryptionUtils = context.encryptionUtils
    private val decryptedMessageUtils = context.decryptedMessageUtils
    private val loggingUtils = context.loggingUtils
    private val missingSegmentsUtils = context.missingSegmentsUtils


    suspend fun handleShoutSMS(message: Message, phoneNumber: String) {
        try {
            val decodedFromBase64 = Base64.decode(message.body, NO_WRAP)
            val transportBytes = decodedFromBase64.take(SHOUT_PREFIX_BYTES_LENGTH).toByteArray()
            val transportMeta = ShoutTransportMeta.fromBytes(transportBytes) ?: throw Exception("Could not retrieve transport meta from SMS message body.")
            val payloadBytes = decodedFromBase64.drop(SHOUT_PREFIX_BYTES_LENGTH).toByteArray()
            val payloadBytesBase64 = Base64.encodeToString(payloadBytes, NO_WRAP)

            val newSegment = createMessageSegment(transportMeta, payloadBytesBase64, phoneNumber)
            handleNewSegment(newSegment, transportMeta, message)
        } catch (e: Exception) {
            val errText = e.message ?: "Something went wrong in decoding this message."

            loggingUtils.log(errText)
            loggingUtils.log("Message from $phoneNumber was: $message")
        }
    }

    private suspend fun handleNewSegment(newSegment: ShoutMessageSegment, transportMeta: ShoutTransportMeta, message: Message) {
        if (isDuplicate(newSegment)) { return }

        newSegment.reassemblyBufferId = assignReassemblyBufferIfNeeded(newSegment)
        val insert = messageSegmentsDb.insertOrUpdate(newSegment)

        if (insert != null && insert < 0) {
            throw Error("Trouble inserting Shout message segment")
        }

        var reassemblyBuffer: ShoutMessageReassemblyBuffer? = null
        newSegment.reassemblyBufferId?.also {
            reassemblyBuffer = reassemblyProjectDb.getBufferById(it)
        }

        if (newSegment.continuesOngoingSequence) {
            updateMessageBufferBecauseSuccessivePartCameIn(newSegment)
        }

        var completionState: ShoutMessageCompletionStatus? = null
        if (shouldCheckForCompletion(newSegment, reassemblyBuffer)) {
            completionState = checkDBForCompleteSetOfSegments(newSegment)
        }

        deleteDecodedSMSMessage(message)

        if (completionState == null) {
            // We didn't need to check
            return
        }

        val session = sessionsDb.getShoutSessionWithPhoneNumber(newSegment.phoneNumber)

        when (completionState) {
            ShoutMessageCompletionStatus.CompleteStatus -> {
                decodeMessageUsingShoutTransportMeta(transportMeta, newSegment.phoneNumber, session?.id, reassemblyBuffer?.id)
            }
            is ShoutMessageCompletionStatus.IncompleteFinishedWithMissingParts -> {
                handleIncompleteMessage(newSegment, completionState.missingPartsIndices)
            }
            is ShoutMessageCompletionStatus.IncompleteStillAwaitingFinishMarkerStatus -> return // Still waiting for remaining parts
         }
    }

    private suspend fun assignReassemblyBufferIfNeeded(newSegment: ShoutMessageSegment): BufferId? {
        if (newSegment.isStartOfOngoingSequence) {
            val reassemblyManagerId = insertMessageBuffer(newSegment)
            return reassemblyManagerId
        }
        if (newSegment.continuesOngoingSequence) {
            reassemblyProjectDb.getReassemblyBufferFromMessageIdentifierId(newSegment.messageIdentityId, newSegment.phoneNumber)?.also {
                return it.id
            }
        }
        else {
            return null
        }
        return null
    }



    private fun shouldCheckForCompletion(segment: ShoutMessageSegment, reassemblyBuffer: ShoutMessageReassemblyBuffer?): Boolean {
        if (segment.concludesMessage) { return true }
        if (reassemblyBuffer == null) { return false }

        if (reassemblyBuffer.hasConcluded) {
            return true
        }
        return false
    }

    private suspend fun handleIncompleteMessage(segment: ShoutMessageSegment, missingIndices: List<Int>) {
        segment.reassemblyBufferId?.also {
            missingSegmentsUtils.requestMissingSegments(it, missingIndices)
        }
    }

    private suspend fun checkDBForCompleteSetOfSegments(newSegment: ShoutMessageSegment): ShoutMessageCompletionStatus {
        val completionState = reassemblyUtils.checkForCompletion(newSegment)
        return completionState
    }

    private suspend fun decodeMessageUsingShoutTransportMeta(meta: ShoutTransportMeta, phoneNumber: String, sessionId: ShoutSessionId?, bufferId: BufferId?) {
        try {
            val completePayloadString = reassemblyUtils.reassemblePayloadStringFromParts(meta.messageIdentityId, phoneNumber) ?: throw Error("Could not reassemble string")

            require(sessionId != null) { "We received an encrypted message but had no session ID available to decrypt with" }

            val decryptedBytes = decryptReassembledString(completePayloadString, phoneNumber)
            decryptedMessageUtils.handleFreshlyDecryptedMessage(decryptedBytes, phoneNumber)
            deleteAllMessageDataBecauseAssemblyIsComplete(meta.messageIdentityId, phoneNumber, bufferId)

        }
        catch(e: Exception) {
            throw e
        }
    }

    fun decryptReassembledString(completeEncryptedString: String, address: String): ByteArray {
        val allEncryptedBytes = Base64.decode(completeEncryptedString, NO_WRAP)
        val decryptedBytes = encryptionUtils.decryptMessage(allEncryptedBytes, address)
        return decryptedBytes.bytes
    }

    // Creates buffer used for keeping track of reassembly process
    
    private suspend fun insertMessageBuffer(messageSegment: ShoutMessageSegment): Long? {
        val newBuffer = messageSegment.toReassemblyBuffer()
        return reassemblyProjectDb.insertOrUpdate(newBuffer)
    }

    private suspend fun updateMessageBufferBecauseSuccessivePartCameIn(newSegment: ShoutMessageSegment) {
        require(newSegment.reassemblyBufferId != null) { "Needed buffer ID to update reassembly progress, couldn't find it" }

        val oldBuffer = reassemblyProjectDb.getBufferById(newSegment.reassemblyBufferId!!)
        oldBuffer.latestPartReceivedMs = Timestamp.inMs()
        oldBuffer.numPartsReceived += 1

        if (newSegment.concludesMessage) {
            oldBuffer.hasConcluded = true
        }

        reassemblyProjectDb.insertOrUpdate(oldBuffer)
    }

    private suspend fun deleteAllMessageDataBecauseAssemblyIsComplete(parentId: MessageIdentityId, phoneNumber: String, bufferId: BufferId?) {
        bufferId?.also {
            reassemblyProjectDb.deleteShoutMessageBuffer(bufferId) // And cascade-delete the segments
        }
        messageSegmentsDb.deleteIncomingMessageSegments(parentId, phoneNumber)
    }

    fun createMessageSegment(transportMeta: ShoutTransportMeta, payloadText: String, phoneNumber: String): ShoutMessageSegment {
        val messageIdentityId = transportMeta.messageIdentityId
        val index = transportMeta.segmentIndex
        val concludesMessage = transportMeta.ongoingStatus == ShoutOngoingStatus.MESSAGE_CONCLUDES

        val newSegment = ShoutMessageSegment(
            messageIdentityId = messageIdentityId,
            index = index,
            concludesMessage = concludesMessage,
            timestampArrivedMs = Timestamp.inMs(),
            content = payloadText,
            direction = MESSAGE_DIRECTION_INCOMING,
            phoneNumber = phoneNumber,
            reassemblyBufferId = null
        )
        return newSegment
    }

    fun deleteDecodedSMSMessage(message: Message) {
        context.deleteMessage(message.id, false)
    }

    suspend fun isDuplicate(newSegment: ShoutMessageSegment): Boolean {
        val partWeAlreadyHave = messageSegmentsDb.getIncomingMessageSegment(newSegment.messageIdentityId, newSegment.index, newSegment.phoneNumber)
        partWeAlreadyHave?.also {
            return true
        }
        return false
    }


}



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
