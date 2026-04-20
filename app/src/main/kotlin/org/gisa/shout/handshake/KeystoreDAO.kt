package org.gisa.shout.handshake

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import org.fossify.commons.models.contacts.Address


@Dao
interface KeystoreDAO {
    @Transaction
    fun update(keystore: Keystore) {
        fetchWithPrivateKey(keystore.address)?.let {
            keystore.privateKey = it.privateKey
            insertOrUpdate(keystore)
        }
    }

    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    fun insertOrUpdate(keystore: Keystore)

    @Query("Select id, publicKey, remotePublicKey, sessionId, address from Keystore where sessionId = :sessionId")
    fun fetchWithoutPrivateKey(sessionId: Long): Keystore?

    @Query("Select id, publicKey, remotePublicKey, sessionId, address from Keystore where address = :address")
    fun fetchWithoutPrivateKey(address: String): Keystore?

    @Query("Select * from Keystore where sessionId = :sessionId")
    fun fetchWithPrivateKey(sessionId: Long): Keystore?

    @Query("Select * from Keystore where address = :address")
    fun fetchWithPrivateKey(address: String): Keystore?

    @Query("Delete from Keystore")
    fun clear()

    @Query("Delete from Keystore where address = :address")
    fun delete(address: String)
}
