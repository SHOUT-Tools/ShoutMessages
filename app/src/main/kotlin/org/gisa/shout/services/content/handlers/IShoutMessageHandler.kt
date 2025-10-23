package org.gisa.shout.services.content.handlers

import org.gisa.shout.services.codec.ThreadId

interface IShoutMessageHandler {

    // TODO: Add fields as needed. What else that can't be derived from threadId?
    fun handleDecryptedMessage(plaintext: String, threadId: ThreadId) {

    }


}
