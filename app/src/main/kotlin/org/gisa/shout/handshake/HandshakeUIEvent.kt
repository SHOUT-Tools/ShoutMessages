package org.gisa.shout.handshake

import org.fossify.messages.models.shout.ThreadId

sealed class HandshakeUIEvent {
    class InvitationCameIn
    class PublicKeyCameIn
    class SmsSent(val threadId: ThreadId)
    class SmsFailedToSend(val text: String, val address: String)
    class SmsRead
}

