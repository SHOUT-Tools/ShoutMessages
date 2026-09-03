package org.fossify.messages.activities.shout

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.fossify.messages.extensions.outgoingShoutUtils
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.extensions.shoutAttachmentsDb
import org.fossify.messages.extensions.shoutBuffersDb
import org.fossify.messages.extensions.shoutMessageSegmentsDb
import org.fossify.messages.extensions.shoutsDB
import org.fossify.messages.extensions.transportEncodingUtils
import org.fossify.messages.interfaces.ShoutAttachmentsDao
import org.fossify.messages.interfaces.ShoutBuffersDao
import org.fossify.messages.interfaces.ShoutMessageSegmentsDao
import org.fossify.messages.interfaces.ShoutSessionsDao
import org.fossify.messages.interfaces.ShoutsDao
import tools.shout.mobile.models.Shout
import tools.shout.mobile.models.ShoutAttachment
import tools.shout.mobile.models.ShoutSessionId
import tools.shout.mobile.utils.codec.BufferId
import tools.shout.mobile.utils.sending.OutgoingShoutUtils
import tools.shout.mobile.utils.codec.TransportEncodingUtils
import tools.shout.mobile.utils.sending.ShoutAttachmentId

class ThreadActivityViewModel: ViewModel() {

    var sessionId: ShoutSessionId? = null

    lateinit var shoutsDb: ShoutsDao
    lateinit var buffersDb: ShoutBuffersDao
    lateinit var shoutSessionsDb: ShoutSessionsDao
    lateinit var partsDb: ShoutMessageSegmentsDao
    lateinit var transportEncodingUtils: TransportEncodingUtils
    lateinit var shoutSendingUtils: OutgoingShoutUtils
    lateinit var shoutAttachmentsDb: ShoutAttachmentsDao

    val shouts = MutableStateFlow<List<Shout>>(emptyList())

    val incomingProgressBarStates = MutableStateFlow<List<IncomingBarState>?>(emptyList())
    val outgoingProgressBarState = MutableStateFlow<OutgoingBarState?>(null)

    var address: String? = null

    lateinit var name: String

    fun setup(phoneNumber: String, nameOfChatPartner: String?, isShoutEnabled: Boolean, context: Context) {

        if (isShoutEnabled) {
            shoutSessionsDb = context.sessionsDb
            shoutsDb = context.shoutsDB
            shoutSendingUtils = context.outgoingShoutUtils
            shoutAttachmentsDb = context.shoutAttachmentsDb
            buffersDb = context.shoutBuffersDb
            transportEncodingUtils = context.transportEncodingUtils
            partsDb = context.shoutMessageSegmentsDb
        }

        address = phoneNumber
        nameOfChatPartner?.also {
            name = it
        }

        viewModelScope.launch(Dispatchers.IO) {

            if (isShoutEnabled) {
                val session = shoutSessionsDb.getShoutSessionWithPhoneNumber(phoneNumber) ?: throw Error("Couldn't retrieve Shout session for $phoneNumber")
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
            buffersDb.watchDataBuffers(address!!).collect { latestDataBuffers ->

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
        shoutsDb.watchAllShoutsForPhoneNumber(phoneNumber).collect { updatedShouts ->
            shouts.value = updatedShouts
        }
    }

    fun getShoutSessionId(): ShoutSessionId? {
        return sessionId
    }

    fun cancelSendingJob(id: BufferId?) {
        shoutSendingUtils.cancelMultipartSendingTask(id)
        viewModelScope.launch(Dispatchers.IO) {
            id?.also {
                buffersDb.cancelBuffer(it)
            }
        }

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

    fun fetchShoutAttachment(id: ShoutAttachmentId): ShoutAttachment? {
        return shoutAttachmentsDb.getAttachmentWithId(id)
    }

}
