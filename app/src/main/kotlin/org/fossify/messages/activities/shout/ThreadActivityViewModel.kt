package org.fossify.messages.activities.shout

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.extensions.shoutBuffersDb
import org.fossify.messages.extensions.shoutMessageSegmentsDb
import org.fossify.messages.extensions.shoutsDB
import org.fossify.messages.extensions.transportEncodingUtils
import org.fossify.messages.interfaces.ShoutBuffersDao
import org.fossify.messages.interfaces.ShoutMessageSegmentsDao
import org.fossify.messages.interfaces.ShoutSessionsDao
import org.fossify.messages.interfaces.ShoutsDao
import org.gisa.shout.models.Shout
import org.gisa.shout.models.ShoutMessageBuffer
import org.gisa.shout.models.ShoutMessageSegment
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.utils.codec.MessageId
import org.gisa.shout.utils.codec.TransportEncodingUtils

class ThreadActivityViewModel: ViewModel() {
    var shoutSessionsDb: ShoutSessionsDao? = null
    var shoutsDb: ShoutsDao? = null
    var buffersDb: ShoutBuffersDao? = null
    var partsDb: ShoutMessageSegmentsDao? = null

    var sessionId: ShoutSessionId? = null
    var transportEncodingUtils: TransportEncodingUtils? = null

    val shouts = MutableStateFlow<List<Shout>>(emptyList())

    val incomingSegments = MutableStateFlow<List<ShoutMessageSegment>>(emptyList())
    val buffersForUI = MutableStateFlow<List<IncomingSMSState>>(emptyList())

    val outgoingSMSState = MutableStateFlow<OutgoingSMSState?>(null)

    var address: String? = null

    fun setup(phoneNumber: String, context: Context) {
        shoutSessionsDb = context.sessionsDb
        shoutsDb = context.shoutsDB
        buffersDb = context.shoutBuffersDb
        transportEncodingUtils = context.transportEncodingUtils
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

                val incomingSMSStates = latestBuffers.map { buffer ->
                    val messageId = buffer.messageId
                    val numPartsReceived = updatedSegments
                        .filter { segment ->
                            segment.messageId == messageId }
                        .distinct()
                        .count()

                    IncomingSMSState(
                        buffer.messageId.toLong(),
                        numPartsReceived,
                        null
                    )
                }

                buffersForUI.value = incomingSMSStates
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

    class OutgoingSMSState(val messageId: Long, var numPartsSent: Int, val numTotalParts: Int)
    class IncomingSMSState(val messageId: Long, var numPartsReceived: Int, val numTotalParts: Int?)

}
