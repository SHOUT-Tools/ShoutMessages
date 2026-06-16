package org.gisa.shout.utils.content.handlers

import org.fossify.messages.models.shout.ThreadId
import org.gisa.shout.models.ShoutSession


interface IDecryptedContentHandler {

    // TODO: Add fields as needed. Anything else that can't be derived from threadId?
    suspend fun handleDecryptedMessage(bytes: ByteArray, phoneNumber: String) {

    }
    // TODO: Get phone number, participants, anything else? from thread

}
