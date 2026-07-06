package org.gisa.shout.utils.encryption

import android.content.Context
import androidx.room.ProvidedTypeConverter
import androidx.room.TypeConverter
import org.gisa.shout.encryption.KeystoreHelpers

private const val KEY_ALIAS_USER_DATA = "UserDataKey"

@JvmInline
value class EncryptableCurve25519PrivateKey(private val keyBytes: ByteArray) {

    fun getKeyBytes(): ByteArray {
        return keyBytes
    }

    fun zeroize() {
        keyBytes.fill(0)
    }

}

@JvmInline
value class ProtectedString(private val plaintext: String) {

    fun getBytes(): ByteArray {
        return plaintext.toByteArray(Charsets.UTF_8)
    }

    override fun toString(): String {
        return plaintext
    }

}
//
//
//@ProvidedTypeConverter
//class DataProtectionUtils(private val context: Context) {
//
//
//    @TypeConverter
//    fun encryptProtectedText(protectedString: ProtectedString?): ByteArray? {
//        if (protectedString == null) return null
//        return KeystoreHelpers.encryptWithKeyStore(context, protectedString.getBytes(), KEY_ALIAS_USER_DATA)
//    }
//
//    @TypeConverter
//    fun decryptProtectedText(bytes: ByteArray?): ProtectedString? {
//        if (bytes == null) return null
//        val decryptedBytes = KeystoreHelpers.decryptWithKeyStore(bytes, KEY_ALIAS_USER_DATA)
//        val decryptedText = decryptedBytes!!.toString(Charsets.UTF_8)
//        return ProtectedString(decryptedText)
//    }
//
//    @TypeConverter
//    fun encryptKey(plainbytesKey: EncryptableCurve25519PrivateKey?): ByteArray? {
//        if (plainbytesKey == null) return null
//        return KeystoreHelpers.encryptWithKeyStore(context, plainbytesKey.getKeyBytes(), KEY_ALIAS_USER_DATA)
//    }
//
//    @TypeConverter
//    fun decryptKey(encryptedKey: ByteArray?): EncryptableCurve25519PrivateKey? {
//        if (encryptedKey == null) return null
//        val decryptedBytes = KeystoreHelpers.decryptWithKeyStore(encryptedKey, KEY_ALIAS_USER_DATA)
//        return EncryptableCurve25519PrivateKey(decryptedBytes!!)
//    }
//
//
//}
//

