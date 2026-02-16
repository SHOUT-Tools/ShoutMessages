package org.gisa.shout.handshake

import org.fossify.messages.models.shout.ThreadId

sealed class HandshakeUIEvent {
    class InvitationCameIn: HandshakeUIEvent()
    class PublicKeyCameIn: HandshakeUIEvent()
    class SmsSent(val threadId: ThreadId): HandshakeUIEvent()
    class SmsFailedToSend(val text: String, val address: String): HandshakeUIEvent()
    class SmsRead: HandshakeUIEvent()
}

