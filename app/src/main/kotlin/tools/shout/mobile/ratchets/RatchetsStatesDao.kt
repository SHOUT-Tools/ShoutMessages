package tools.shout.mobile.ratchets

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import tools.shout.mobile.ratchets.models.RatchetStateEntity

@Dao
interface RatchetsStatesDao {
    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    fun insertOrUpdate(ratchetStateEntity: RatchetStateEntity)

    @Query("Select * from RatchetStateEntity where address = :address")
    fun fetch(address: String): RatchetStateEntity?

    @Query("Delete from RatchetStateEntity where address = :address")
    fun delete(address: String)
}
