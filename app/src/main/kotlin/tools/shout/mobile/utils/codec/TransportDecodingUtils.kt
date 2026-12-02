package tools.shout.mobile.utils.codec

import android.content.Context
import android.util.Base64
import android.util.Base64.NO_WRAP
import org.fossify.messages.extensions.decryptedMessageUtils
import org.fossify.messages.extensions.deleteMessage
import org.fossify.messages.extensions.encryptionUtils
import org.fossify.messages.extensions.incomingHandshakeMessagesUtils
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.missingSegmentsUtils
import org.fossify.messages.extensions.buffersDb
import org.fossify.messages.extensions.phoneNumberUtils
import org.fossify.messages.extensions.reassemblyUtils
import org.fossify.messages.extensions.resendUtils
import org.fossify.messages.extensions.shoutMessageSegmentsDb
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.extensions.shoutsDb
import org.fossify.messages.models.Message
import tools.shout.mobile.models.ShoutOngoingStatus
import tools.shout.mobile.models.ShoutTransportMeta
import tools.shout.mobile.MESSAGE_DIRECTION_INCOMING
import tools.shout.mobile.models.SecureMessageBuffer
import tools.shout.mobile.models.ShoutMessageCompletionStatus
import tools.shout.mobile.models.SecureMessageSegment
import tools.shout.mobile.models.SessionId
import tools.shout.mobile.utils.misc.Timestamp

typealias BufferId = Long
typealias MessageId = Int
typealias Ciphertext = String

const val SHOUT_PREFIX_BYTES_LENGTH = 7

class TransportDecodingUtils(private val context: Context) {
    private val messageSegmentsDb = context.shoutMessageSegmentsDb
    private val sessionsDb = context.sessionsDb
    private val buffersDb = context.buffersDb
    private val reassemblyUtils = context.reassemblyUtils
    private val encryptionUtils = context.encryptionUtils
    private val phoneNumberUtils = context.phoneNumberUtils
    private val decryptedMessageUtils = context.decryptedMessageUtils
    private val loggingUtils = context.loggingUtils
    private val shoutUtils = context.shoutsDb
    private val missingSegmentsUtils = context.missingSegmentsUtils

    suspend fun handleShoutSMS(message: Message, phoneNumber: String) {
        try {
            val standardizedPhoneNumber = phoneNumberUtils.standardizeIntoE164(phoneNumber)
            val session = sessionsDb.getSessionWithPhoneNumber(standardizedPhoneNumber)
            if (session == null) {
                loggingUtils.secureLog("Ignoring incoming shout SMS: no session exists for $phoneNumber")
                return
            }

            val decodedFromBase64 = Base64.decode(message.body, NO_WRAP)
            if (decodedFromBase64.size < SHOUT_PREFIX_BYTES_LENGTH) {
                loggingUtils.secureLog("Incoming shout SMS payload too short: ${decodedFromBase64.size} bytes")
                return
            }

            val transportBytes = decodedFromBase64.take(SHOUT_PREFIX_BYTES_LENGTH).toByteArray()
            val transportMeta = ShoutTransportMeta.fromBytes(transportBytes) ?: throw Exception("Could not retrieve transport meta from SMS message body.")
            val payloadBytes = decodedFromBase64.drop(SHOUT_PREFIX_BYTES_LENGTH).toByteArray()
            val payloadBytesBase64 = Base64.encodeToString(payloadBytes, NO_WRAP)

            val newSegment = createMessageSegment(transportMeta, payloadBytesBase64, phoneNumber)
            if (newSegment.isLargeData) {
//                insertPlaceholderShoutForProgress(newSegment) // TODO: Future structural improvement unifies thread types with Shout type
            }
            handleNewSegment(newSegment, transportMeta, message)
        } catch (e: Exception) {
            loggingUtils.secureLog("Error handling incoming shout SMS: ${e.message}")
        }
    }

    private suspend fun handleNewSegment(newSegment: SecureMessageSegment, transportMeta: ShoutTransportMeta, message: Message) {
        if (isDuplicate(newSegment)) { return }

        newSegment.bufferId = assignBuffer(newSegment)
        messageSegmentsDb.insertOrUpdate(newSegment)

        var buffer: SecureMessageBuffer? = null
        newSegment.bufferId?.also {
            buffer = buffersDb.getBufferById(it)
        }

        if (newSegment.continuesOngoingSequence) {
            updateBufferForNewSegment(newSegment)
        }

        val completionState = checkDBForCompleteSetOfSegments(newSegment.messageId, newSegment.phoneNumber)

        val session = sessionsDb.getSessionWithPhoneNumber(newSegment.phoneNumber) ?: throw SecurityException("A segment came in from ${newSegment.phoneNumber} but we have established no encrypted session with them")

        when (completionState) {
            ShoutMessageCompletionStatus.CompleteStatus -> {
                decodeCompletedMessageUsingTransportMeta(transportMeta, newSegment.phoneNumber, session?.id, buffer?.id)
            }
            is ShoutMessageCompletionStatus.IncompleteFinishedWithMissingParts -> {
                handleIncompleteMessage(newSegment, completionState.missingPartsIndices)
            }
            is ShoutMessageCompletionStatus.IncompleteStillAwaitingFinishMarkerStatus -> return // Still waiting for remaining parts
         }
    }

