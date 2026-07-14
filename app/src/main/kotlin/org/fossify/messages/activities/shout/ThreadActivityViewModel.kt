package org.fossify.messages.activities.shout

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.fossify.messages.extensions.messagingUtils
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.extensions.shoutBuffersDb
import org.fossify.messages.extensions.shoutMessageSegmentsDb
import org.fossify.messages.extensions.shoutsDB
import org.fossify.messages.extensions.transportEncodingUtils
import org.fossify.messages.interfaces.ShoutBuffersDao
import org.fossify.messages.interfaces.ShoutMessageSegmentsDao
import org.fossify.messages.interfaces.ShoutSessionsDao
import org.fossify.messages.interfaces.ShoutsDao
import org.fossify.messages.messaging.MessagingUtils
import org.fossify.messages.messaging.getSendMessageSettings
import tools.shout.mobile.models.Shout
import tools.shout.mobile.models.ShoutMessageSegment
import tools.shout.mobile.models.ShoutSessionId
import tools.shout.mobile.utils.codec.OutgoingMessageSequence
import tools.shout.mobile.utils.codec.TransportEncodingUtils
import kotlin.time.Duration.Companion.seconds

class ThreadActivityViewModel: ViewModel() {
    var shoutSessionsDb: ShoutSessionsDao? = null
    var shoutsDb: ShoutsDao? = null
    var buffersDb: ShoutBuffersDao? = null
    var partsDb: ShoutMessageSegmentsDao? = null

    var sessionId: ShoutSessionId? = null
    var transportEncodingUtils: TransportEncodingUtils? = null
    var messagingUtils: MessagingUtils? = null

    val shouts = MutableStateFlow<List<Shout>>(emptyList())

    val incomingSegments = MutableStateFlow<List<ShoutMessageSegment>>(emptyList())

    val incomingProgressBarStates = MutableStateFlow<List<IncomingSmsUiState>>(emptyList())
    val outgoingProgressBarState = MutableStateFlow<OutgoingSmsUiState?>(null)

    var address: String? = null

    val smsDelay = 5.seconds

    fun setup(phoneNumber: String, context: Context) {
        shoutSessionsDb = context.sessionsDb
        shoutsDb = context.shoutsDB
        buffersDb = context.shoutBuffersDb
        transportEncodingUtils = context.transportEncodingUtils
        messagingUtils = context.messagingUtils
        partsDb = context.shoutMessageSegmentsDb

        viewModelScope.launch(Dispatchers.IO) {
            address = phoneNumber
            val session = shoutSessionsDb!!.getShoutSessionWithPhoneNumber(phoneNumber) ?: throw Error("Couldn't retrieve Shout session for $phoneNumber")
            sessionId = session.id

            launch {
                observeShouts(phoneNumber)
            }

            launch {
                observeBuffers()
            }
        }
    }

    private suspend fun observeBuffers() {
        require(address != null) { "Need phone number to observe incoming sequences" }

        address?.also {
            partsDb!!.watchAllSegmentsForPhoneNumber(address!!).collect { updatedSegments ->
                val latestBuffers = buffersDb!!.getBuffers(address!!)

                val incomingSmsUiStates = latestBuffers.map { buffer ->
                    val messageId = buffer.messageId
                    val numPartsReceived = updatedSegments
                        .filter { segment ->
                            segment.messageId == messageId }
                        .distinct()
                        .count()

                    IncomingSmsUiState(
                        buffer.messageId,
                        numPartsReceived,
                        null
                    )
                }

                incomingProgressBarStates.value = incomingSmsUiStates
                incomingSegments.value = updatedSegments
            }
        }
    }

    private suspend fun observeShouts(phoneNumber: String) {
        shoutsDb!!.watchAllShoutsForPhoneNumber(phoneNumber).collect { updatedShouts ->
            shouts.value = updatedShouts
        }
    }

    fun getShoutSessionId(): ShoutSessionId? {
        return sessionId
    }

    fun estimateNumTexts(byteArray: ByteArray): Int {
        return transportEncodingUtils!!.estimateNumTexts(byteArray)
    }

    suspend fun queueSMSSequence(outgoingMessageSequence: OutgoingMessageSequence, context: Context) {
        var numSent = 0
        val texts = outgoingMessageSequence.sendableTexts
        val total = texts.count()

        texts.forEach {
            outgoingProgressBarState.value = OutgoingSmsUiState(outgoingMessageSequence.id, numSent, total)

            messagingUtils!!.sendSmsMessage(
                text = it,
                addresses = setOf(outgoingMessageSequence.phoneNumber),
                subId = context.getSendMessageSettings().subscriptionId,
                requireDeliveryReport = context.getSendMessageSettings().deliveryReports,
                messageId = null
            )

            delay(smsDelay)
            numSent += 1
            if (numSent == total) {
                outgoingProgressBarState.value = null
                insertNewShoutForSentAttachment()
            }
        }
    }

    private fun insertNewShoutForSentAttachment() {

    }

    class OutgoingSmsUiState(val id: Int, var numPartsSent: Int, val numTotalParts: Int)
    class IncomingSmsUiState(val id: Int, var numPartsReceived: Int, val numTotalParts: Int?)

}
