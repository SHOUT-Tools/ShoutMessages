package org.gisa.shout.utils.encryption

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.room.TypeConverter
import org.gisa.shout.ratchets.Ratchets
import org.operatorfoundation.ratchet.PlaintextMessage
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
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

    // This function is not actually used in communication with other users. It's for use in
    // tests and in estimating the length of encrypted attachments. This way we don't have to set up
    // and rotate the ratchet, but instead recreate an accurate imitation

    fun encryptWithDisposableCipher(data: ByteArray): ByteArray {
        val keyGenerator = KeyGenerator.getInstance("AES")
        keyGenerator.init(128)
        val key = keyGenerator.generateKey()

        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        val ivParameterSpec = IvParameterSpec(ByteArray(16))
        cipher.init(Cipher.ENCRYPT_MODE, key, ivParameterSpec)
        return cipher.doFinal(data)
    }



}

