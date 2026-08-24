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
import tools.shout.mobile.models.Shout
import tools.shout.mobile.models.ShoutSessionId
import tools.shout.mobile.utils.codec.TransportEncodingUtils

class ThreadActivityViewModel: ViewModel() {
    var shoutSessionsDb: ShoutSessionsDao? = null
    var shoutsDb: ShoutsDao? = null
    var buffersDb: ShoutBuffersDao? = null
    var partsDb: ShoutMessageSegmentsDao? = null

    var sessionId: ShoutSessionId? = null
    var transportEncodingUtils: TransportEncodingUtils? = null

    val shouts = MutableStateFlow<List<Shout>>(emptyList())

    val incomingProgressBarStates = MutableStateFlow<List<IncomingBarState>?>(emptyList())
    val outgoingProgressBarState = MutableStateFlow<OutgoingBarState?>(null)

    var address: String? = null

    lateinit var name: String

    fun setup(originalimageUri: String?, nameOfChatPartner: String?, isShoutEnabled: Boolean, context: Context) {
        require(originalimageUri != null) { "Didn't get original image URI to prepare "}

        if (isShoutEnabled) {
            shoutSessionsDb = context.sessionsDb
            shoutsDb = context.shoutsDB
            buffersDb = context.shoutBuffersDb
            transportEncodingUtils = context.transportEncodingUtils
            partsDb = context.shoutMessageSegmentsDb
        }

        address = phoneNumber
        name = nameOfChatPartner

        viewModelScope.launch(Dispatchers.IO) {

            if (isShoutEnabled) {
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
    }

    private suspend fun observeBuffers() {
        require(address != null) { "Need phone number to observe incoming sequences" }

        address?.also {
            buffersDb!!.watchDataBuffers(address!!).collect { latestDataBuffers ->

                val incomingSmsUiStates = latestDataBuffers.map { buffer ->

                    IncomingBarState(
                        buffer.messageId,
                        buffer.numPartsReceived,
                        null
                    )
                }

                incomingProgressBarStates.value = incomingSmsUiStates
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


   class OutgoingBarState(val id: Int, var numPartsSent: Int, val numTotalParts: Int) {
        fun getProgress(): Int {
            return (numPartsSent.toDouble() / numTotalParts.toDouble() * 100).toInt()
        }
    }
    class IncomingBarState(val id: Int, var numPartsReceived: Int, val numTotalParts: Int?) {

        fun getProgress(): Int {
            return if (numTotalParts != null) {
                (numPartsReceived.toDouble() / numTotalParts.toDouble() * 100).toInt()
            } else {
                0
            }
        }
    }


}
