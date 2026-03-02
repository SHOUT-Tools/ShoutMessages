package org.gisa.shout.services.encryption

import android.content.Context
import org.bouncycastle.crypto.digests.SHA224Digest
import org.bouncycastle.crypto.generators.HKDFBytesGenerator
import org.bouncycastle.crypto.params.HKDFParameters
//import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.fossify.messages.extensions.keyUtils
import org.fossify.messages.extensions.securePrefs
import org.gisa.shout.Constants
import org.gisa.shout.models.ShoutSessionId
import org.operatorfoundation.madh.Curve25519KeyPair
import org.operatorfoundation.madh.Curve25519PrivateKey
import org.operatorfoundation.madh.Curve25519PublicKey
import org.operatorfoundation.madh.MADH
import java.nio.charset.StandardCharsets
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import javax.crypto.KeyAgreement
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class KeyAgreementUtils(val context: Context) {

    val ELLIPTIC_CURVE_DIFFIE_HELLMAN = "X25519"
    val MESSAGE_DIGEST_ALGORITHM = "SHA-256"
    val SECRET_KEY_FACTORY_ALGORITHM = "PBKDF2withHmacSHA256"

    val keyUtils = context.keyUtils
    val securePrefs = context.securePrefs

    fun issueAndStashKeys(sessionId: ShoutSessionId): Curve25519KeyPair {
        val newKeyPair = issuePublicAndPrivateKeysForHandshake()
        newKeyPair?.let {
            securePrefs.putLongtermKeypairForConvo(it, sessionId)
        } ?: {
            throw Error("Failed to issue a new keypair for session ID $sessionId")
        }
        return newKeyPair!!
    }

    fun issuePublicAndPrivateKeysForHandshake(): Curve25519KeyPair {
        return MADH.generateKeypair()
    }

//    fun issuePublicAndPrivateKeysForHandshake(): KeyPair? {
//        val keyPairGenerator = KeyPairGenerator.getInstance(ELLIPTIC_CURVE_DIFFIE_HELLMAN, BouncyCastleProvider.PROVIDER_NAME)
//        val pair = keyPairGenerator.generateKeyPair()
//        return pair
//    }

    fun hashPublicKeyForSessionInvitation(publicKey: Curve25519PublicKey): ByteArray {
        val publicKeyBytes = publicKey.bytes
        val md = MessageDigest.getInstance(MESSAGE_DIGEST_ALGORITHM)
        return md.digest(publicKeyBytes)
    }

    /**
     * Borrowed from Operator Ratchet
     * Perform Elliptic Curve Diffie-Hellman key exchange using BouncyCastle
     */
    private fun ecdh(privateKey: Curve25519PrivateKey, publicKey: Curve25519PublicKey): ByteArray
    {
        // BouncyCastle X25519 key agreement
        val privateKeyBytes = privateKey.bytes
        val publicKeyBytes = publicKey.bytes

        // Ensure we have the correct key sizes
        require(privateKeyBytes.size == 32) { "Private key must be 32 bytes" }
        require(publicKeyBytes.size == 32) { "Public key must be 32 bytes" }

        // Perform X25519 scalar multiplication: shared_secret = privateKey * publicKey
        val sharedSecret = ByteArray(32)
        org.bouncycastle.math.ec.rfc7748.X25519.scalarMult(
            privateKeyBytes,
            0,
            publicKeyBytes,
            0,
            sharedSecret,
            0
        )

        return sharedSecret
    }

    fun combineKeysIntoSharedSecret(
        localPrivateKey: Curve25519PrivateKey,
        remotePublicKey: Curve25519PublicKey,
        salt: ByteArray,
        info: ByteArray,
        outputLength: Int = 32,
    ): ByteArray {
//        val ka = KeyAgreement.getInstance("X25519", "BC")
//        ka.init(localPrivateKey)
//
//        //calculate DH secret from my private and received public
//        ka.doPhase(remotePublicKey, true)
//
//        val sharedSecret = ka.generateSecret()
//
//        val keyBytes = MessageDigest
//            .getInstance("SHA-256")
//            .digest(sharedSecret)
//
//        return SecretKeySpec(keyBytes, "AES")

        val sk = ecdh(localPrivateKey, remotePublicKey)
        val params = HKDFParameters(sk, salt, info)

        val generator = HKDFBytesGenerator(SHA224Digest())
        generator.init(params)

        val skBuffer = ByteArray(outputLength)
        generator.generateBytes(skBuffer, 0, outputLength)

        return skBuffer
    }

    // TODO: Use the digest described in the design specs
    fun deriveKeyFromSecret(secret: ByteArray): SecretKey {
        val keyFactory = SecretKeyFactory.getInstance(SECRET_KEY_FACTORY_ALGORITHM)
        val secretChars = keyUtils.bytesToBase64String(secret).toCharArray()

        val ks = PBEKeySpec(
            secretChars, Constants.PBKDF2_SALT.toByteArray(
                StandardCharsets.UTF_8
            ), 1024, 256
        )
        return keyFactory.generateSecret(ks)
    }

    fun verifyHashFromInvitationMatches(): Boolean {
        TODO("Not yet implemented")
    }

    fun issueVerificationCode(): Int {
        TODO("Not yet implemented")
    }



}
