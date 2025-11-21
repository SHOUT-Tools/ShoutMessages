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

//    enum class AlgorithmEnum(val asString: String) {
//        DH("DH"),
//        PBKDF2withHmacSHA256("PBKDF2withHmacSHA256"),
//        AES("AES")
//    }


    fun bytesToBase64String(bytes: ByteArray): String {
        return Base64.Default.encode(bytes)
    }

    fun decode(base64string: String): ByteArray {
        return Base64.Default.decode(base64string)
    }



}
