package org.gisa.shout.models

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "shout_attachments")

data class ShoutAttachment(
    @PrimaryKey(autoGenerate = true) val id: Long,
    @ColumnInfo(name = "date") val date: Int,
    @ColumnInfo("mimetype") val body: String,
    @ColumnInfo("bytes") val bytes: ByteArray

) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as ShoutAttachment

        if (id != other.id) return false
        if (date != other.date) return false
        if (body != other.body) return false
        if (!bytes.contentEquals(other.bytes)) return false

        return true
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + date
        result = 31 * result + body.hashCode()
        result = 31 * result + bytes.contentHashCode()
        return result
    }
}
