package org.gisa.shout.services.session

import android.content.Context
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.fossify.messages.extensions.shoutSessionsDb
import org.gisa.shout.handshake.HandshakeUIEvent
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode

// TODO: Interface to make sure the same events are supported here as in the handshake viewModel.

interface ShoutHandshakeUIEventHandler {
    fun handleIncomingUIEvent(event: HandshakeUIEvent)
}

class ShoutSessionUtils(val context: Context) {
    val shoutSessionDb = context.shoutSessionsDb

    suspend fun markSessionAsVerified(event: ShoutVerificationEvent) {
        val old = shoutSessionDb.getShoutSession(event.sessionId) ?: throw Error("Could not retrieve session to verify")
        shoutSessionDb.insertOrUpdate(old.copy(
            isVerified = true
        ))
    }
}
