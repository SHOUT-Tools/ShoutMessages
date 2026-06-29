package org.gisa.shout.utils.content.handlers


interface IDecryptedContentHandler {

    suspend fun handleDecryptedMessage(bytes: ByteArray, phoneNumber: String) {

    }

}
