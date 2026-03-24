package org.gisa.shout.services.events

import android.content.Context
import android.util.Log
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.fossify.messages.extensions.outgoingHandshakeUtils
import org.fossify.messages.extensions.shoutSessionUtils
import org.gisa.shout.handshake.HandshakeEvent

class EventUtils(val context: Context) {
    private val shoutSessionUtils = context.shoutSessionUtils
    private val outgoingHandshakeUtils = context.outgoingHandshakeUtils

    suspend fun handleEvent(event: Any, callback: ()->Unit) {
        when (event) {
            is HandshakeEvent -> {
                withContext(Dispatchers.IO) {
                    shoutSessionUtils.updateSessionForEvent(event)
                    outgoingHandshakeUtils.replyIfNeeded(event)
                }
                callback()
            }
            else -> {
                Log.d("SHOUT", "** Unhandled event")
                Log.d("SHOUT", event.toString())
            }
        }
    }


}
