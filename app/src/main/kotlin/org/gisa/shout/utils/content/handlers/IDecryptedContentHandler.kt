package org.gisa.shout.utils.content.handlers


interface IDecryptedContentHandler {

    // TODO: Add fields as needed. Anything else that can't be derived from threadId?
    suspend fun handleDecryptedMessage(bytes: ByteArray, phoneNumber: String) {

    }
    // TODO: Get phone number, participants, anything else? from thread

}
