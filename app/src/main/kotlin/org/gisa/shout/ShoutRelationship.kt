package org.gisa.shout.models

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.extensions.demoUtils
import org.fossify.messages.extensions.getThreadId
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.outgoingHandshakeUtils
import org.fossify.messages.extensions.shoutRelationshipsDB
import org.gisa.shout.Constants
import org.gisa.shout.UtilMisc
import org.gisa.shout.services.codec.ThreadId
import org.gisa.shout.services.content.handlers.ShoutHandshakeCode
import org.gisa.shout.services.content.handlers.ShoutHandshakeEvent
import java.util.UUID

/**
 * PublicKey
 *
 * For each conversation, our user generates a public-private key pair.
 * The corresponding private key can be kept in the Android keystore
 *
 * TODO: Make sure foreign keys are set up
 */

typealias ShoutRelationshipId = Int

@Entity(tableName = "shout_relationships")
data class ShoutRelationship (
    @PrimaryKey(autoGenerate = true) val id: ShoutRelationshipId = 0,
    @ColumnInfo(name="thread_id") val threadId: ThreadId? = null,
    @ColumnInfo(name="created_at") val createdAt: Int,
    @ColumnInfo(name="local_user_initiated_handshake") val weInitiatedHandshake: Boolean,
    @ColumnInfo(name="remote_invitation_hash") var invitationHash: String?,
    @ColumnInfo(name="local_uuid") var localSessionId: String?,
    @ColumnInfo(name="remote_uuid") var remoteSessionId: String?,
    @ColumnInfo(name="phone_number") var phoneNumber: String,
    @ColumnInfo(name="message_num") var messageNumber: Int
    ) {

    companion object {

        fun beginRelationshipWithContact(context: Context, newThreadId: ThreadId, phoneNumber: String) {
            if (doesRelationshipExistAlready(newThreadId, context)) {
                throw Exception("Tried to start a new Shout relationship but there was already an existing relationship for the supposedly new thread ID $newThreadId")
                // TODO: Check if keys exist too, because if they don't something has gone wrong.
            }

            context.keyAgreementUtils.issueAndStashKeys(newThreadId)

            val newRelationship = ShoutRelationship(
                threadId = newThreadId,
                createdAt = UtilMisc.timestamp().toInt(),
                weInitiatedHandshake = true,
                invitationHash = null,
                localSessionId = UUID.randomUUID().toString(),
                remoteSessionId = null,
                messageNumber = 0,
                phoneNumber = phoneNumber
            )
            ensureBackgroundThread {
                context.shoutRelationshipsDB.insertOrUpdate(newRelationship)
            }
        }

        private fun doesRelationshipExistAlready(newThreadId: ThreadId, context: Context): Boolean {
            val existingRelationship = context.shoutRelationshipsDB.getShoutRelationshipForConversation(newThreadId)
            if (existingRelationship != null) {
                return true
            }
            return false
        }


    }
}
