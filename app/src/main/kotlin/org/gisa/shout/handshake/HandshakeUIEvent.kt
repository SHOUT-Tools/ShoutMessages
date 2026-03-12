package org.gisa.shout.handshake

import org.fossify.messages.models.shout.ThreadId

sealed class HandshakeUIEvent(val phoneNumber: String) {
    class InvitationCameIn(phoneNumber: String): HandshakeUIEvent(phoneNumber)
    class PublicKeyCameIn(phoneNumber: String) : HandshakeUIEvent(phoneNumber)
    class SmsSent(phoneNumber: String): HandshakeUIEvent(phoneNumber)
    class SmsFailedToSend(val text: String? = null, val address: String? = null, phoneNumber: String): HandshakeUIEvent(phoneNumber)
    class SmsRead(phoneNumber: String) : HandshakeUIEvent(phoneNumber)
}

