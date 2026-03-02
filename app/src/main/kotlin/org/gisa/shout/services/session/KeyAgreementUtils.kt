import android.content.Context
import org.fossify.messages.extensions.keyUtils
import org.fossify.messages.extensions.securePrefs
import org.gisa.shout.Constants
import org.gisa.shout.models.ShoutSessionId
import org.operatorfoundation.madh.Curve25519KeyPair
import org.operatorfoundation.madh.MADH
import java.nio.charset.StandardCharsets
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.util.UUID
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

//    fun issuePublicAndPrivateKeysForHandshake(): KeyPair? {
//        val keyPairGenerator = KeyPairGenerator.getInstance(ELLIPTIC_CURVE_DIFFIE_HELLMAN, "BC")
//        val pair = keyPairGenerator.generateKeyPair()
//        return pair
//    }

    fun issuePublicAndPrivateKeysForHandshake(): Curve25519KeyPair {
        return MADH.generateKeypair()
    }

    fun hashPublicKeyForSessionInvitation(publicKey: PublicKey): ByteArray {
        val publicKeyBytes = publicKey.encoded
        val md = MessageDigest.getInstance(MESSAGE_DIGEST_ALGORITHM)
        return md.digest(publicKeyBytes)
    }

    fun issueUniqueSessionIdentifier(): UUID {
        return UUID.randomUUID()
    }

    fun combineKeysIntoSharedSecret(localPrivateKey: PrivateKey, remotePublicKey: PublicKey): SecretKey? {
        val ka = KeyAgreement.getInstance(ELLIPTIC_CURVE_DIFFIE_HELLMAN, "BC")
        ka.init(localPrivateKey)

        //calculate DH secret from my private and received public
        ka.doPhase(remotePublicKey, true)

        val sharedSecret = ka.generateSecret()

        val keyBytes = MessageDigest
            .getInstance("SHA-256")
            .digest(sharedSecret)

        return SecretKeySpec(keyBytes, "AES")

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
