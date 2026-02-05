package org.fossify.messages.activities.shout

import android.content.Context
import kotlinx.coroutines.flow.StateFlow
import org.fossify.messages.interfaces.ShoutSessionsDao
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.services.content.handlers.OutgoingHandshakeUtils
import org.gisa.shout.services.content.handlers.ShoutHandshakeEvent


interface HandshakeViewModel {
    var shoutSessionDb: ShoutSessionsDao?
    var outgoingHandshakeUtils: OutgoingHandshakeUtils?

    val uiState: StateFlow<ShoutHandshakeUiState>

    var name: String?
    var phoneNumber: String?
    var session: ShoutSession?


    fun setupFromExtras(name: String?, phoneNumber: String, sessionId: ShoutSessionId, context: Context)

    suspend fun getSession(sessionId: ShoutSessionId): ShoutSession?

    fun getSessionId(): ShoutSessionId

    fun getPhoneNumber(): String

    // Incoming event from intent
    fun handleIncomingEvent(action: String, phoneNumber: String)

    fun sendPublicKey()

    fun reset()

    // TODO: Resume incomplete handshake

}
