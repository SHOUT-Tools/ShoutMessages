package tools.shout.mobile.handshake

import org.shout.mobile.models.ShoutSession
import org.shout.mobile.models.ShoutSessionId

sealed class HandshakeEvent() {
    class InvitationCameIn(val session: ShoutSession): HandshakeEvent()
    class PublicKeyCameIn(val session: ShoutSession) : HandshakeEvent()
    class SmsSent(): HandshakeEvent()
    class SmsFailedToSend(val text: String? = null, val phoneNumber: String? = null): HandshakeEvent()
    class SmsRead(phoneNumber: String) : HandshakeEvent()
    class InvalidateSession(val sessionId: ShoutSessionId) : HandshakeEvent()
    class PublicKeyFailedVerification(val sessionId: ShoutSessionId) : HandshakeEvent()
    class SessionWasVerified(val sessionId: ShoutSessionId, val phoneNumber: String) : HandshakeEvent()

}

