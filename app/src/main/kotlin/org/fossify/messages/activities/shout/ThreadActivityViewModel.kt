package org.fossify.messages.activities.shout

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.extensions.shoutsDB
import org.fossify.messages.interfaces.ShoutSequenceDao
import org.fossify.messages.interfaces.ShoutSessionsDao
import org.fossify.messages.interfaces.ShoutsDao
import org.gisa.shout.models.Shout
import org.gisa.shout.models.ShoutSequence
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.models.ThreadId

class ThreadActivityViewModel: ViewModel() {
    lateinit var shoutSessionsDb: ShoutSessionsDao
    lateinit var shoutsDb: ShoutsDao
    lateinit var shoutSequencesDb: ShoutSequenceDao

    var sessionId: ShoutSessionId? = null
    var shouts = ArrayList<Shout>()
    var incomingSequences = listOf<ShoutSequence>()

    fun setup(phoneNumber: String, context: Context) {
        shoutSessionsDb = context.sessionsDb
        shoutsDb = context.shoutsDB

        viewModelScope.launch(Dispatchers.IO) {
            val session = shoutSessionsDb.getShoutSessionWithPhoneNumber(phoneNumber) ?: throw Error("Couldn't retrieve Shout session for $phoneNumber")
            sessionId = session.id
        }
    }

    fun getShoutSessionId(): ShoutSessionId? {
        return sessionId
    }

    fun updateShoutDataForConversation(threadId: ThreadId) {
        if (threadId == 0L) {       // Thread not assigned yet.
            return
        }
        val newShouts = shoutsDb.getAllShoutsForThread(threadId).toMutableList() as ArrayList<Shout>
        newShouts.sortBy { it.date }
        shouts = newShouts

        getShoutSessionId()?.also {
            val newSequences = shoutSequencesDb.getSequencesBySessionId(it)
            incomingSequences = newSequences
        }
    }

}
