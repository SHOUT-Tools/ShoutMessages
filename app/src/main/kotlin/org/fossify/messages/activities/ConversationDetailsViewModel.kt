package org.fossify.messages.activities

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import org.fossify.messages.extensions.shoutsDB
import org.fossify.messages.interfaces.ShoutsDao
import org.fossify.messages.models.Message

class ConversationDetailsViewModel : ViewModel() {
    private var shoutsDb: ShoutsDao? = null
    private val _mediaItems = MutableStateFlow<List<Pair<Message, Long>>>(emptyList())
    val mediaItems: StateFlow<List<Pair<Message, Long>>> = _mediaItems.asStateFlow()

    fun setup(context: Context, threadId: Long) {
        if (shoutsDb != null) return
        shoutsDb = context.shoutsDB
        shoutsDb?.watchAllShoutsForThread(threadId)
            ?.map { shouts ->
                shouts.filter { it.attachment != null }
                    .flatMap { shout ->
                        shout.attachment!!.attachments
                            .asSequence()
                            .filter { it.mimetype.startsWith("image/", ignoreCase = true) }
                            .mapNotNull { att ->
                                att.id?.let { id ->
                                    Pair(shout.toMessage(), id)
                                }
                            }
                            .toList()
                    }
            }
            ?.onEach { items ->
                _mediaItems.value = items
            }
            ?.launchIn(viewModelScope)
    }
}

