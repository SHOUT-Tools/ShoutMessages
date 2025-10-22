package org.gisa.shout.models

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import org.gisa.shout.services.codec.ThreadId

/**
 * PublicKey
 *
 * For each conversation, our user generates a public-private key pair.
 * The corresponding private key can be kept in the Android keystore
 * (implementation TODO).
 *
 * TODO: Make sure foreign keys are set up
 */

typealias ShoutRelationshipId = Int

@Entity(tableName = "shout_relationships")
data class ShoutRelationship (
    @PrimaryKey(autoGenerate = true) val id: ShoutRelationshipId = 0,
    @ColumnInfo(name="thread_id") val threadId: ThreadId,
    @ColumnInfo(name="have_shared_ours") val weHaveSharedOurPublicKey: Boolean,
    @ColumnInfo(name="have_imported_theirs") val weHaveImportedTheirPublicKey: Boolean,
    @ColumnInfo(name="created_at") val createdAt: Int
    ) {

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as ShoutRelationship

        if (id != other.id) return false
        if (threadId != other.threadId) return false
        if (weHaveSharedOurPublicKey != other.weHaveSharedOurPublicKey) return false
        if (createdAt != other.createdAt) return false

        return true
    }

    override fun hashCode(): Int {
        var result = id
        result = 31 * result + threadId.hashCode()
        result = 31 * result + weHaveSharedOurPublicKey.hashCode()
        result = 31 * result + createdAt
        return result
    }

}
