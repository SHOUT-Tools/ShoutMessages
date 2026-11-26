package tools.shout.mobile.handshake

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction


@Dao
interface ShoutKeystoreDAO {
    @Transaction
    fun update(keystore: SecureKeystore) {
        fetchWithAllFields(keystore.sessionId)?.let { existing ->
            if (keystore.longtermPrivateKey == null) {
                keystore.longtermPrivateKey = existing.longtermPrivateKey
            }
            if (keystore.ephemeralPrivateKey == null) {
                keystore.ephemeralPrivateKey = existing.ephemeralPrivateKey
            }
            if (keystore.sharedSecret == null) {
                keystore.sharedSecret = existing.sharedSecret
            }
            if (keystore.secretHandshakeKey == null) {
                keystore.secretHandshakeKey = existing.secretHandshakeKey
            }
            if (keystore.ephemeralPublicKey == null) {
                keystore.ephemeralPublicKey = existing.ephemeralPublicKey
            }
            if (keystore.remoteLongtermPublicKey == null) {
                keystore.remoteLongtermPublicKey = existing.remoteLongtermPublicKey
            }
            if (keystore.remoteEphemeralPublicKey == null) {
                keystore.remoteEphemeralPublicKey = existing.remoteEphemeralPublicKey
            }
            insertOrUpdate(keystore)
        } ?: insertOrUpdate(keystore)
    }

    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    fun insertOrUpdate(keystore: SecureKeystore)

    @Query("Select id, longtermPublicKey, remoteLongtermPublicKey, ephemeralPublicKey, remoteEphemeralPublicKey, sessionId, address from SecureKeystore where sessionId = :sessionId")
    fun fetchEverythingExceptPrivateKeysForSecurityReasons(sessionId: Long): SecureKeystore?

    @Query("Select id, longtermPublicKey, remoteLongtermPublicKey, ephemeralPublicKey, remoteEphemeralPublicKey, sessionId, address from SecureKeystore where address = :address")
    fun fetchEverythingExceptPrivateKeysForSecurityReasons(address: String): SecureKeystore?

    @Query("Select * from SecureKeystore where sessionId = :sessionId")
    fun fetchWithAllFields(sessionId: Long): SecureKeystore?

    @Query("Select * from SecureKeystore where address = :address")
    fun fetchWithAllFields(address: String): SecureKeystore?

    @Query("Delete from SecureKeystore")
    fun clear()

    @Query("Delete from SecureKeystore where address = :address")
    fun delete(address: String)
}
