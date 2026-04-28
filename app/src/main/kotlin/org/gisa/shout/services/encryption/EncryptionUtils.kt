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



class EncryptionUtils(val context: Context) {

    fun encrypt(message: PlaintextMessage, address: String): ByteArray {
        val ratchet = Ratchets(context, address)
        return ratchet.forSending(message) ?: throw Exception("Payload came back null")
    }

    fun decrypt(ciphertext: ByteArray, address: String): PlaintextMessage {
        val ratchet = Ratchets(context, address)
        return ratchet.forReceiving(ciphertext) ?: throw Exception("Payload came back null")
    }
}
