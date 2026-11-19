package tools.shout.mobile.handshake

import tools.shout.mobile.models.SecureSession
import tools.shout.mobile.models.ShoutSessionId

sealed class HandshakeEvent() {
    class InvitationCameIn(val session: SecureSession): HandshakeEvent()
    class PublicKeyCameIn(val session: SecureSession) : HandshakeEvent()
    class SmsSent(): HandshakeEvent()
    class SmsFailedToSend(val text: String? = null, val phoneNumber: String? = null): HandshakeEvent()
    class SmsRead(phoneNumber: String) : HandshakeEvent()
    class InvalidateSession(val sessionId: ShoutSessionId) : HandshakeEvent()
    class PublicKeyFailedVerification(val sessionId: ShoutSessionId) : HandshakeEvent()
    class SessionWasVerified(val sessionId: ShoutSessionId, val phoneNumber: String) : HandshakeEvent()

}

