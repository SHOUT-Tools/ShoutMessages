//package org.gisa.shout.services.session
//
//import android.content.Context
//import org.fossify.messages.extensions.keyUtils
//import org.gisa.shout.Constants
//import org.gisa.shout.services.encryption.KeyUtils
//import java.nio.charset.StandardCharsets
//import java.security.KeyPair
//import java.security.KeyPairGenerator
//import java.security.SecureRandom
//import javax.crypto.KeyAgreement
//import javax.crypto.SecretKeyFactory
//import javax.crypto.spec.DHParameterSpec
//import javax.crypto.spec.PBEKeySpec
//import java.security.PrivateKey
//import java.security.PublicKey
//import javax.crypto.SecretKey
//
//
//class HandshakeOriginalUtils(val context: Context) {
//
//    val keyUtils: KeyUtils = context.keyUtils
//
//    fun issuePublicAndPrivateKeysForHandshake(): KeyPair? {
//        //https://developer.android.com/reference/java/security/KeyPairGenerator#getInstance(java.lang.String)
//        val keygen = KeyPairGenerator.getInstance(KeyUtils.AlgorithmEnum.DH.asString)
//
//        // NOTE: Passing in pre-generated parameters for p/g required to initialize quickly on mobile.
//        val p = keyUtils.getFastPrefabBigPrimeNumber()
//        val g = keyUtils.getFastPrefabGenerator()
//        keygen.initialize(DHParameterSpec(p, g, Constants.DH_l), SecureRandom())
//
//        // Generate key pair
//        //https://developer.android.com/reference/java/security/KeyPairGenerator#generateKeyPair()
//        val newKeyPair = keygen.generateKeyPair() // We now have private and public key component for DiffieHellman
//        return newKeyPair
//    }
//
//    fun combineKeysIntoSharedSecret(localkey: PrivateKey, remoteKey: PublicKey): SecretKey? {
//        // Complete exchange, derive AES secret via PBKDF2, and return a DH message key we can store
//
//        val ka = KeyAgreement.getInstance(KeyUtils.AlgorithmEnum.DH.asString)
//        ka.init(localkey)
//
//        //calculate DH secret from my private and received public
//        ka.doPhase(remoteKey, true)
//
//        val secret = ka.generateSecret()
//        val secretChars = keyUtils.bytesToBase64String(secret).toCharArray()
//
//        // Derive AES key from secret via PBKDF2 (with HMAC SHA256)
//        val skf = SecretKeyFactory.getInstance(KeyUtils.AlgorithmEnum.PBKDF2withHmacSHA256.asString)
//
//        //input params are password(the diffie-hellman key), salt, #ofIterations, outputSize
//        val ks = PBEKeySpec(
//            secretChars, Constants.PBKDF2_SALT.toByteArray(
//                StandardCharsets.UTF_8
//            ), 1024, 256
//        )
//
//        return skf.generateSecret(ks)
//    }
//
//
//}
