package tools.shout.mobile.utils.encryption

import android.content.Context
import androidx.room.ProvidedTypeConverter
import androidx.room.TypeConverter
import tools.shout.mobile.encryption.KeystoreHelpers

private const val KEY_ALIAS_USER_DATA = "UserDataKey"

@JvmInline
value class EncryptableCurve25519PrivateKey(private val keyBytes: ByteArray) {

    fun getKeyBytes(): ByteArray {
        return keyBytes
    }

    fun fill(element: Byte) {
        keyBytes.fill(element)
    }

}

@JvmInline
value class EncryptableString(private val plaintext: String) {

    fun toByteArray(): ByteArray {
        return plaintext.toByteArray(Charsets.UTF_8)
    }

    override fun toString(): String {
        return plaintext
    }

}


@ProvidedTypeConverter
class DataProtectionUtils(private val context: Context) {

    @TypeConverter
    fun encryptProtectedText(encryptableString: EncryptableString?): ByteArray? {
        if (encryptableString == null) return null
        return KeystoreHelpers.encryptWithKeyStore(context, encryptableString.toByteArray(), KEY_ALIAS_USER_DATA)
    }

    @TypeConverter
    fun decryptProtectedText(bytes: ByteArray?): EncryptableString? {
        if (bytes == null) return null
        val decryptedBytes = KeystoreHelpers.decryptWithKeyStore(bytes, KEY_ALIAS_USER_DATA)
        val decryptedText = decryptedBytes!!.toString(Charsets.UTF_8)
        return EncryptableString(decryptedText)
    }

    @TypeConverter
    fun encryptKey(plainbytesKey: EncryptableCurve25519PrivateKey?): ByteArray? {
        if (plainbytesKey == null) return null
        return KeystoreHelpers.encryptWithKeyStore(context, plainbytesKey.getKeyBytes(), KEY_ALIAS_USER_DATA)
    }

    @TypeConverter
    fun decryptKey(encryptedKey: ByteArray?): EncryptableCurve25519PrivateKey? {
        if (encryptedKey == null) return null
        val decryptedBytes = KeystoreHelpers.decryptWithKeyStore(encryptedKey, KEY_ALIAS_USER_DATA)
        return EncryptableCurve25519PrivateKey(decryptedBytes!!)
    }


}

