package org.gisa.shout.utils.encryption

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.room.TypeConverter
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val SECURITY_PROVIDER = "AndroidKeyStore"
private const val SECURITY_KEY_ALIAS = "SecurityKey"
private const val SECURITY_KEY_LENGTH = 256

const val SECURITY_KEY_TRANSFORMATION = "AES/GCM/NoPadding"


private const val IV_SIZE = 12

@JvmInline
value class ProtectablePrivateKey(val keyBytes: ByteArray): TypeConvertedPrivateKey {

    override fun getBytes(): ByteArray {
        return keyBytes
    }

    fun contentEquals(other: ProtectablePrivateKey?): Boolean {
        return keyBytes.contentEquals(other?.keyBytes)
    }

    fun contentHashCode(): Int {
        return keyBytes.hashCode()
    }

}

interface TypeConvertedPrivateKey {

    fun getBytes(): ByteArray

}


class KeystorePrivateKeyConverter {

    @TypeConverter
    fun toDatabase(unprotectedKey: ProtectablePrivateKey): ByteArray {
        val secretKey = getOrCreateSecurityKey()

        val cipher = Cipher.getInstance(SECURITY_KEY_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        val cipherbytes = cipher.doFinal(unprotectedKey.keyBytes)

        val combined = ByteArray(iv.size + cipherbytes.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(cipherbytes, 0, combined, iv.size, cipherbytes.size)

        return combined
    }

    @TypeConverter
    fun fromDatabase(encryptedKey: ByteArray): ProtectablePrivateKey {
        val secretKey = getOrCreateSecurityKey()

        val iv = ByteArray(IV_SIZE)
        val cipherbytes = ByteArray(encryptedKey.size - iv.size)

        System.arraycopy(encryptedKey, 0, iv, 0, IV_SIZE)
        System.arraycopy(encryptedKey, IV_SIZE, cipherbytes, 0, cipherbytes.size)

        val cipher = Cipher.getInstance(SECURITY_KEY_TRANSFORMATION)
        val ivSpec = GCMParameterSpec(128, iv)

        cipher.init(Cipher.DECRYPT_MODE, secretKey, ivSpec)
        val plainbytes = cipher.doFinal(cipherbytes)
        return ProtectablePrivateKey(plainbytes)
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
