package org.gisa.shout.handshake

import android.content.Context
import androidx.room.Entity
import androidx.room.PrimaryKey
import org.fossify.messages.databases.MessagesDatabase
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.utils.encryption.ProtectablePrivateKey
import org.operatorfoundation.madh.Curve25519KeyPair
import org.operatorfoundation.madh.Curve25519PrivateKey
import org.operatorfoundation.madh.Curve25519PublicKey


@Entity
data class ShoutKeystore(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val sessionId: Long,
    val address: String,
    val publicKey: ByteArray? = null,
    var privateKey: ProtectablePrivateKey? = null,
    var remotePublicKey: ByteArray? = null
) {

    fun update(context: Context) {
        return MessagesDatabase.getInstance(context).KeystoreDAO()
            .update(this)
    }

    fun save(context: Context) {
        return MessagesDatabase.getInstance(context).KeystoreDAO()
            .insertOrUpdate(this)
    }

    companion object {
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

        fun computeECDH(context: Context, sessionId: ShoutSessionId, publicKey: Curve25519PublicKey): ByteArray {
            return MessagesDatabase.getInstance(context).KeystoreDAO()
                .fetchWithPrivateKey(sessionId)?.run {
                    ecdh(Curve25519PrivateKey(
                        this.privateKey!!.keyBytes)
                        , publicKey)
                } ?: throw Exception("No private key found for session $sessionId")
        }

        fun get(context: Context, sessionId: ShoutSessionId): ShoutKeystore? {
            return MessagesDatabase.getInstance(context).KeystoreDAO()
                .fetchWithoutPrivateKey(sessionId)
        }
        fun get(context: Context, address: String): ShoutKeystore? {
            return MessagesDatabase.getInstance(context).KeystoreDAO()
                .fetchWithoutPrivateKey(address)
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
            MessagesDatabase.getInstance(context).KeystoreDAO().delete(address)
        }

        fun clearAll(context: Context) {
            MessagesDatabase.getInstance(context).KeystoreDAO().clear()
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as ShoutKeystore

        if (id != other.id) return false
        if (sessionId != other.sessionId) return false
        if (address != other.address) return false
        if (!publicKey.contentEquals(other.publicKey)) return false
        if (!privateKey?.keyBytes.contentEquals(other.privateKey?.keyBytes)) return false
        if (!remotePublicKey.contentEquals(other.remotePublicKey)) return false

        return true
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + sessionId.hashCode()
        result = 31 * result + address.hashCode()
        result = 31 * result + (publicKey?.contentHashCode() ?: 0)
        result = 31 * result + (privateKey?.contentHashCode() ?: 0)
        result = 31 * result + (remotePublicKey?.contentHashCode() ?: 0)
        return result
    }
}

