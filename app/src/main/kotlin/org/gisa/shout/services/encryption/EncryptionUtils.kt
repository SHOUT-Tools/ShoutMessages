package org.gisa.shout.services.encryption

import android.R.id.message
import android.content.Context
import org.fossify.messages.models.shout.ThreadId
import org.gisa.shout.Constants
import org.gisa.shout.Constants.MESSAGE_AUTH_LENGTH
import org.gisa.shout.Constants.MESSAGE_NONCE_LENGTH
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.ratchets.Ratchets
import org.operatorfoundation.ratchet.PlaintextMessage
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

    fun encrypt(message: PlaintextMessage, address: String): ByteArray {
        val ratchet = Ratchets(context, address)
        return ratchet.forSending(message) ?: throw Exception("Payload came back null")
    }

    fun decrypt(ciphertext: ByteArray, address: String): PlaintextMessage {
        val ratchet = Ratchets(context, address)
        return ratchet.forReceiving(ciphertext) ?: throw Exception("Payload came back null")
    }
}
