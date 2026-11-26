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
        fetchWithAllFields(keystore.sessionId)?.let {
            keystore.longtermPrivateKey = it.longtermPrivateKey
            insertOrUpdate(keystore)
        } ?: insertOrUpdate(keystore)
    }

    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    fun insertOrUpdate(keystore: SecureKeystore)

    @Query("Select id, longtermPublicKey, remoteLongtermPublicKey, ephemeralPublicKey, remoteEphemeralPublicKey, sessionId, address from SecureKeystore where sessionId = :sessionId")
    fun fetchEverythingExceptPrivateKey(sessionId: Long): SecureKeystore?

    @Query("Select id, longtermPublicKey, remoteLongtermPublicKey, ephemeralPublicKey, remoteEphemeralPublicKey, sessionId, address from SecureKeystore where address = :address")
    fun fetchEverythingExceptPrivateKey(address: String): SecureKeystore?

    @Query("Select * from SecureKeystore where sessionId = :sessionId")
    fun fetchWithAllFields(sessionId: Long): SecureKeystore?

    @Query("Select * from SecureKeystore where address = :address")
    fun fetchWithAllFields(address: String): SecureKeystore?

    @Query("Delete from SecureKeystore")
    fun clear()

    @Query("Delete from SecureKeystore where address = :address")
    fun delete(address: String)
}
