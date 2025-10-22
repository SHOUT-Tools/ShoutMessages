package org.gisa.shout.models

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

// TODO: Set up foreign key relationship.

@Entity(tableName = "chains")
class Chain(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name="parent_id") val shoutRelationshipId: Long,
    @ColumnInfo(name="sending_chain_key") val sendingChainKey: ByteArray?,
    @ColumnInfo(name="sending_counter") val sendingCounter: Int?,
    @ColumnInfo(name="receiving_chain_key") val receivingChainKey: ByteArray?,
    @ColumnInfo(name="receiving_counter") val receivingCounter: Int?)
{

}
