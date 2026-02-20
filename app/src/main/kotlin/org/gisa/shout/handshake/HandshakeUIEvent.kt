package org.gisa.shout.handshake

import org.fossify.messages.models.shout.ThreadId

sealed class HandshakeUIEvent {
    class InvitationCameIn: HandshakeUIEvent()
    class PublicKeyCameIn: HandshakeUIEvent()
    class SmsSent(val threadId: ThreadId?): HandshakeUIEvent()
    class SmsFailedToSend(val text: String? = null, val address: String? = null): HandshakeUIEvent()
    class SmsRead: HandshakeUIEvent()
}

