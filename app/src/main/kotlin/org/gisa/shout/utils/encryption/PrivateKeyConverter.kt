package org.gisa.shout.utils.encryption

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.room.TypeConverter
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.IvParameterSpec

private const val SECURITY_PROVIDER = "AndroidKeyStore"
private const val SECURITY_KEY_ALIAS = "SecurityKey"
private const val SECURITY_KEY_LENGTH = 256

private const val IV_SIZE = 16

@JvmInline
value class KeyStoreScrambledPrivateKey(val keyBytes: ByteArray): IBoxedPrivateKey {

    override fun getBytes(): ByteArray {
        return keyBytes
    }
}

@JvmInline
value class UsablePrivateKey(val keyBytes: ByteArray): IBoxedPrivateKey {

    override fun getBytes(): ByteArray {
        return keyBytes
    }

}

interface IBoxedPrivateKey {

    fun getBytes(): ByteArray

}

class PrivateKeyConverter {

    @TypeConverter
    fun plaintextKeyToEncryptedKey(plainbytesKey: UsablePrivateKey): KeyStoreScrambledPrivateKey {
        return encryptPrivateKey(plainbytesKey, getOrCreateSecurityKey())
    }

    @TypeConverter
    fun encryptedKeyToPlaintext(encryptedKey: KeyStoreScrambledPrivateKey): UsablePrivateKey {
        return decryptPrivateKey(encryptedKey, getOrCreateSecurityKey())
    }

    private fun encryptPrivateKey(plainbytesKey: UsablePrivateKey, secretKey: SecretKey): KeyStoreScrambledPrivateKey {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        val cipherbytes = cipher.doFinal(plainbytesKey.keyBytes)

        val combined = ByteArray(iv.size + cipherbytes.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(cipherbytes, 0, combined, iv.size, cipherbytes.size)

        return KeyStoreScrambledPrivateKey(combined)
    }

    private fun decryptPrivateKey(combined: KeyStoreScrambledPrivateKey, secretKey: SecretKey): UsablePrivateKey {
        val iv = ByteArray(IV_SIZE)
        val cipherbytes = ByteArray(combined.keyBytes.size - iv.size)

        System.arraycopy(combined, 0, iv, 0, IV_SIZE)
        System.arraycopy(combined, IV_SIZE, cipherbytes, 0, cipherbytes.size)

        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        val ivSpec = IvParameterSpec(iv)

        cipher.init(Cipher.DECRYPT_MODE, secretKey, ivSpec)
        val plainbytes = cipher.doFinal(cipherbytes)
        return UsablePrivateKey(plainbytes)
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
