package tools.shout.mobile.handshake

import tools.shout.mobile.models.SessionId
import tools.shout.mobile.services.content.handlers.HandshakeStep

sealed class HandshakeEvent() {
    class InvalidateSession(val sessionId: SessionId) : HandshakeEvent()
    class SmsPermissionsRequired(val step: HandshakeStep) : HandshakeEvent()
    class SmsSendFailed(val step: HandshakeStep) : HandshakeEvent()
}
