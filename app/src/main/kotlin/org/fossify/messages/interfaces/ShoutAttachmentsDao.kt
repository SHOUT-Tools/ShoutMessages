package org.fossify.messages.interfaces

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import tools.shout.mobile.models.ShoutAttachment

@Dao
interface ShoutAttachmentsDao {
    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    fun insertOrUpdate(shoutAttachment: ShoutAttachment): Long

    @Query("SELECT * FROM shout_attachments WHERE id = :id")
    fun getAttachmentWithId(id: Long): ShoutAttachment?

    @Query("DELETE FROM shout_attachments WHERE id = :id")
    fun deleteAttachment(id: Long)

    @Query("DELETE FROM shout_attachments WHERE id = :id")
    fun deleteAll(id: Long)
}
