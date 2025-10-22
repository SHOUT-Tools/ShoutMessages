package org.gisa.shout.models

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Secret
 *
 * When we receive our chat partner's public key, we generate a secret key
 * that is securely stored. It can be retrieved using an alias.
 *
 * The existence of a Secret can be used to determine if is_import = true.
 * Or, alternately, we could create a new field for this.
 *
 * TODO: This may be deprecated because of the new Operator Foundation plan.
 */

@Entity(tableName = "secrets")
data class Secret(
    @PrimaryKey val id: Long,
    @ColumnInfo(name = "conversation_id") val conversationId: Long,
    @ColumnInfo(name = "alias") val alias: String,
    @ColumnInfo(name="created_at") val createdAt: Int
) {

}
