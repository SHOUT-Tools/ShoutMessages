package tools.shout.mobile.utils.encryption

import android.content.Context
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

// TODO: Salt?

class KeyDerivationUtils(context: Context) {

    val SALT = "Shout-v1-Salt-SharedKey".toByteArray(Charsets.UTF_8)
    val info = "SHOUT-HANDSHAKE".toByteArray(Charsets.UTF_8)

    fun deriveKeyFromSecret(secret: ByteArray): ByteArray? {
        val secureKeyMaterial = fromSharedKeyMaterial(secret)
        // TODO: Make an AES key from it and return it. Right?
    }

    private fun fromSharedKeyMaterial(sharedSecret: ByteArray): ByteArray {
        var newOutput: ByteArray? = null
        var prk: ByteArray? = null

        try {
            prk = HMAC.perform(SALT, sharedSecret)
            newOutput = HMAC.perform(prk, info + byteArrayOf(0x01))
            return newOutput?.copyOf() ?: throw Exception("Something went wrong")
        } catch (e: Exception) {
            throw e
        } finally {
            prk?.fill(0)
            newOutput?.fill(0)
        }
    }

    private fun getInfo(): ByteArray {
        TODO("SHOUT-HANDSHAKE whatever to bytes")
    }
}

object HMAC {

    val HMAC_ALGORITHM = "HmacSHA256"

    /**
     * HMAC-SHA256 function
     */

    fun perform(key: ByteArray, data: ByteArray): ByteArray
    {
        val copyOfKeyBytes = key.copyOf()
        val copyOfDataBytes = data.copyOf()

        return try {
            val mac = Mac.getInstance(HMAC_ALGORITHM)
            val secretKey = SecretKeySpec(copyOfKeyBytes, HMAC_ALGORITHM)
            mac.init(secretKey)
            mac.doFinal(copyOfDataBytes)
        }
        catch(e: Exception) {
            throw e
        }
        finally {
            copyOfKeyBytes.fill(0)
            copyOfDataBytes.fill(0)
        }
    }
}

object SharedKey {
    const val INFOPREFIX = "SHOUT-SHARED-KEY"
}