    private suspend fun assignBuffer(newSegment: SecureMessageSegment): BufferId? {
        if (newSegment.isOneAndDone) { return null }

        buffersDb.getBufferByMessageId(newSegment.messageId, newSegment.phoneNumber)?.also {
            return it.id
        }
        createAndInsertNewBuffer(newSegment)?.also {
            return it
        }
        return null
    }


    private suspend fun handleIncompleteMessage(segment: SecureMessageSegment, missingIndices: List<Int>) {
        segment.bufferId?.also {
            missingSegmentsUtils.requestMissingSegments(it, missingIndices)
        }
    }

    private suspend fun checkDBForCompleteSetOfSegments(messageId: MessageId, phoneNumber: String): ShoutMessageCompletionStatus {
        val recentParts = reassemblyUtils.queryRecentSegmentsOfIncomingMessage(messageId, phoneNumber)
        return reassemblyUtils.checkForCompletion(recentParts)
    }


    private suspend fun decodeCompletedMessageUsingTransportMeta(meta: ShoutTransportMeta, phoneNumber: String, sessionId: SessionId?, bufferId: BufferId?) {
        try {
            val session = sessionsDb.getSessionWithPhoneNumber(phoneNumber)
            if (session?.id == null) {
                loggingUtils.secureLog("Cannot decode completed message: session not found for $phoneNumber")
                deleteAllMessageDataBecauseAssemblyIsComplete(meta.messageId, phoneNumber, bufferId)
                return
            }

            val completePayloadString = reassemblyUtils.reassemblePayloadStringFromParts(meta.messageId, phoneNumber) ?: throw Error("Could not reassemble string")

            require(sessionId != null) { "We received an encrypted message but had no session ID available to decrypt with" }

            val decryptedBytes = decryptReassembledString(completePayloadString, phoneNumber, meta.monotonicMessageNumber)
            decryptedMessageUtils.handleFreshlyDecryptedMessage(decryptedBytes, phoneNumber)
            deleteAllMessageDataBecauseAssemblyIsComplete(meta.messageId, phoneNumber, bufferId)

        }
        catch(e: Exception) {
            loggingUtils.secureLog("Error decoding completed message: ${e.message}")
            throw e
        }
    }

    fun decryptReassembledString(completeEncryptedString: String, address: String, incomingCounter: Int): ByteArray {
        val allEncryptedBytes = Base64.decode(completeEncryptedString, NO_WRAP)
        val decryptedBytes = encryptionUtils.decryptWithRatchet(allEncryptedBytes, address, incomingCounter)
        return decryptedBytes.bytes
    }

    private suspend fun createAndInsertNewBuffer(messageSegment: SecureMessageSegment): BufferId? {
        val newBuffer = messageSegment.toBuffer()
        return buffersDb.insertOrUpdate(newBuffer)
    }

    private suspend fun updateBufferForNewSegment(newSegment: SecureMessageSegment) {
        require(newSegment.bufferId != null) { "Needed buffer ID to update reassembly progress, couldn't find it" }

        buffersDb.getBufferById(newSegment.bufferId!!).also { buffer ->
            buffersDb.incrementPartsReceived(buffer.id, Timestamp.inMs())
        }
    }

    private suspend fun deleteAllMessageDataBecauseAssemblyIsComplete(parentId: MessageId, phoneNumber: String, bufferId: BufferId?) {
        bufferId?.also {
            buffersDb.deleteSecureMessageBuffer(bufferId)
        }
        messageSegmentsDb.deleteIncomingMessageSegments(parentId, phoneNumber)
    }

    fun createMessageSegment(transportMeta: ShoutTransportMeta, payloadText: String, phoneNumber: String): SecureMessageSegment {
        val messageId = transportMeta.messageId
        val index = transportMeta.segmentIndex
        val concludesMessage = transportMeta.ongoingStatus == ShoutOngoingStatus.MESSAGE_CONCLUDES
        val isData = transportMeta.isData

        val newSegment = SecureMessageSegment(
            messageId = messageId,
            index = index,
            concludesMessage = concludesMessage,
            timestampArrivedMs = Timestamp.inMs(),
            content = payloadText,
            direction = MESSAGE_DIRECTION_INCOMING,
            phoneNumber = phoneNumber,
            isLargeData = isData
        )
        return newSegment
    }

    fun deleteDecodedSMSMessage(message: Message) {
        context.deleteMessage(message.id, false)
    }

    suspend fun isDuplicate(newSegment: SecureMessageSegment): Boolean {
        val existingSegmentAtThisIndex = messageSegmentsDb.getIncomingMessageSegment(newSegment.messageId, newSegment.index, newSegment.phoneNumber)
        existingSegmentAtThisIndex?.also {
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
    catch (e: Exception) {
        return false
    }
}
