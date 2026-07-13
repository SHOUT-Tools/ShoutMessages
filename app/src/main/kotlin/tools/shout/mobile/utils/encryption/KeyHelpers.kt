package tools.shout.mobile.utils.encryption

import android.content.Context
import kotlin.io.encoding.Base64

class KeyHelpers(val context: Context) {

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
