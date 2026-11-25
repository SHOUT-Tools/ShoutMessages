package tools.shout.mobile.utils.encryption

import android.content.Context
import org.bouncycastle.jcajce.provider.symmetric.AES
import org.operatorfoundation.madh.Curve25519PublicKey
import org.operatorfoundation.ratchet.models.PlaintextMessage
import tools.shout.mobile.ratchets.Ratchets
import tools.shout.mobile.ratchets.RatchetEncryptResult
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec


class EncryptionUtils(val context: Context) {

    fun encryptWithRatchet(message: PlaintextMessage, address: String): RatchetEncryptResult {
        val ratchet = Ratchets(context, address)
        return ratchet.forSending(message) ?: throw Exception("Payload came back null")
    }

    fun decryptWithRatchet(ciphertext: ByteArray, address: String, incomingCounter: Int): PlaintextMessage {
        val ratchet = Ratchets(context, address)
        return ratchet.forReceiving(ciphertext, incomingCounter) ?: throw Exception("Payload came back null")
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

    val AES_ENCRYPTION_ALGORITHM = "AES/GCM/NoPadding"
    val IV_LENGTH_BYTES = 12
    val AES_TAG_LENGTH_BITS = 128

    fun encryptEphemeralKey(plainbytes: Curve25519PublicKey, keyBytes: ByteArray): ByteArray {
        val key = SecretKeySpec(keyBytes, "AES")

        val iv = ByteArray(IV_LENGTH_BYTES)
        SecureRandom().nextBytes(iv)

        val cipher = Cipher.getInstance(AES_ENCRYPTION_ALGORITHM)
        val spec = GCMParameterSpec(AES_TAG_LENGTH_BITS, iv)
        cipher.init(Cipher.ENCRYPT_MODE, key, spec)

        val ciphertext = cipher.doFinal(plainbytes.bytes)
        return iv + ciphertext
    }

    fun decryptEphemeralKey(cipherbytes: ByteArray, keyBytes: ByteArray): Curve25519PublicKey {
        val key = SecretKeySpec(keyBytes, "AES")
        val iv = cipherbytes.copyOfRange(0, IV_LENGTH_BYTES)
        val ciphertext = cipherbytes.copyOfRange(IV_LENGTH_BYTES, cipherbytes.size)
        val cipher = Cipher.getInstance(AES_ENCRYPTION_ALGORITHM)
        val spec = GCMParameterSpec(AES_TAG_LENGTH_BITS, iv)
        cipher.init(Cipher.DECRYPT_MODE, key, spec)

        val plainbytes = cipher.doFinal(ciphertext)
        return Curve25519PublicKey(plainbytes)
    }
}
