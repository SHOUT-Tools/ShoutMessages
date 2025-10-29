import android.content.Context
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PublicKey
import java.util.UUID

class Handshake1_5Utils(context: Context) {

    fun issuePublicAndPrivateKeysForHandshake(): KeyPair? {
        val keyPairGenerator = KeyPairGenerator.getInstance("x25519")
        val pair = keyPairGenerator.generateKeyPair()
        return pair
    }

    fun hashPublicKey(publicKeyBytes: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest(publicKeyBytes)
        return digest.fold("", { str, it -> str + "%02x".format(it) })
    }

    fun issueUniqueSessionIdentifier(): UUID {
        return UUID.randomUUID()
    }

    fun issueVerificationCode(): Int {
        TODO("Not yet implemented")
    }

    fun combineKeysIntoSharedSecret(yourPrivateKey: PublicKey, theirPublicKey: PublicKey): String? {
        TODO("Not yet implemented")
    }

    fun verifyInitialHashMatchesPublicKey(): Boolean {
        TODO("Not yet implemented")
    }




}
