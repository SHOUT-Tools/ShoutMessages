package org.gisa.shout.handshake

import org.fossify.messages.models.shout.ThreadId

sealed class HandshakeUIEvent() {
    class InvitationCameIn(phoneNumber: String? = null): HandshakeUIEvent()
    class PublicKeyCameIn(val phoneNumber: String) : HandshakeUIEvent()
    class SmsSent(): HandshakeUIEvent()
    class SmsFailedToSend(val text: String? = null, val phoneNumber: String? = null): HandshakeUIEvent()
    class SmsRead(phoneNumber: String) : HandshakeUIEvent()
}

