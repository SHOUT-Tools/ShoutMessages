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

    // For estimating lengths of encrypted data without touching the ratchet, and for tests
    fun mockEncryptToEstimateLength(data: ByteArray): ByteArray {
        val dummyKeyMaterial = ByteArray(32)
        val dummyData = data.plus(dummyKeyMaterial)

        val keyGenerator = KeyGenerator.getInstance("AES")
        keyGenerator.init(128)
        val key = keyGenerator.generateKey()
        val disposableCipher = Cipher.getInstance("AES/GCM/NoPadding")
        val ivParameterSpec = IvParameterSpec(ByteArray(16))
        disposableCipher.init(Cipher.ENCRYPT_MODE, key, ivParameterSpec)
        val encryptedPreview = disposableCipher.doFinal(dummyData)
        val dummyAuthTag = ByteArray(16)
        return encryptedPreview.plus(dummyAuthTag)
    }

    fun encryptEphemeralKey(keyToEncrypt: ByteArray, handshakeKey: ByteArray): ByteArray {
        TODO("")
    }

    fun decryptEphemeralKey(key: ByteArray, handshakeKey: ByteArray): ByteArray {
        TODO("")
    }
}
