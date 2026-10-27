package org.fossify.messages.activities

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.fossify.commons.models.SimpleContact
import org.fossify.messages.extensions.config
import org.fossify.messages.extensions.conversationsDB
import org.fossify.messages.extensions.getThreadParticipants
import org.fossify.messages.extensions.messagesDb
import org.fossify.messages.extensions.shoutAttachmentsDb
import org.fossify.messages.extensions.shoutsDb
import org.fossify.messages.interfaces.ConversationsDao
import org.fossify.messages.interfaces.MessagesDao
import org.fossify.messages.interfaces.ShoutAttachmentsDao
import org.fossify.messages.interfaces.ShoutsDao
import org.fossify.messages.models.Conversation
import tools.shout.mobile.models.Shout

class ConversationDetailsViewModel : ViewModel() {
    private var shoutsDb: ShoutsDao? = null
    private var conversationsDb: ConversationsDao? = null
    private var messagesDb: MessagesDao? = null
    private var shoutAttachmentsDb: ShoutAttachmentsDao? = null

    private val _shoutsWithAttachments = MutableStateFlow<List<Shout>>(emptyList())
    val shoutsWithAttachments = _shoutsWithAttachments.asStateFlow()

    private val _showThumbnails = MutableStateFlow(false)
    val showThumbnails: StateFlow<Boolean> = _showThumbnails.asStateFlow()

    private val _conversation = MutableStateFlow<Conversation?>(null)
    val conversation: StateFlow<Conversation?> = _conversation.asStateFlow()

    private val _participants = MutableStateFlow<ArrayList<SimpleContact>>(arrayListOf())
    val participants: StateFlow<ArrayList<SimpleContact>> = _participants.asStateFlow()

    private val _attachmentSizes = MutableStateFlow<Map<Long, Long>>(emptyMap())
    val attachmentSizes: StateFlow<Map<Long, Long>> = _attachmentSizes.asStateFlow()

    fun setup(context: Context, threadId: Long, isSecure: Boolean) {
        shoutsDb = context.shoutsDb
        conversationsDb = context.conversationsDB
        messagesDb = context.messagesDb
        shoutAttachmentsDb = context.shoutAttachmentsDb

        if (isSecure) {
            watchShoutsForAttachments(threadId)
        }

        viewModelScope.launch(Dispatchers.IO) {
            val conv = conversationsDb?.getConversationWithThreadId(threadId)
            _conversation.value = conv
            _showThumbnails.value = conv?.isShowingThumbnails ?: context.config.showThumbnails

            val members = if (conv != null && conv.isScheduled) {
                val message = messagesDb?.getThreadMessages(conv.threadId)?.firstOrNull()
                message?.participants ?: arrayListOf()
            } else {
                context.getThreadParticipants(threadId, null)
            }
            _participants.value = members
        }
    }

    private fun watchShoutsForAttachments(threadId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val filtered = shoutsDb?.getAllShoutsForThread(threadId)?.filter {
                it.attachment?.attachments?.isNotEmpty() == true
            } ?: emptyList()

            val sizes = mutableMapOf<Long, Long>()
            filtered.forEach { shout ->
                shout.attachment?.attachments?.firstOrNull()?.id?.also { id ->
                    shoutAttachmentsDb?.getAttachmentSize(id)?.also { size ->
                        sizes[id] = size
                    }
                }
            }

            _attachmentSizes.value = sizes
            _shoutsWithAttachments.value = filtered
        }
    }

    fun setShowThumbnails(context: Context, show: Boolean) {
        context.config.showThumbnails = show
        _showThumbnails.value = show
    }

    fun updateThumbnailSettingForConversation(thumbnailsShouldShow: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            _conversation.value?.copy(
                isShowingThumbnails = thumbnailsShouldShow
            )?.also {
                conversationsDb?.insertOrUpdate(it)
            }
        }
    }
}
