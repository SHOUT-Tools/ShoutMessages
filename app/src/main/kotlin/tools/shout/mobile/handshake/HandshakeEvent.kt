package tools.shout.mobile.handshake

import tools.shout.mobile.models.SessionId

sealed class HandshakeEvent() {
    class InvalidateSession(val sessionId: SessionId) : HandshakeEvent()
}

