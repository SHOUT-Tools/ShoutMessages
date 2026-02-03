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

    val uiState: StateFlow<Any>

    var stepIndex: Int

    var name: String?
    var phoneNumber: String?
    var session: ShoutSession?

    var isSending: Boolean

    val headlines: List<String>
    val blurbs: List<String>
    val buttonActions: List<ShoutHandshakeButtonAction>

    val initialHeadline: String
    val initialBlurb: String
    val initialButtonAction: ShoutHandshakeButtonAction

    fun getHeadlines(): List<String>
    fun getBlurbs(): List<String>
    fun getHandshakeButtonActions(): List<ShoutHandshakeButtonAction>

    fun setupFromExtras(name: String?, phoneNumber: String, sessionId: ShoutSessionId, context: Context)

    fun registerForHandshakeEvents()

    fun handleIncomingHandshakeStep(event: ShoutHandshakeEvent)

    suspend fun getSession(sessionId: ShoutSessionId): ShoutSession?

    fun getSessionId(): ShoutSessionId

    fun getPhoneNumber(): String

    fun haveFinishedSending()       // Subscription event.

    fun nextStep()

    fun updateStateForIndex(newIndex: Int)

    fun rewindToStep(earlierStep: Int)
    fun reset()

    // TODO: Resume incomplete handshake

}
