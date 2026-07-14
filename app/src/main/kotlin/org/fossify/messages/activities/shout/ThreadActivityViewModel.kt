package org.fossify.messages.activities.shout

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.Worker
import androidx.work.WorkerParameters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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

    val incomingProgressBarStates = MutableStateFlow<List<IncomingBarState>>(emptyList())
    val outgoingProgressBarState = MutableStateFlow<OutgoingBarState?>(null)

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

                    IncomingBarState(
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



    private fun insertNewShoutForSentAttachment() {

    }

    class OutgoingBarState(val id: Int, var numPartsSent: Int, val numTotalParts: Int)
    class IncomingBarState(val id: Int, var numPartsReceived: Int, val numTotalParts: Int?)

}
