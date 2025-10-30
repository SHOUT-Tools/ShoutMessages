//package org.gisa.shout.services.encryption
//
//import android.content.Context
//import android.content.SharedPreferences
////import dev.spght.encryptedprefs.EncryptedSharedPreferences
////import dev.spght.encryptedprefs.MasterKey
//import androidx.core.content.edit
//import org.fossify.commons.extensions.getSharedPrefs
//import org.gisa.shout.services.codec.ThreadId
//import java.security.KeyFactory
//import java.security.KeyPair
//import java.security.PrivateKey
//import java.security.PublicKey
//import java.security.spec.PKCS8EncodedKeySpec
//import java.security.spec.X509EncodedKeySpec
//import javax.crypto.SecretKey
//import javax.crypto.interfaces.DHPrivateKey
//import javax.crypto.interfaces.DHPublicKey
//import javax.crypto.spec.SecretKeySpec
//
//class SecureStorageUtilsOriginal(val context: Context) {
//    private val TEST_WITH_TRADITIONAL_UNENCRYPTED_SHARED_PREFERENCES = true
////    private var masterKey: MasterKey? = null
//    private var prefs: SharedPreferences? = null
//    private val keyUtils: KeyUtils = KeyUtils(context)
//
//    private fun getEncryptedSharedPrefs(context: Context): SharedPreferences {
//        if (TEST_WITH_TRADITIONAL_UNENCRYPTED_SHARED_PREFERENCES) {
//            return context.getSharedPrefs()
//        }
//        return context.getSharedPrefs()
//
////        if (masterKey == null) {
////            masterKey = MasterKey.Builder(context)
////                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
////                .build()
////        }
////
////        if (prefs == null) {
////            prefs = EncryptedSharedPreferences.create(
////                context,
////                Constants.PREFS_FILENAME,
////                masterKey!!,
////                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
////                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
////            )
////        }
////        return prefs!!
//    }
//
//
//    private fun putKeyString(identifier: ShoutKeyType, key:String, threadId: ThreadId) {
//        try {
//            val lookupKey = identifier.toName(threadId)
//            getEncryptedSharedPrefs(context).edit(commit = true) { putString(lookupKey, key ) }
//        }
//        catch(e: Exception) {
//            print(e.stackTrace)
//        }
//    }
//
//    private fun getKeyString(identifier: ShoutKeyType, threadId: ThreadId): String? {
//        try {
//            val lookupKey = identifier.toName(threadId)
//            return getEncryptedSharedPrefs(context).getString(lookupKey, null)
//        }
//        catch(e: Exception) {
//            print(e.stackTrace)
//            return null
//        }
//    }
//
//    // Public functions.
//
//    fun putLongtermKeypairForConvo(keyPair: KeyPair, threadId: ThreadId) {
//        try {
//            val private = keyPair.private as DHPrivateKey
//            val public = keyPair.public as DHPublicKey
//
//            val privateEncoded = private.encoded
//            val publicEncoded = public.encoded
//
//            val publicEncodedBase64 = keyUtils.bytesToBase64String(publicEncoded)
//            val privateEncodedBase64 = keyUtils.bytesToBase64String(privateEncoded)
//
//            if (publicEncodedBase64.isEmpty() || privateEncodedBase64.isEmpty()) {
//                throw Exception("Was missing one of the encoded keys we needed to store.")
//            }
//
//            putKeyString(ShoutKeyType.PUBLIC_KEY_LOCAL_LONGTERM, publicEncodedBase64, threadId)
//            putKeyString(ShoutKeyType.PRIVATE_KEY_LONGTERM, privateEncodedBase64, threadId)
//        }
//        catch(e: Exception) {
//            print(e.stackTrace)
//        }
//    }
//
//    fun getLongtermPublicKeyForConvo(threadId: ThreadId): PublicKey {
//        val publicEncodedBase64 = getKeyString(ShoutKeyType.PUBLIC_KEY_LOCAL_LONGTERM, threadId)
//        if (publicEncodedBase64 == null) {
//            throw Error("Could not retrieve base64 public key, it was blank.")
//        }
//        val decoded = keyUtils.decode(publicEncodedBase64)
//        val spec = X509EncodedKeySpec(decoded)
//        return KeyFactory.getInstance("DH").generatePublic(spec)
//
//    }
//
//    fun getLongtermPrivatekeyForConvo(threadId: ThreadId): PrivateKey {
//        val privateEncodedBase64 = getKeyString(ShoutKeyType.PRIVATE_KEY_LONGTERM, threadId)
//        if (privateEncodedBase64 == null) {
//            throw Error("Could not retrieve base64 private key, it was blank.")
//        }
//        val decoded = keyUtils.decode(privateEncodedBase64)
//        val spec = PKCS8EncodedKeySpec(decoded)
//        return KeyFactory.getInstance("DH").generatePrivate(spec)
//    }
//
//    fun putLatestMessageKey(messageKey: SecretKey, threadId: ThreadId) {
//        val encoded = messageKey.encoded
//        val asBase64 = keyUtils.bytesToBase64String(encoded)
//        putKeyString(ShoutKeyType.MESSAGE_KEY, asBase64, threadId)
//    }
//
//    fun getLatestMessageKey(threadId: ThreadId): SecretKey {
//        val messageKeyEncodedBase64 = getKeyString(ShoutKeyType.MESSAGE_KEY, threadId)
//        if (messageKeyEncodedBase64 == null) {
//            throw Error("Could not get latest message key")
//        }
//        val decoded = keyUtils.decode(messageKeyEncodedBase64)
//        return SecretKeySpec(decoded, "AES")
//    }
//
//    // This is for testing.
//    fun getTestKey(threadId: ThreadId): String? {
//        return getKeyString(ShoutKeyType.TEST, threadId)
//    }
//
//    fun putTestKey(text: String, threadId: ThreadId) {
//        putKeyString(ShoutKeyType.TEST, text, threadId)
//    }
//
//    fun clear() {
//        getEncryptedSharedPrefs(context).edit().clear().commit()
//    }
//
//}
//
//enum class ShoutKeyType(val root: String) {
//    PRIVATE_KEY_LONGTERM("privateKey"),
//    PRIVATE_KEY_EPHEMERAL("privateKeyEphemeral"),
//    PUBLIC_KEY_LOCAL_LONGTERM("publicKeyLocalLongterm"),    // Not needed for Shout 2.0?
//    PUBLIC_KEY_REMOTE_LONGTERM("publicKeyRemoteLongterm"),
//    PUBLIC_KEY_REMOTE_EPHEMERAL("publicKeyRemoteEphemeral"),
//    ROOT_KEY("rootKey"),
//    CHAIN_KEY("chainKey"),
//    MESSAGE_NUMBER("messageNumber"),
//    MESSAGE_KEY("messageKey"),
//    TEST("test")
//}
//
//fun ShoutKeyType.toName(threadId: ThreadId): String {
//    return "${versionPrefix}${this.root}_${threadId.toString()}"
//}
