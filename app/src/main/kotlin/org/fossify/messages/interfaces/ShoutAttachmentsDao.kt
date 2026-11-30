package org.fossify.messages.interfaces

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import tools.shout.mobile.models.SecureAttachment

@Dao
interface ShoutAttachmentsDao {
    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    fun insertOrUpdate(secureAttachment: SecureAttachment): Long

    @Query("SELECT * FROM secure_attachments WHERE id = :id")
    fun getAttachmentWithId(id: Long): SecureAttachment?

    @Query("SELECT LENGTH(bytes) FROM secure_attachments WHERE id = :id")
    fun getAttachmentSize(id: Long): Long?

    @Query("DELETE FROM secure_attachments WHERE id = :id")
    fun deleteAttachment(id: Long)

    @Query("DELETE FROM secure_attachments WHERE id IN (:ids)")
    fun deleteAttachments(ids: List<Long>)

    @Query("DELETE FROM secure_attachments WHERE id = :id")
    fun deleteAll(id: Long)
}
