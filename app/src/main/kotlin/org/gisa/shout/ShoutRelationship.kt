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
    @ColumnInfo(name="created_at") val createdAt: Int,
    @ColumnInfo(name="local_user_initiated_handshake") val weInitiatedHandshake: Boolean,
    @ColumnInfo(name="remote_invitation_hash") var invitationHash: String?,
    @ColumnInfo(name="local_uuid") var localSessionId: String?,
    @ColumnInfo(name="remote_uuid") var remoteSessionId: String?,
    @ColumnInfo(name="message_num") var messageNumber: Int
    ) {
}
