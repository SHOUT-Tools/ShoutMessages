package org.gisa.shout.services.encryption

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import org.fossify.commons.extensions.getSharedPrefs
import org.gisa.shout.Constants
import org.gisa.shout.models.ShoutSessionId
import java.security.KeyFactory
import java.security.KeyPair
import java.security.PrivateKey
import java.security.PublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

// TODO: Add encryption
// TODO: Byte checks of incoming key material in the message handler

enum class ShoutKeyType(val root: String) {
    PRIVATE_KEY_LONGTERM("privateKey"),
    PRIVATE_KEY_EPHEMERAL("privateKeyEphemeral"),
    PUBLIC_KEY_LOCAL_LONGTERM("publicKeyLocalLongterm"),    // Not needed for Shout 2.0?
    PUBLIC_KEY_REMOTE_LONGTERM("publicKeyRemoteLongterm"),
    PUBLIC_KEY_REMOTE_EPHEMERAL("publicKeyRemoteEphemeral"),
    MESSAGE_KEY("messageKey"),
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


    private fun putKeyString(identifier: ShoutKeyType, keyMaterial:String, sessionId: ShoutSessionId) {
        if (keyMaterial.isEmpty()) {
            throw Error("Tried to store key material for $identifier but it was blank")
        }
        val lookupKey = identifier.toName(sessionId)
        getEncryptedSharedPrefs(context).edit(commit = true) { putString(lookupKey, keyMaterial ) }
    }

    private fun getKeyString(identifier: ShoutKeyType, sessionId: ShoutSessionId): String? {
        val lookupKey = identifier.toName(sessionId)
        return getEncryptedSharedPrefs(context).getString(lookupKey, null)
    }

    private fun putKeyBytes(identifier: ShoutKeyType, keyMaterial: ByteArray, sessionId: ShoutSessionId) {
//        identifier.byteLengthRequirement?.let {
//            keyUtils.validateByteLength(identifier, keyMaterial.size)
//        }
        val base64string = keyUtils.bytesToBase64String(keyMaterial)
        putKeyString(identifier, base64string, sessionId)
    }


    // Public functions.

    fun putLongtermKeypairForConvo(keyPair: KeyPair, sessionId: ShoutSessionId) {
        val private = keyPair.private.encoded
        val public = keyPair.public.encoded

        putKeyBytes(ShoutKeyType.PUBLIC_KEY_LOCAL_LONGTERM, public, sessionId)
        putKeyBytes(ShoutKeyType.PRIVATE_KEY_LONGTERM, private, sessionId)
    }

    fun getLongtermPublicKeyForConvo(sessionId: ShoutSessionId): PublicKey {
        val publicEncodedBase64 = getKeyString(ShoutKeyType.PUBLIC_KEY_LOCAL_LONGTERM, sessionId)
        if (publicEncodedBase64 == null) {
            throw Error("Could not retrieve base64 public key, it was blank.")
        }
        val decoded = keyUtils.decode(publicEncodedBase64)
        val spec = X509EncodedKeySpec(decoded)
        return KeyFactory.getInstance("X25519").generatePublic(spec) as PublicKey
    }

    fun getLongtermPrivatekeyForConvo(sessionId: ShoutSessionId): PrivateKey {
        val privateEncodedBase64 = getKeyString(ShoutKeyType.PRIVATE_KEY_LONGTERM, sessionId)
        if (privateEncodedBase64 == null) {
            throw Error("Could not retrieve base64 private key, it was blank.")
        }
        val decoded = keyUtils.decode(privateEncodedBase64)
        val spec = PKCS8EncodedKeySpec(decoded)
        return KeyFactory.getInstance("X25519").generatePrivate(spec) as PrivateKey
    }

    fun putLatestMessageKey(messageKey: SecretKey, sessionId: ShoutSessionId) {
        val encoded = messageKey.encoded
        val asBase64 = keyUtils.bytesToBase64String(encoded)
        putKeyString(ShoutKeyType.MESSAGE_KEY, asBase64, sessionId)
    }

    fun getLatestMessageKey(sessionId: ShoutSessionId): SecretKey {
        if (Constants.DEMO_VIDEO_MODE) {
            Log.d("SHOUT", "Warning: Shout is running in demo mode.")
            val messageKeyEncodedBase64 = Constants.DEMO_MESSAGE_KEY
            val decoded = keyUtils.decode(messageKeyEncodedBase64)
            return SecretKeySpec(decoded, "AES")
        }

        val messageKeyEncodedBase64 = getKeyString(ShoutKeyType.MESSAGE_KEY, sessionId) ?: throw Error("Could not get latest message key")
        val decoded = keyUtils.decode(messageKeyEncodedBase64)
        return SecretKeySpec(decoded, "AES")
    }


    // This is for testing.
    fun getTestKey(sessionId: ShoutSessionId): String? {
        return getKeyString(ShoutKeyType.TEST, sessionId)
    }

    fun putTestKey(text: String, sessionId: ShoutSessionId) {
        putKeyString(ShoutKeyType.TEST, text, sessionId)
    }

    fun clear() {
        getEncryptedSharedPrefs(context).edit().clear().commit()
    }

}


fun ShoutKeyType.toName(sessionId: ShoutSessionId): String {
    return "${this.root}_${sessionId.toString()}"
}
