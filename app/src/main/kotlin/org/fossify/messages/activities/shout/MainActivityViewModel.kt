package org.fossify.messages.activities.shout

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.outgoingHandshakeUtils
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.extensions.shoutSessionUtils
import org.fossify.messages.helpers.refreshMessages
import org.fossify.messages.interfaces.ShoutSessionsDao
import org.gisa.shout.debugging.LoggingUtils
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.services.content.handlers.OutgoingHandshakeUtils
import org.gisa.shout.services.session.ShoutSessionUtils

class MainActivityViewModel: ViewModel() {
    lateinit var sessionsDb: ShoutSessionsDao
    lateinit var loggingUtils: LoggingUtils
    lateinit var outgoingHandshakeUtils: OutgoingHandshakeUtils
    lateinit var sessionUtils: ShoutSessionUtils

    fun setup(context: Context) {
        sessionsDb = context.sessionsDb
        loggingUtils = context.loggingUtils
        outgoingHandshakeUtils = context.outgoingHandshakeUtils
        sessionUtils = context.shoutSessionUtils

        viewModelScope.launch(Dispatchers.IO) {
            handleUnfinishedBusiness()
        }
    }

    // For responding to handshake messages that came in while the app was asleep
    suspend fun handleUnfinishedBusiness() {
        sessionsDb.getAll().also {
            it.forEach { session ->
                replyToMissedHandshakes(session)
            }
        }
    }

    fun checkForStuckSessions() {
        viewModelScope.launch(Dispatchers.IO) {
            handleUnfinishedBusiness()
        }
    }

    // TODO: Gate this with a timestamp to make sure we don't duplicate sending a public key

    suspend fun replyToMissedHandshakes(session: ShoutSession) {
        val state = session.getSessionState()
        if (state == ShoutSession.SessionState.INVITER_NEEDS_TO_SEND_PUBLIC_KEY) {
            loggingUtils.logHandshake("While we were asleep, a public key came in.")
            outgoingHandshakeUtils.sendPublicKey(session)
        }
        refreshMessages()
    }
}
