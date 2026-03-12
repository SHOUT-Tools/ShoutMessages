package org.gisa.shout.handshake

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import org.fossify.commons.models.contacts.Address


@Dao
interface KeystoreDAO {
    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    fun insertOrUpdate(keystore: Keystore)

    @Query("Select * from Keystore where address = :address")
    fun fetch(address: String): Keystore?

    @Query("Select * from Keystore where sessionId = :sessionId")
    fun fetch(sessionId: Int): Keystore?

    @Query("Delete from Keystore")
    fun clear()
}
