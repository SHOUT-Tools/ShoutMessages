package org.gisa.shout.services.encryption

import android.content.Context
import org.fossify.messages.models.shout.ThreadId
import org.gisa.shout.Constants
import org.gisa.shout.Constants.MESSAGE_AUTH_LENGTH
import org.gisa.shout.Constants.MESSAGE_NONCE_LENGTH
import org.gisa.shout.encryption.AesGcmCipher
import org.gisa.shout.models.ShoutSessionId
import java.security.KeyPair
import java.security.SecureRandom


interface ShoutEncryptionUtils {
    fun encrypt(plaintext: String, threadId: ThreadId): List<String>
    fun issuePublicAndPrivateKeysForHandshake(): KeyPair?
}

enum class PublicOrPrivate {
    PUBLIC, PRIVATE
}

typealias EncryptedStringChunk = String

class EncryptionUtils(val context: Context) {

    private val MAX_CONTENT_LENGTH_PER_PART = Constants.ENCODED_SMS_SPLIT_LEN
    private val VALID_MESSAGE_TYPES = listOf<Int>(0, 1, 2)



    fun encryptWithCipher(plainBytes: ByteArray, sessionId: ShoutSessionId): ByteArray {
        // TODO: Replace this sessionId lookup with ratchet and whatever it requires.
        // TODO: Guardrails in case we try to encrypt with a nonexistent or bobus session.

        val newCipher = AesGcmCipher(sessionId, context)
        return newCipher.doEncrypt(plainBytes)
    }

    fun secureCiphertextWithEntropyAndAuth(basicCipherBytes: ByteArray): ByteArray {
//        val nonce = getNonce()
//        val auth = getAuth()
//        val concatenated = nonce.plus(basicCipherBytes).plus(auth)
//

        return basicCipherBytes
    }

    fun getNonce(): ByteArray {
        val bytes = ByteArray(MESSAGE_NONCE_LENGTH)
        SecureRandom.getInstanceStrong().nextBytes(bytes)
        return bytes
    }

    fun getAuth(): ByteArray {
        val bytes = ByteArray(MESSAGE_AUTH_LENGTH)
        // TODO: Populate this with Operator's message auth key.
        return bytes
    }
    fun decryptWithSecret(ciphertext: ByteArray, sessionId: ShoutSessionId): ByteArray {
        val newCipher = AesGcmCipher(sessionId, context)
        return newCipher.doDecrypt(ciphertext)
    }

}
