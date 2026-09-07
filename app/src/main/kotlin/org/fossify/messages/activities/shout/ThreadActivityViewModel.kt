package org.fossify.messages.activities.shout

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.fossify.messages.extensions.outgoingShoutSendingJobsDb
import org.fossify.messages.extensions.outgoingShoutUtils
import org.fossify.messages.extensions.phoneNumberUtils
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.extensions.shoutAttachmentsDb
import org.fossify.messages.extensions.shoutBuffersDb
import org.fossify.messages.extensions.shoutMessageSegmentsDb
import org.fossify.messages.extensions.shoutsDB
import org.fossify.messages.extensions.transportEncodingUtils
import org.fossify.messages.interfaces.ShoutAttachmentsDao
import org.fossify.messages.interfaces.ShoutBuffersDao
import org.fossify.messages.interfaces.ShoutMessageSegmentsDao
import org.fossify.messages.interfaces.ShoutSendingJobsDao
import org.fossify.messages.interfaces.ShoutSessionsDao
import org.fossify.messages.interfaces.ShoutsDao
import org.fossify.messages.models.Message
import org.fossify.messages.models.ThreadItem
import tools.shout.mobile.models.Shout
import tools.shout.mobile.models.ShoutAttachment
import tools.shout.mobile.models.ShoutSessionId
import tools.shout.mobile.utils.sending.OutgoingShoutUtils
import tools.shout.mobile.utils.codec.TransportEncodingUtils
import tools.shout.mobile.utils.phone.StandardizedPhoneNumberUtils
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
    lateinit var shoutSendingJobsDb: ShoutSendingJobsDao
    lateinit var phoneNumberUtils: StandardizedPhoneNumberUtils

    private val _messages = MutableStateFlow<List<Message>>(emptyList())
    val messages: StateFlow<List<Message>> = _messages.asStateFlow()

    private val _threadItems = MutableStateFlow<List<ThreadItem>>(emptyList())
    val threadItems: StateFlow<List<ThreadItem>> = _threadItems.asStateFlow()

    fun updateMessages(newList: List<Message>) {
        _messages.update {
            newList
        }
    }

    fun updateThreadItems(newItems: List<ThreadItem>) {
        _threadItems.update {
            newItems
        }
    }

    val shouts = MutableStateFlow<List<Shout>>(emptyList())

    val incomingProgressBarStates = MutableStateFlow<List<IncomingBarState>?>(emptyList())
    val outgoingProgressBarState = MutableStateFlow<List<OutgoingBarState>?>(emptyList())

    var address: String? = null

    lateinit var name: String

    fun setup(phoneNumber: String?, nameOfChatPartner: String?, isShoutEnabled: Boolean, context: Context) {

        phoneNumberUtils = context.phoneNumberUtils

        if (isShoutEnabled) {
            shoutSessionsDb = context.sessionsDb
            shoutsDb = context.shoutsDB
            shoutSendingUtils = context.outgoingShoutUtils
            shoutAttachmentsDb = context.shoutAttachmentsDb
            shoutSendingJobsDb = context.outgoingShoutSendingJobsDb
            buffersDb = context.shoutBuffersDb
            transportEncodingUtils = context.transportEncodingUtils
            partsDb = context.shoutMessageSegmentsDb
        }

        phoneNumber?.also {
            this.address = phoneNumberUtils.standardizeIntoE164(phoneNumber)
        }

        nameOfChatPartner?.also {
            name = it
        }

        if (phoneNumber == null) { return }

        viewModelScope.launch(Dispatchers.IO) {

            if (isShoutEnabled) {
                val session = shoutSessionsDb.getShoutSessionWithPhoneNumber(phoneNumber) ?: throw Error("Couldn't retrieve Shout session for $phoneNumber")
                sessionId = session.id

                launch {
                    observeShouts(phoneNumber)
                }

                launch {
                    observeIncomingBuffers()
                }

                launch {
                    observeOutgoingJobs()
                }
            }
        }
    }

    private suspend fun observeIncomingBuffers() {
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

    private suspend fun observeOutgoingJobs() {
        require(address != null) { "Need phone number to observe incoming sequences" }

        address?.also {
            shoutSendingJobsDb.watchOutgoingJobs(it).collect { latestOutgoingJobs ->

                val outgoingSmsUiState = latestOutgoingJobs.map { job ->

                    OutgoingBarState(
                        job.id.toInt(),
                        job.partsSent,
                        job.total,
                        isCanceled = job.isCanceled,
                        isPaused = job.isPaused
                    )
                }
                outgoingProgressBarState.value = outgoingSmsUiState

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

    fun cancelSendingJob(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            shoutSendingUtils.cancelMultipartSendingTask(id)
        }
    }


   class OutgoingBarState(val id: Int, var numPartsSent: Int, val numTotalParts: Int, val isCanceled: Boolean = false, val isPaused: Boolean = false) {
        val isFinished: Boolean
        get() {
            return (numPartsSent < numTotalParts)
        }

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
