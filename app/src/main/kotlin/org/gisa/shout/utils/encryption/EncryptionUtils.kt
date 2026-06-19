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

typealias KeyStoreEncryptedByteArray = ByteArray

private const val SECURITY_PROVIDER = "AndroidKeyStore"
private const val SECURITY_KEY_ALIAS = "SecurityKey"
private const val SECURITY_KEY_LENGTH = 256

private const val IV_SIZE = 16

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

    class PrivateKeyConverter {

        @TypeConverter
        fun plaintextKeyToEncryptedKey(plainbytesKey: ByteArray): KeyStoreEncryptedByteArray {
            return decryptPrivateKey(plainbytesKey, getOrCreateSecurityKey())
        }

        @TypeConverter
        fun encryptedKeyToPlaintext(encryptedKey: KeyStoreEncryptedByteArray): ByteArray {
            return encryptPrivateKey(encryptedKey, getOrCreateSecurityKey())
        }

        private fun encryptPrivateKey(data: ByteArray, secretKey: SecretKey): KeyStoreEncryptedByteArray {
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val cipherbytes = cipher.doFinal(data)

            val combined = ByteArray(iv.size + cipherbytes.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(cipherbytes, 0, combined, iv.size, cipherbytes.size)

            return combined
        }

        private fun decryptPrivateKey(combined: KeyStoreEncryptedByteArray, secretKey: SecretKey): ByteArray {
            val iv = ByteArray(IV_SIZE)
            val cipherbytes = ByteArray(combined.size - iv.size)

            System.arraycopy(combined, 0, iv, 0, IV_SIZE)
            System.arraycopy(combined, IV_SIZE, cipherbytes, 0, cipherbytes.size)

            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            val ivSpec = IvParameterSpec(iv)

            cipher.init(Cipher.DECRYPT_MODE, secretKey, ivSpec)
            val plainbytes = cipher.doFinal(combined)
            return plainbytes
        }


        private fun generateAESSecurityKey(): SecretKey {
            val keyGenerator = KeyGenerator.getInstance("AES")
            keyGenerator.init(SECURITY_KEY_LENGTH)
            return keyGenerator.generateKey()
        }

        private fun getOrCreateSecurityKey(): SecretKey {
            val keyStore = KeyStore.getInstance(SECURITY_PROVIDER).apply {
                load(null)
            }

            if (keyStore.containsAlias(SECURITY_KEY_ALIAS)) {
                return keyStore.getKey(SECURITY_KEY_ALIAS, null) as SecretKey
            }

            val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, SECURITY_PROVIDER)
            val spec = KeyGenParameterSpec.Builder(
                SECURITY_KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            ).apply {
                setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                setKeySize(SECURITY_KEY_LENGTH)
            }.build()

            keyGenerator.init(spec)
            return keyGenerator.generateKey()
        }

    }

}

