package org.gisa.shout.utils.encryption

import android.content.Context
//import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.fossify.messages.extensions.keyUtils
import org.fossify.messages.extensions.securePrefs
import org.gisa.shout.handshake.ShoutKeystore
import org.gisa.shout.models.ShoutSessionId
import org.operatorfoundation.madh.Curve25519PublicKey
import org.operatorfoundation.madh.MADH
import java.security.MessageDigest

class KeyAgreementUtils(val context: Context) {

    val MESSAGE_DIGEST_ALGORITHM = "SHA-256"
    val SECRET_KEY_FACTORY_ALGORITHM = "PBKDF2withHmacSHA256"

    val keyUtils = context.keyUtils
    val securePrefs = context.securePrefs

    fun issueAndStashKeys(sessionId: ShoutSessionId, address: String): ShoutKeystore {
        return securePrefs.putLongtermKeypairForConvo(MADH.generateKeypair(), sessionId, address)
    }


    fun hashPublicKeyForVerification(publicKey: Curve25519PublicKey): ByteArray {
        val publicKeyBytes = publicKey.bytes
        val md = MessageDigest.getInstance(MESSAGE_DIGEST_ALGORITHM)
        return md.digest(publicKeyBytes)
    }

    /**
     * Borrowed from Operator Ratchet
     * Perform Elliptic Curve Diffie-Hellman key exchange using BouncyCastle
     */
    fun combineKeysIntoSharedSecret(
        remotePublicKey: Curve25519PublicKey,
        sessionId: ShoutSessionId,
    ): ByteArray {
        return try {
            ShoutKeystore.computeECDH(context, sessionId, remotePublicKey)
        } catch(e: Exception) {
            e.printStackTrace()
            throw e
        }
    }


    


}
