import android.content.Context
import org.fossify.messages.extensions.keyUtils
import org.gisa.shout.Constants
import java.nio.charset.StandardCharsets
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import java.util.UUID
import javax.crypto.KeyAgreement
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class Handshake1_5Utils(val context: Context) {
    val ELLIPTIC_CURVE_DIFFIE_HELLMAN = "x25519"
    val MESSAGE_DIGEST_ALGORITHM = "SHA-256"
    val SECRET_KEY_FACTORY_ALGORITHM = "PBKDF2withHmacSHA256"

    val keyUtils = context.keyUtils


    fun issuePublicAndPrivateKeysForHandshake(): KeyPair? {
        val keyPairGenerator = KeyPairGenerator.getInstance(ELLIPTIC_CURVE_DIFFIE_HELLMAN)
        val pair = keyPairGenerator.generateKeyPair()
        return pair
    }

    fun hashPublicKeyForSessionInvitation(publicKeyBytes: ByteArray): String {
        val md = MessageDigest.getInstance(MESSAGE_DIGEST_ALGORITHM)
        val digest = md.digest(publicKeyBytes)
        return digest.fold("", { str, it -> str + "%02x".format(it) })
    }

    fun issueUniqueSessionIdentifier(): UUID {
        return UUID.randomUUID()
    }

    fun combineKeysIntoSharedSecret(localPrivateKey: ECPrivateKey, remotePublicKey: ECPublicKey): SecretKey? {
        val ka = KeyAgreement.getInstance(ELLIPTIC_CURVE_DIFFIE_HELLMAN)
        ka.init(localPrivateKey)

        //calculate DH secret from my private and received public
        ka.doPhase(remotePublicKey, true)

        val secret = ka.generateSecret()
        val secretChars = keyUtils.bytesToBase64String(secret).toCharArray()

        // Derive AES key from secret via PBKDF2 (with HMAC SHA256)
        val skf = SecretKeyFactory.getInstance(SECRET_KEY_FACTORY_ALGORITHM)

        //input params are password(the diffie-hellman key), salt, #ofIterations, outputSize
        val ks = PBEKeySpec(
            secretChars, Constants.PBKDF2_SALT.toByteArray(
                StandardCharsets.UTF_8
            ), 1024, 256
        )

        return skf.generateSecret(ks)
    }

    fun verifyHashFromInvitationMatches(): Boolean {
        TODO("Not yet implemented")
    }

    fun issueVerificationCode(): Int {
        TODO("Not yet implemented")
    }


}
