package org.gisa.shout.services.encryption

import android.content.Context
import org.fossify.messages.extensions.shoutRelationshipsDB
import org.fossify.messages.interfaces.ShoutRelationshipsDao
import org.gisa.shout.Constants
import org.gisa.shout.encryption.AesGcmCipher
import org.gisa.shout.services.codec.ThreadId
import java.security.KeyPair
import kotlin.io.encoding.Base64


interface ShoutEncryptionUtils {
    fun encrypt(plaintext: String, threadId: ThreadId): List<String>
    fun issuePublicAndPrivateKeysForHandshake(): KeyPair?
}

enum class PublicOrPrivate {
    PUBLIC, PRIVATE
}

typealias EncryptedStringChunk = String

class EncryptionOriginalUtils(val context: Context) {

    private val MAX_CONTENT_LENGTH_PER_PART = Constants.ENCODED_SMS_SPLIT_LEN
    private var shoutRelationshipDb: ShoutRelationshipsDao = context.shoutRelationshipsDB

    private val VALID_MESSAGE_TYPES = listOf<Int>(0, 1, 2)

    fun encryptIntoChunks(plaintext: String, threadId: ThreadId): List<EncryptedStringChunk> {
        try {
            val mediaTypeFlag = plaintext.first().toInt()

            if (!VALID_MESSAGE_TYPES.contains(mediaTypeFlag)) {
                throw Error("Tried to encrypt Shout plaintext, but it was missing that digit at the beginning. You know, the one that says if it's a text or picture")
            }

            val encrypted = encryptWithCipher(plaintext, threadId)
            return encrypted.chunked(MAX_CONTENT_LENGTH_PER_PART)

        } catch(e: Exception) {
            print(e.stackTrace)
            return emptyList()
        }
    }


    fun encryptWithCipher(plaintext: String, threadId: ThreadId): String {
        val newCipher = AesGcmCipher(threadId, context)
        val encrypted = newCipher.doEncrypt(plaintext.toByteArray())
        return Base64.encode(encrypted)
    }

    fun decryptWithSecret(ciphertext: ByteArray, threadId: ThreadId): String {
        val newCipher = AesGcmCipher(threadId, context)
        val decrypted = newCipher.doDecrypt(ciphertext)
        return Base64.encode(decrypted)
    }
    
}
