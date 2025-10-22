//package org.gisa.shout.services.handshake
//
//import android.content.Context
//import android.util.Base64
//import org.fossify.messages.extensions.keyUtils
//import org.gisa.shout.Constants
//import org.fossify.messages.shout.KeyUtils
//import org.fossify.messages.shout.KeyUtils.AlgorithmEnum
//import java.nio.charset.StandardCharsets
//import java.security.Key
//import java.security.KeyPair
//import java.security.KeyPairGenerator
//import java.security.MessageDigest
//import java.security.spec.ECGenParameterSpec
//import javax.crypto.KeyAgreement
//import javax.crypto.SecretKeyFactory
//import javax.crypto.spec.PBEKeySpec
//import kotlin.uuid.ExperimentalUuidApi
//import kotlin.uuid.Uuid
//
///**
// * The Operator handshake works as follows.
// *
// * 1. Both sides generate both a keypair and a unique session ID
// * 2. Alice sends across a hash of her public key.
// * 3. Bob responds with his own public key and his own unique session id.
// * 4. Alice then sends her own public key (hash?)
// * 5. Bob checks that c matches, where c is a hash of Alice's public key.
// *
// * TODO: Stash these in prefs.
// * TODO: Work out a way for the app to process incoming/outgoing handshake SMS messages.
// */
//
//
//class Handshake1_5Utils(context: Context) {
//
//    val keyUtils: KeyUtils = context.keyUtils
//
//    fun issuePublicAndPrivateKeysForHandshake(): KeyPair? {
//        val keyPairGenerator = KeyPairGenerator.getInstance("x25519")
//        val pair = keyPairGenerator.generateKeyPair()
//        return pair
//    }
//
//    // This is what we are actually sending out, per docs
//    fun hashOfPublicKey(publicKeyBytes: ByteArray): String {
//        val md = MessageDigest.getInstance("SHA-256")
//        val digest = md.digest(publicKeyBytes)
//        return digest.fold("", { str, it -> str + "%02x".format(it) })
//    }
//
//    @OptIn(ExperimentalUuidApi::class)
//    fun issueUniqueSessionIdentifier(): Uuid {
//        return Uuid.random()
//    }
//
//    // TODO: Convert to EC
//    fun combineKeysIntoSharedSecret(yourPrivateKey: Key, theirPublicKey: Key): String? {
//        // Complete exchange, derive AES secret via PBKDF2, and return a DH message key we can store
//
//        val ka = KeyAgreement.getInstance(AlgorithmEnum.DH.asString)
//
//        ka.init(yourPrivateKey)
//
//        //calculate DH secret from my private and received public
//        ka.doPhase(theirPublicKey, true)
//
//        val secret = ka.generateSecret()
//
//        // Derive AES key from secret via PBKDF2 (with HMAC SHA256)
//        val skf = SecretKeyFactory.getInstance(AlgorithmEnum.PBKDF2withHmacSHA256.asString)
//        //input params are password(the diffie-hellman key), salt, #ofIterations, outputSize
//        val ks = PBEKeySpec(
//            String(secret).toCharArray(), Constants.PBKDF2_SALT.toByteArray(
//                StandardCharsets.UTF_8
//            ), 1024, 256
//        )
//        val aesSecret = skf.generateSecret(ks)
//        val sharedMessageKey = aesSecret.encoded
//        return Base64.encodeToString(sharedMessageKey, Base64.DEFAULT)
//    }
//
//    // TODO:
//    fun performVerificationHash() {
//
//    }
//
//    // TODO
//    fun createUniqueSessionId() {
//
//    }
//
//    // TBC...there's a lot here.
//
//
//}
