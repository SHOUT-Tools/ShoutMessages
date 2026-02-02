package org.fossify.messages.activities.shout

import android.content.Context
import kotlinx.coroutines.flow.StateFlow
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.services.content.handlers.ShoutHandshakeEvent


interface HandshakeViewModel {
    val uiState: StateFlow<Any>

    var stepIndex: Int

    var name: String?
    var context: Context?
    var phoneNumber: String?
    var session: ShoutSession?

    var isSending: Boolean

    val headlines: List<String>
    val blurbs: List<String>
    val buttonActions: List<ShoutHandshakeButtonAction>

    fun getHandshakeButtonActions(): List<ShoutHandshakeButtonAction>

    fun setupFromExtras(name: String?, phoneNumber: String, sessionId: ShoutSessionId, context: Context)

    fun registerForHandshakeEvents()

    fun handleIncomingHandshakeStep(event: ShoutHandshakeEvent)

    suspend fun getSession(sessionId: ShoutSessionId)

    fun nextStep()

    fun reset()

    // TODO: Resume incomplete handshake

}
