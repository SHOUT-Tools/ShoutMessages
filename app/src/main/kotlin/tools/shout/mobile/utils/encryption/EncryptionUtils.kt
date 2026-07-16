package tools.shout.mobile.utils.encryption

import android.content.Context
import org.operatorfoundation.ratchet.PlaintextMessage
import tools.shout.mobile.ratchets.Ratchets
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.IvParameterSpec


class EncryptionUtils(val context: Context) {

    fun encryptMessage(message: PlaintextMessage, address: String): ByteArray {
        val ratchet = Ratchets(context, address)
        return ratchet.forSending(message) ?: throw Exception("Payload came back null")
    }

    fun decryptMessage(ciphertext: ByteArray, address: String): PlaintextMessage {
        val ratchet = Ratchets(context, address)
        return ratchet.forReceiving(ciphertext) ?: throw Exception("Payload came back null")
    }

    // Mostly just for estimating lengths of encrypted data without touching the ratchet
    // TODO: Auth tags per message

    fun encryptWithMockCipher(data: ByteArray): ByteArray {
        val dummyKeyMaterial = ByteArray(32)
        val dummyData = data.plus(dummyKeyMaterial)

        val keyGenerator = KeyGenerator.getInstance("AES")
        keyGenerator.init(128)
        val key = keyGenerator.generateKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val ivParameterSpec = IvParameterSpec(ByteArray(16))
        cipher.init(Cipher.ENCRYPT_MODE, key, ivParameterSpec)
        val encrypted = cipher.doFinal(dummyData)
        return encrypted
    }

}
