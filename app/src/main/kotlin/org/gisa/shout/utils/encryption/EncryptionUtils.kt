package org.gisa.shout.utils.encryption

import android.content.Context
import org.gisa.shout.ratchets.Ratchets
import org.operatorfoundation.ratchet.PlaintextMessage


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
