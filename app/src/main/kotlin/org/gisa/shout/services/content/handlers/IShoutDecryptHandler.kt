package org.gisa.shout.services.content.handlers

import org.gisa.shout.models.ShoutSessionId


interface IShoutDecryptHandler {

    // TODO: Add fields as needed. Anything else that can't be derived from threadId?
    fun handleDecryptedMessage(bytes: ByteArray, sessionId: ShoutSessionId) {

    }

    // TODO: Get phone number, participants, anything else? from thread

}
