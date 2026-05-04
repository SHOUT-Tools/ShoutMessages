package org.gisa.shout.services.content.handlers

import org.fossify.messages.models.shout.ThreadId
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.services.codec.BufferId


class ShoutConversationRecord(
    val threadId: ThreadId,
    val phoneNumber: String,
    val session: ShoutSession?,
    val bufferId: BufferId
) {
}

interface IDecryptedContentHandler {

    // TODO: Add fields as needed. Anything else that can't be derived from threadId?
    suspend fun handleDecryptedMessage(bytes: ByteArray, shoutConversation: ShoutConversationRecord) {

    }

    // TODO: Get phone number, participants, anything else? from thread

}
