package org.gisa.shout.services.encryption

import android.content.Context
import org.fossify.messages.extensions.shoutRelationshipsDB
import org.fossify.messages.interfaces.ShoutRelationshipsDao
import org.gisa.shout.Constants
import org.gisa.shout.Constants.MESSAGE_AUTH_LENGTH
import org.gisa.shout.Constants.NONCE_LENGTH
import org.gisa.shout.encryption.AesGcmCipher
import org.gisa.shout.services.codec.ThreadId
import java.security.KeyPair
import java.security.SecureRandom
import kotlin.io.encoding.Base64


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
    private var shoutRelationshipDb: ShoutRelationshipsDao = context.shoutRelationshipsDB

    private val VALID_MESSAGE_TYPES = listOf<Int>(0, 1, 2)

    fun splitIntoChunks(plaintext: String, threadId: ThreadId): List<EncryptedStringChunk> {
        try {
            return plaintext.chunked(MAX_CONTENT_LENGTH_PER_PART)

        } catch(e: Exception) {
            print(e.stackTrace)
            return emptyList()
        }
    }

    fun encryptWithCipher(plaintext: String, threadId: ThreadId): ByteArray {
        val newCipher = AesGcmCipher(threadId, context)
        return newCipher.doEncrypt(plaintext.toByteArray())
    }

    fun secureCiphertextWithEntropyAndAuth(basicCipherBytes: ByteArray): ByteArray {
        val nonce = getNonce()
        val auth = getAuth()
        return nonce + basicCipherBytes + auth
    }

    fun getNonce(): ByteArray {
        val bytes = ByteArray(NONCE_LENGTH)
        SecureRandom.getInstanceStrong().nextBytes(bytes)
        return bytes
    }

    fun getAuth(): ByteArray {
        val bytes = ByteArray(MESSAGE_AUTH_LENGTH)
        // TODO: Populate this with Operator's message auth key.
        return bytes
    }
    fun decryptWithSecret(ciphertext: ByteArray, threadId: ThreadId): String {
        val newCipher = AesGcmCipher(threadId, context)
        val decrypted = newCipher.doDecrypt(ciphertext)
        return Base64.encode(decrypted)
    }
    
}
