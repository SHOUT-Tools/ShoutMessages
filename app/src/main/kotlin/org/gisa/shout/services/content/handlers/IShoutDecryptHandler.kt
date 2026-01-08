package org.gisa.shout.services.content.handlers

import org.fossify.messages.models.shout.ThreadId
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.models.ShoutSessionId


class ShoutConversation(
    val threadId: ThreadId,
    val phoneNumber: String,
    val session: ShoutSession?
    // TODO: Any other unique ID that can be used as index
) {
}

interface IShoutDecryptHandler {

    // TODO: Add fields as needed. Anything else that can't be derived from threadId?
    suspend fun handleDecryptedMessage(bytes: ByteArray, shoutConversation: ShoutConversation) {

    }

    // TODO: Get phone number, participants, anything else? from thread

}
