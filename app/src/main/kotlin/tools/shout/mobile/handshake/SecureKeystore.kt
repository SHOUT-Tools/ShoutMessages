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
    var remoteLongtermPublicKey: ByteArray? = null, // TODO: See if we should delete
    var ephemeralPublicKey: ByteArray? = null,  // Stored unencrypted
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
        fun getLimited(context: Context, sessionId: SecureSessionId): SecureKeystore? {
            return MessagesDatabase.getInstance(context).ShoutKeystoreDAO()
                .fetchEverythingExceptPrivateKeysForSecurityReasons(sessionId)
        }
        fun getLimited(context: Context, address: String): SecureKeystore? {
            return MessagesDatabase.getInstance(context).ShoutKeystoreDAO()
                .fetchEverythingExceptPrivateKeysForSecurityReasons(address)
        }

        fun getWithPrivateKeys(context: Context, sessionId: SecureSessionId): SecureKeystore? {
            return MessagesDatabase.getInstance(context).ShoutKeystoreDAO()
                .fetchWithAllFields(sessionId)
        }

        fun clear(context: Context, address: String) {
            MessagesDatabase.getInstance(context).ShoutKeystoreDAO().delete(address)
        }

        fun clearAll(context: Context) {
            MessagesDatabase.getInstance(context).ShoutKeystoreDAO().clear()
        }
    }
}
