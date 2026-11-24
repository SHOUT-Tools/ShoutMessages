package tools.shout.mobile.handshake

import android.content.Context
import androidx.room.Entity
import androidx.room.PrimaryKey
import org.fossify.messages.databases.MessagesDatabase
import tools.shout.mobile.models.SecureSessionId
import tools.shout.mobile.utils.encryption.EncryptableCurve25519PrivateKey


@Entity
class SecureKeystore(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val sessionId: Long,
    val address: String,
    val longtermPublicKey: ByteArray? = null,
    var longtermPrivateKey: EncryptableCurve25519PrivateKey? = null,
    var ephemeralPublicKey: ByteArray? = null,    // TODO: Store encrypted? Let's try no
    var ephemeralPrivateKey: EncryptableCurve25519PrivateKey? = null,
    var remoteEphemeralPublicKey: ByteArray? = null,
    var sharedSecret: ByteArray? = null,
    var secretHandshakeKey: ByteArray? = null

) {

    fun update(context: Context) {
        return MessagesDatabase.getInstance(context).ShoutKeystoreDAO()
            .update(this)
    }

    fun save(context: Context) {
        return MessagesDatabase.getInstance(context).ShoutKeystoreDAO()
            .insertOrUpdate(this)
    }

    companion object {
        fun get(context: Context, sessionId: SecureSessionId): SecureKeystore? {
            return MessagesDatabase.getInstance(context).ShoutKeystoreDAO()
                .fetchWhileLeavingOutPrivateKey(sessionId)
        }
        fun get(context: Context, address: String): SecureKeystore? {
            return MessagesDatabase.getInstance(context).ShoutKeystoreDAO()
                .fetchEverythingExceptPrivateKey(address)
        }
    }
}
