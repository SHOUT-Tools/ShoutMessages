package tools.shout.mobile.ratchets

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface RatchetsStatesDao {
    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    fun insertOrUpdate(ratchetsStates: RatchetsStates)

    @Query("Select * from RatchetsStates where address = :address")
    fun fetch(address: String): RatchetsStates?

    @Query("Delete from RatchetsStates where address = :address")
    fun delete(address: String)
}
