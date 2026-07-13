package tools.shout.mobile.utils.encryption

import android.content.Context
//import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.fossify.messages.extensions.securePrefs
import tools.shout.mobile.handshake.ShoutKeystore
import tools.shout.mobile.models.ShoutSessionId
import org.operatorfoundation.madh.Curve25519PublicKey
import org.operatorfoundation.madh.MADH
import java.security.MessageDigest

class KeyAgreementUtils(val context: Context) {

    val MESSAGE_DIGEST_ALGORITHM = "SHA-256"

    val securePrefs = context.securePrefs

    fun issueAndStashKeys(sessionId: ShoutSessionId, address: String): ShoutKeystore {
        return securePrefs.putLongtermKeypairForConvo(MADH.generateKeypair(), sessionId, address)
    }

    fun hashPublicKeyForVerification(publicKey: Curve25519PublicKey): ByteArray {
        val publicKeyBytes = publicKey.bytes
        val md = MessageDigest.getInstance(MESSAGE_DIGEST_ALGORITHM)
        return md.digest(publicKeyBytes)
    }



}
