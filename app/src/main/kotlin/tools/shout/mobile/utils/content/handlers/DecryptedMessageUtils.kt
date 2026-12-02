package tools.shout.mobile.utils.content.handlers

import android.content.Context
import org.fossify.messages.extensions.chatMessageUtils
import org.fossify.messages.extensions.dataMessageUtils
import org.fossify.messages.extensions.errorMessageUtils
import org.fossify.messages.extensions.loggingUtils
import tools.shout.mobile.utils.codec.models.ContentMeta
import kotlin.ByteArray


/**
 * ContentMessageUtils
 *
 * After the incoming message has been decrypted, it is handled here by
 * interpreting content-level metadata.
 *
 * It is then classified as one of several kinds of Shout messages: content,
 * handshake, ratchet, error. Finally, it is dispatched to the appropriate
 * handler.
 */



enum class ShoutSMSCategory(val byteValue: Byte) {
    ERROR(0x45),                        // "E"
    CONTENT_COMPRESSED(0x43),           // "C"
    CONTENT_UNCOMPRESSED(0x55),         // "U"
    DATA(0x44)                          // "D"
}


class DecryptedMessageUtils(val context: Context) {
    val errorMessageUtils = context.errorMessageUtils
    val dataMessageUtils = context.dataMessageUtils
    val contentMessageUtils = context.chatMessageUtils

    suspend fun handleFreshlyDecryptedMessage(decryptedBytes: ByteArray, phoneNumber: String) {
        try {
            if (decryptedBytes.size < 2) {
                context.loggingUtils.secureLog("Decrypted message too short: ${decryptedBytes.size} bytes from $phoneNumber")
                return
            }
            val contentMeta = ContentMeta.decodeAtStartOfBody(decryptedBytes)
            val category = contentMeta.category
            val payloadBytes = decryptedBytes.drop(2).toByteArray()

            assignMessageToAppropriateHandler(payloadBytes, category, phoneNumber)
        } catch (e: Exception) {
            context.loggingUtils.secureLog("Error handling decrypted message from $phoneNumber: ${e.message}")
        }
    }


    private suspend fun assignMessageToAppropriateHandler(decryptedBytes: ByteArray, category: ShoutSMSCategory, phoneNumber: String) {

        when(category) {
            ShoutSMSCategory.CONTENT_COMPRESSED -> contentMessageUtils.handleDecryptedMessage(decryptedBytes, phoneNumber, true)
            ShoutSMSCategory.CONTENT_UNCOMPRESSED-> contentMessageUtils.handleDecryptedMessage(decryptedBytes, phoneNumber, false)
            ShoutSMSCategory.ERROR -> errorMessageUtils.handleDecryptedMessage(decryptedBytes, phoneNumber)
            ShoutSMSCategory.DATA -> dataMessageUtils.handleDecryptedMessage(decryptedBytes, phoneNumber)
        }
    }

}
