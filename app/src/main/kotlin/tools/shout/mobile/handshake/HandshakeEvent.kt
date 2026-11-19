package tools.shout.mobile.handshake

import tools.shout.mobile.models.Session
import tools.shout.mobile.models.ShoutSessionId

sealed class HandshakeEvent() {
    class InvalidateSession(val sessionId: ShoutSessionId) : HandshakeEvent()
}

