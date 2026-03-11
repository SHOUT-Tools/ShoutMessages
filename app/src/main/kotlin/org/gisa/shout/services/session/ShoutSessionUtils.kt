package org.gisa.shout.services.session

import android.content.Context
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.gisa.shout.handshake.HandshakeUIEvent
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode

// TODO: Interface to make sure the same events are supported here as in the handshake viewModel.

interface ShoutHandshakeUIEventHandler {
    fun handleIncomingUIEvent(event: HandshakeUIEvent)
}

class ShoutSessionUtils(val context: Context) {





}
