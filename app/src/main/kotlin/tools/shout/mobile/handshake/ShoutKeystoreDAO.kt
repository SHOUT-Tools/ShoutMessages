package tools.shout.mobile.handshake

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction


@Dao
interface ShoutKeystoreDAO {
    @Transaction
    fun update(keystore: ShoutKeystore) {
        fetchWithPrivateKey(keystore.address)?.let {
            keystore.privateKey = it.privateKey
            insertOrUpdate(keystore)
        }
    }

    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    fun insertOrUpdate(keystore: ShoutKeystore)

    @Query("Select id, publicKey, remotePublicKey, sessionId, address from ShoutKeystore where sessionId = :sessionId")
    fun fetchWithoutPrivateKey(sessionId: Long): ShoutKeystore?

    @Query("Select id, publicKey, remotePublicKey, sessionId, address from ShoutKeystore where address = :address")
    fun fetchEverythingExceptPrivateKey(address: String): ShoutKeystore?

    @Query("Select * from ShoutKeystore where sessionId = :sessionId")
    fun fetchWithPrivateKey(sessionId: Long): ShoutKeystore?

    @Query("Select * from ShoutKeystore where address = :address")
    fun fetchWithPrivateKey(address: String): ShoutKeystore?

    @Query("Delete from ShoutKeystore")
    fun clear()

    @Query("Delete from ShoutKeystore where address = :address")
    fun delete(address: String)
}
