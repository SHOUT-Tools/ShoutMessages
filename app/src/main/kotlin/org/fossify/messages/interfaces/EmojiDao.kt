package org.fossify.messages.interfaces

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import tools.shout.mobile.models.Emoji

@Dao
interface EmojiDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertOrUpdate(emoji: Emoji): Long

    @Query("SELECT COUNT(id) FROM emoji")
    fun getRowCount(): Int

    @Query("SELECT COALESCE((SELECT label FROM emoji WHERE content=:emojiRepresentation LIMIT 1), :emojiRepresentation)")
    fun getLabel(emojiRepresentation: String): String
}
