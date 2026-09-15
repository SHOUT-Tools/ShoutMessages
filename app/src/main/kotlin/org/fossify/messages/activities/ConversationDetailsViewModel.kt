package org.fossify.messages.activities

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import org.fossify.messages.extensions.shoutsDB
import org.fossify.messages.interfaces.ShoutsDao
import org.fossify.messages.models.Attachment
import org.fossify.messages.models.Message
import tools.shout.mobile.models.Shout

class ConversationDetailsViewModel : ViewModel() {
    private var shoutsDb: ShoutsDao? = null

    private val _shoutsWithAttachments = MutableStateFlow<List<Shout>>(emptyList())
    val shoutsWithAttachments = _shoutsWithAttachments.asStateFlow()

    fun setup(context: Context, threadId: Long, isSecure: Boolean) {
        shoutsDb = context.shoutsDB

        if (isSecure) {
            watchShoutsForAttachments(threadId)
        }
    }

    private fun watchShoutsForAttachments(threadId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val filtered = shoutsDb?.getAllShoutsForThread(threadId)?.filter {
                it.attachment?.attachments?.isNotEmpty() == true
            }
            filtered?.also {
                if (filtered.isNotEmpty()) {
                    _shoutsWithAttachments.value = filtered

                }
            }
        }
    }
}

