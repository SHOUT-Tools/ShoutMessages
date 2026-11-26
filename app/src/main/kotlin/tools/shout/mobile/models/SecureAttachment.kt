package tools.shout.mobile.models

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "secure_attachments")

data class SecureAttachment(
    @PrimaryKey(autoGenerate = true) val id: Long,
    @ColumnInfo(name = "date") val date: Long,
    @ColumnInfo(name = "filename") val filename: String,
    @ColumnInfo("mimetype") val mimetype: String,
    @ColumnInfo("bytes") val bytes: ByteArray

) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as SecureAttachment

        if (id != other.id) return false
        if (date != other.date) return false
        if (filename != other.filename) return false
        if (mimetype != other.mimetype) return false
        if (!bytes.contentEquals(other.bytes)) return false

        return true
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + date.hashCode()
        result = 31 * result + filename.hashCode()
        result = 31 * result + mimetype.hashCode()
        result = 31 * result + bytes.contentHashCode()
        return result
    }

}
