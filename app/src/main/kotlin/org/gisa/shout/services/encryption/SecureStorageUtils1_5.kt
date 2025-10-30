package org.gisa.shout.services.encryption

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import org.fossify.commons.extensions.getSharedPrefs
import org.gisa.shout.Constants.STORAGE_VERSION_PREFIX
import org.gisa.shout.services.codec.ThreadId
import java.security.KeyFactory
import java.security.KeyPair
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

// TODO: Add encryption
// TODO: Byte checks of incoming key material in the message handler

enum class ShoutKeyType(val root: String, val byteLengthRequirement: Int? = null) {
    PRIVATE_KEY_LONGTERM("privateKey", 32),
    PRIVATE_KEY_EPHEMERAL("privateKeyEphemeral"),
    PUBLIC_KEY_LOCAL_LONGTERM("publicKeyLocalLongterm", 32),    // Not needed for Shout 2.0?
    PUBLIC_KEY_REMOTE_LONGTERM("publicKeyRemoteLongterm", 32),
    PUBLIC_KEY_REMOTE_EPHEMERAL("publicKeyRemoteEphemeral", 32),
    MESSAGE_KEY("messageKey", 32),
    ROOT_KEY("rootKey"),
    CHAIN_KEY("chainKey"),
    TEST("test")
}

class SecureStorageUtils1_5(val context: Context) {
    private val TEST_WITH_TRADITIONAL_UNENCRYPTED_SHARED_PREFERENCES = true
    //    private var masterKey: MasterKey? = null
    private var prefs: SharedPreferences? = null
    private val keyUtils: KeyUtils = KeyUtils(context)

    private fun getEncryptedSharedPrefs(context: Context): SharedPreferences {
        if (TEST_WITH_TRADITIONAL_UNENCRYPTED_SHARED_PREFERENCES) {
            return context.getSharedPrefs()
        }
        return context.getSharedPrefs()
    }


    private fun putKeyString(identifier: ShoutKeyType, keyMaterial:String, threadId: ThreadId) {
        try {
            val lookupKey = identifier.toName(threadId)
            getEncryptedSharedPrefs(context).edit(commit = true) { putString(lookupKey, keyMaterial ) }
        }
        catch(e: Exception) {
            print(e.stackTrace)
        }
    }

    private fun getKeyString(identifier: ShoutKeyType, threadId: ThreadId): String? {
        try {
            val lookupKey = identifier.toName(threadId)
            return getEncryptedSharedPrefs(context).getString(lookupKey, null)
        }
        catch(e: Exception) {
            print(e.stackTrace)
            return null
        }
    }

    private fun putKeyBytes(identifier: ShoutKeyType, keyMaterial: ByteArray, threadId: ThreadId) {
        identifier.byteLengthRequirement?.let {
            keyUtils.validateByteLength(identifier, keyMaterial.size)
        }
        try {
            val base64string = keyUtils.bytesToBase64String(keyMaterial)
            putKeyString(identifier, base64string, threadId)
        }
        catch(e: Exception) {
            print(e.stackTrace)
        }
    }



    // Public functions.

    fun putLongtermKeypairForConvo(keyPair: KeyPair, threadId: ThreadId) {
        try {
            val private = keyPair.private as ECPrivateKey
            val public = keyPair.public as ECPublicKey

            putKeyBytes(ShoutKeyType.PUBLIC_KEY_LOCAL_LONGTERM, public.encoded, threadId)
            putKeyBytes(ShoutKeyType.PRIVATE_KEY_LONGTERM, private.encoded, threadId)
        }
        catch(e: Exception) {
            print(e.stackTrace)
        }
    }

    fun getLongtermPublicKeyForConvo(threadId: ThreadId): ECPublicKey {
        val publicEncodedBase64 = getKeyString(ShoutKeyType.PUBLIC_KEY_LOCAL_LONGTERM, threadId)
        if (publicEncodedBase64 == null) {
            throw Error("Could not retrieve base64 public key, it was blank.")
        }
        val decoded = keyUtils.decode(publicEncodedBase64)
        val spec = X509EncodedKeySpec(decoded)
        return KeyFactory.getInstance("EC").generatePublic(spec) as ECPublicKey

    }

    fun getLongtermPrivatekeyForConvo(threadId: ThreadId): ECPrivateKey {
        val privateEncodedBase64 = getKeyString(ShoutKeyType.PRIVATE_KEY_LONGTERM, threadId)
        if (privateEncodedBase64 == null) {
            throw Error("Could not retrieve base64 private key, it was blank.")
        }
        val decoded = keyUtils.decode(privateEncodedBase64)
        val spec = PKCS8EncodedKeySpec(decoded)
        return KeyFactory.getInstance("EC").generatePrivate(spec) as ECPrivateKey
    }

    fun putLatestMessageKey(messageKey: SecretKey, threadId: ThreadId) {
        val encoded = messageKey.encoded
        val asBase64 = keyUtils.bytesToBase64String(encoded)
        putKeyString(ShoutKeyType.MESSAGE_KEY, asBase64, threadId)
    }

    fun getLatestMessageKey(threadId: ThreadId): SecretKey {
        val messageKeyEncodedBase64 = getKeyString(ShoutKeyType.MESSAGE_KEY, threadId)
        if (messageKeyEncodedBase64 == null) {
            throw Error("Could not get latest message key")
        }
        val decoded = keyUtils.decode(messageKeyEncodedBase64)
        return SecretKeySpec(decoded, "AES")
    }

    // This is for testing.
    fun getTestKey(threadId: ThreadId): String? {
        return getKeyString(ShoutKeyType.TEST, threadId)
    }

    fun putTestKey(text: String, threadId: ThreadId) {
        putKeyString(ShoutKeyType.TEST, text, threadId)
    }

    fun clear() {
        getEncryptedSharedPrefs(context).edit().clear().commit()
    }

}



fun ShoutKeyType.toName(threadId: ThreadId): String {
    return "${STORAGE_VERSION_PREFIX}${this.root}_${threadId.toString()}"
}
