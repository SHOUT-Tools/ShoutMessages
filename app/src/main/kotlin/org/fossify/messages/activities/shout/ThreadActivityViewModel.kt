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
import org.fossify.messages.extensions.outgoingSecureMessageUtils
import org.fossify.messages.extensions.phoneNumberUtils
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.extensions.shoutAttachmentsDb
import org.fossify.messages.extensions.shoutBuffersDb
import org.fossify.messages.extensions.shoutMessageSegmentsDb
import org.fossify.messages.extensions.shoutsDb
import org.fossify.messages.extensions.transportEncodingUtils
import org.fossify.messages.interfaces.ShoutAttachmentsDao
import org.fossify.messages.interfaces.SecureBuffersDao
import org.fossify.messages.interfaces.SecureMessageSegmentsDao
import org.fossify.messages.interfaces.ShoutSendingJobsDao
import org.fossify.messages.interfaces.SessionsDao
import org.fossify.messages.interfaces.ShoutsDao
import org.fossify.messages.models.Message
import org.fossify.messages.models.ThreadItem
import tools.shout.mobile.models.Shout
import tools.shout.mobile.models.SecureAttachment
import tools.shout.mobile.models.SessionId
import tools.shout.mobile.utils.sending.OutgoingShoutUtils
import tools.shout.mobile.utils.codec.TransportEncodingUtils
import tools.shout.mobile.utils.phone.StandardizedPhoneNumberUtils
import tools.shout.mobile.utils.sending.ShoutAttachmentId

class ThreadActivityViewModel: ViewModel() {

    var threadSessionId: SessionId? = null


    lateinit var shoutsDb: ShoutsDao
    lateinit var buffersDb: SecureBuffersDao
    lateinit var shoutSessionsDb: SessionsDao
    lateinit var partsDb: SecureMessageSegmentsDao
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

    var rawAddress: String? = null
    var e164address: String? = null

    var name: String? = null

    fun setup(rawAddress: String?, nameOfChatPartner: String?, isSecureChat: Boolean, context: Context) {

        phoneNumberUtils = context.phoneNumberUtils

        if (isSecureChat) {
            shoutSessionsDb = context.sessionsDb
            shoutsDb = context.shoutsDb
            shoutSendingUtils = context.outgoingSecureMessageUtils
            shoutAttachmentsDb = context.shoutAttachmentsDb
            shoutSendingJobsDb = context.outgoingShoutSendingJobsDb
            buffersDb = context.shoutBuffersDb
            transportEncodingUtils = context.transportEncodingUtils
            partsDb = context.shoutMessageSegmentsDb
        }

        rawAddress?.also {
            this.e164address = phoneNumberUtils.standardizeIntoE164(it)
        }

        nameOfChatPartner?.also {
            name = it
        }

        if (this.e164address == null) { return }

        viewModelScope.launch(Dispatchers.IO) {

            if (isSecureChat) {
                val session = shoutSessionsDb.getSessionWithPhoneNumber(e164address!!) ?: throw Error("Couldn't retrieve Shout session for $e164address")
                threadSessionId = session.id

                launch {
                    observeShouts(e164address!!)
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
        require(e164address != null) { "Need phone number to observe incoming sequences" }

        e164address?.also {
            buffersDb.watchDataBuffers(e164address!!).collect { latestDataBuffers ->

                val incomingSmsUiStates = latestDataBuffers
                    .groupBy { it.messageId }
                    .map { (messageId, buffers) ->
                        IncomingBarState(
                            messageId,
                            buffers.maxOf { it.numPartsReceived },
                            null,
                            buffers.any { it.timeFirstRequestedResend != null }
                        )
                    }
                incomingProgressBarStates.value = incomingSmsUiStates
            }
        }
    }

    private suspend fun observeOutgoingJobs() {
        require(e164address != null) { "Need phone number to observe incoming sequences" }

        e164address?.also {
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

    fun getSessionId(): SessionId? {
        return threadSessionId
    }

    fun cancelSendingJob(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            shoutSendingUtils.cancelMultipartSendingTask(id)
        }
    }

    fun cancelIncomingImage(messageId: Int) {
        val phoneNumber = e164address ?: return
        viewModelScope.launch(Dispatchers.IO) {
            buffersDb.cancelIncomingBuffer(messageId, phoneNumber)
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
    class IncomingBarState(
        val id: Int,
        val numPartsReceived: Int,
        val numTotalParts: Int?,
        val isFinalizing: Boolean
    ) {

        fun getProgress(): Int {
            return if (numTotalParts != null) {
                (numPartsReceived.toDouble() / numTotalParts.toDouble() * 100).toInt()
            } else {
                0
            }
        }
    }

    fun fetchShoutAttachment(id: ShoutAttachmentId): SecureAttachment? {
        return shoutAttachmentsDb.getAttachmentWithId(id)
    }

}
