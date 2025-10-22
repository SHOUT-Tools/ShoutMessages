package org.gisa.shout.encryption

import android.content.Context
import org.gisa.shout.services.encryption.SecureStorageUtilsOriginal
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec

/**
 * This cipher encrypts and decrypts messages using an AES key, and retrieves that key
 * from secure storage.
 *
 * @property threadId The ID in the Room DB for looking up this conversation and contact.
 */

class AesGcmCipher(private val threadId: Long, context: Context) {
    private val prefs: SecureStorageUtilsOriginal = SecureStorageUtilsOriginal(context)

    fun doEncrypt(plaintext: ByteArray): ByteArray {
        try {
            val messageKey = prefs.getLatestMessageKey(threadId)

            val cipher = Cipher.getInstance(CIPHER_ALG)
            cipher.init(Cipher.ENCRYPT_MODE, messageKey)
            val iv = cipher.getIV() // Initialization vector.
            val ciphertext = ByteArray(IV_SIZE + cipher.getOutputSize(plaintext.size))

            // TODO: Is there a safer way to do this in java.security?
            System.arraycopy(iv, 0, ciphertext, 0, IV_SIZE)

            cipher.doFinal(plaintext, 0, plaintext.size, ciphertext, IV_SIZE)
            return ciphertext
        } catch (e: Exception) {
            throw RuntimeException(e)
        }
    }

    fun doDecrypt(ciphertext: ByteArray): ByteArray {
        try {
            val messageKey = prefs.getLatestMessageKey(threadId)

            val cipher = Cipher.getInstance(CIPHER_ALG)
            val gcmParameterSpec =
                GCMParameterSpec(AUTH_TAG_SIZE, ciphertext, 0, IV_SIZE)
            cipher.init(Cipher.DECRYPT_MODE, messageKey, gcmParameterSpec)

            val plaintext = ByteArray(cipher.getOutputSize(ciphertext.size - IV_SIZE))
            cipher.doFinal(ciphertext, IV_SIZE, ciphertext.size - IV_SIZE, plaintext, 0)
            return plaintext
        } catch (e: Exception) {
            throw RuntimeException(e)
        }
    }

    companion object {
        const val IV_SIZE: Int = 12
        private const val AUTH_TAG_SIZE = 128
        private const val CIPHER_ALG = "AES/GCM/NoPadding"
    }
}
