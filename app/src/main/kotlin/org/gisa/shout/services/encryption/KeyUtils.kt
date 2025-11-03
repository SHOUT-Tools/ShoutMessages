package org.gisa.shout.services.encryption

import android.content.Context
import org.gisa.shout.Constants
import java.math.BigInteger
import java.security.Key
import java.security.KeyFactory
import java.security.PublicKey
import java.security.spec.X509EncodedKeySpec
import kotlin.io.encoding.Base64

class KeyUtils(val context: Context) {

    enum class AlgorithmEnum(val asString: String) {
        DH("DH"),
        PBKDF2withHmacSHA256("PBKDF2withHmacSHA256"),
        AES("AES")
    }

    fun recreatePublicKeyFromEncoding(encodedKey: ByteArray): PublicKey {
        val spec = X509EncodedKeySpec(encodedKey)
        return KeyFactory.getInstance("X25519").generatePublic(spec) as PublicKey
    }

    fun tobase64(key: Key): String {
        return bytesToBase64String(key.encoded)
    }

    fun bytesToBase64String(bytes: ByteArray): String {
        return Base64.Default.encode(bytes)
    }

    fun base64ToBytes(base64string: String): ByteArray {
        val byteArray = base64string.toByteArray()
        return Base64.Default.decode(byteArray)
    }

    fun decodeKeyIntegerFromString(string: String): BigInteger {
        return BigInteger(Base64.Default.decode(string))
    }

    fun decode(base64string: String): ByteArray {
        return Base64.Default.decode(base64string)
    }

    fun getKeyFactory(algorithm: AlgorithmEnum): KeyFactory {
        return KeyFactory.getInstance(algorithm.asString)
    }

    fun getFastPrefabBigPrimeNumber(): BigInteger {
        return BigInteger(Constants.DH_p, 16)

    }

    fun getFastPrefabGenerator(): BigInteger {
        return BigInteger.valueOf(Constants.DH_g)
    }


}
