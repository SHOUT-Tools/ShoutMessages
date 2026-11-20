package tools.shout.mobile.utils.encryption

import android.content.Context
import org.fossify.messages.databases.MessagesDatabase
//import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.fossify.messages.extensions.securePrefs
import org.operatorfoundation.madh.Curve25519KeyPair
import org.operatorfoundation.madh.Curve25519PrivateKey
import org.operatorfoundation.madh.Curve25519PublicKey
import tools.shout.mobile.models.ShoutSessionId
import org.operatorfoundation.madh.MADH
import tools.shout.mobile.handshake.SecureKeystore
import java.security.Security

// TODO: Consider Ristretto

class KeyAgreementUtils(val context: Context) {

    val securePrefs = context.securePrefs

    fun issueAndStashLongtermKeys(sessionId: ShoutSessionId, phoneNumber: String) {
        securePrefs.putLongtermKeypair(MADH.generateKeypair(), sessionId, phoneNumber)
    }

    fun issueAndStashEphemeralKeys(sessionId: ShoutSessionId, phoneNumber: String) {
        securePrefs.putEphemeralKeypair(MADH.generateKeypair(), sessionId)
    }

    fun performECDH(privateKey: Curve25519PrivateKey, publicKey: Curve25519PublicKey): ByteArray
    {
        // BouncyCastle X25519 key agreement
        val privateKeyBytes = privateKey.bytes
        val publicKeyBytes = publicKey.bytes

        // Ensure we have the correct key sizes
        require(privateKeyBytes.size == 32) { "Private key must be 32 bytes" }
        require(publicKeyBytes.size == 32) { "Public key must be 32 bytes" }

        val sharedSecret = ByteArray(32)
        val successfulKeyAgreement = org.bouncycastle.math.ec.rfc7748.X25519.calculateAgreement(
            privateKeyBytes,
            0,
            publicKeyBytes,
            0,
            sharedSecret,
            0
        )
        if (!successfulKeyAgreement) {
            clearAll(context)
            throw SecurityException("Bad RFC7748 key agreement. Redo handshake.")
        }
        return sharedSecret
    }

    fun get(context: Context, sessionId: ShoutSessionId): SecureKeystore? {
        return MessagesDatabase.getInstance(context).ShoutKeystoreDAO()
            .fetchWithoutPrivateKey(sessionId)
    }
    fun get(context: Context, address: String): SecureKeystore? {
        return MessagesDatabase.getInstance(context).ShoutKeystoreDAO()
            .fetchEverythingExceptPrivateKey(address)
    }

    class ClosableCurve25519KeyPair(private val data: Curve25519KeyPair) : AutoCloseable {
        private var isClosed = false

        fun use(block: (Curve25519KeyPair) -> Unit) {
            if (isClosed) throw IllegalStateException("Attempted to use a closed KeyPair")
            block(data)
        }

        override fun close() {
            if (isClosed) return
            data.publicKey.bytes.fill(0)
            data.privateKey.bytes.fill(0)
            isClosed = true
        }
    }

    fun clear(context: Context, address: String) {
        MessagesDatabase.getInstance(context).ShoutKeystoreDAO().delete(address)
    }

    fun clearAll(context: Context) {
        MessagesDatabase.getInstance(context).ShoutKeystoreDAO().clear()
    }
}

