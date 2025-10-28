import android.content.Context
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.util.UUID

class Handshake1_5Utils(context: Context) {

    fun issuePublicAndPrivateKeysForHandshake(): KeyPair? {
        val keyPairGenerator = KeyPairGenerator.getInstance("x25519")
        val pair = keyPairGenerator.generateKeyPair()
        return pair
    }

    fun hashOfPublicKey(publicKeyBytes: ByteArray): String {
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



}





//
//    // This is what we are actually sending out, per docs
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
//}
