package org.gisa.shout.handshake

import org.gisa.shout.models.ShoutSession

sealed class HandshakeEvent() {
    class InvitationCameIn(val session: ShoutSession): HandshakeEvent()
    class PublicKeyCameIn(val session: ShoutSession) : HandshakeEvent()
    class SmsSent(): HandshakeEvent()
    class SmsFailedToSend(val text: String? = null, val phoneNumber: String? = null): HandshakeEvent()
    class SmsRead(phoneNumber: String) : HandshakeEvent()
}

