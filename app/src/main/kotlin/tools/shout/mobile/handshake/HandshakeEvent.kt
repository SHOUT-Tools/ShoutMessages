package tools.shout.mobile.handshake

import tools.shout.mobile.models.SecureSessionId

sealed class HandshakeEvent() {
    class InvalidateSession(val sessionId: SecureSessionId) : HandshakeEvent()
}

