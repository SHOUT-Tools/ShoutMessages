package org.gisa.shout.handshake

import android.content.Context
import androidx.room.Entity
import androidx.room.PrimaryKey
import org.fossify.messages.databases.MessagesDatabase
import org.fossify.messages.extensions.messagesDB
import org.gisa.shout.models.ShoutSessionId
import org.operatorfoundation.madh.Curve25519KeyPair


@Entity
data class Keystore(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val sessionId: Long,
    val address: String,
    val publicKey: ByteArray? = null,
    val privateKey: ByteArray? = null,
    val remotePublicKey: ByteArray? = null
) {
    suspend fun clear() {
        TODO("Called when verification denied")
        TODO("Called when ratchet begins")
    }


    fun save(context: Context) {
        return MessagesDatabase.getInstance(context).KeystoreDAO()
            .insertOrUpdate(this)
    }

    companion object {
        fun get(context: Context, address: String): Keystore? {
            return MessagesDatabase.getInstance(context).KeystoreDAO()
                .fetch(address)
        }

        fun clear(context: Context) {
            return MessagesDatabase.getInstance(context).KeystoreDAO().clear()
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as Keystore

        if (!publicKey.contentEquals(other.publicKey)) return false
        if (!privateKey.contentEquals(other.privateKey)) return false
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

