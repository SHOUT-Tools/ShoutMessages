package org.fossify.messages.activities.shout

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.outgoingHandshakeUtils
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.interfaces.ShoutSessionsDao
import org.gisa.shout.debugging.LoggingUtils
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.services.content.handlers.OutgoingHandshakeUtils

class MainActivityViewModel: ViewModel() {
    lateinit var sessionsDb: ShoutSessionsDao
    lateinit var loggingUtils: LoggingUtils
    lateinit var outgoingHandshakeUtils: OutgoingHandshakeUtils

    fun setup(context: Context) {
        sessionsDb = context.sessionsDb
        loggingUtils = context.loggingUtils
        outgoingHandshakeUtils = context.outgoingHandshakeUtils

        handleUnfinishedBusiness()
    }

    // For responding to handshake messages that came in while the app was asleep
    fun handleUnfinishedBusiness() {
        sessionsDb.getAll().also {
            it.forEach { session ->
                updateSessionIfWeMissedSomething(session)
            }
        }
    }

    // TODO: Gate this with a timestamp to make sure we don't duplicate sending a public key
    fun updateSessionIfWeMissedSomething(session: ShoutSession) {
        if (session.localUserIsInviter && session.remoteUserHasSentPublicKey && !session.localUserHasSentPublicKey) {
            loggingUtils.logHandshakeStep("While we were asleep, a public key came in.")

            viewModelScope.launch(Dispatchers.IO) {
                outgoingHandshakeUtils.sendPublicKey(session)
            }

        }
    }
}
