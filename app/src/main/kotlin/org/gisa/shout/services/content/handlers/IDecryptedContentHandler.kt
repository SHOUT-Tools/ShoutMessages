package org.gisa.shout.services.content.handlers

import org.fossify.messages.models.shout.ThreadId
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.services.codec.BufferId



// TODO: Retire this ungainly object in favor of phone number as sole session lookup key
class ShoutConversationRecord(
    val threadId: ThreadId,
    val phoneNumber: String,
    val session: ShoutSession?,
) {
}

interface IDecryptedContentHandler {

    // TODO: Add fields as needed. Anything else that can't be derived from threadId?
    suspend fun handleDecryptedMessage(bytes: ByteArray, shoutConversation: ShoutConversationRecord) {

    }
    // TODO: Get phone number, participants, anything else? from thread

}
