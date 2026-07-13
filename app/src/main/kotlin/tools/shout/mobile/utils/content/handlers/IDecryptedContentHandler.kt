package tools.shout.mobile.utils.content.handlers


interface IDecryptedContentHandler {

    suspend fun handleDecryptedMessage(bytes: ByteArray, phoneNumber: String) {

    }

}
