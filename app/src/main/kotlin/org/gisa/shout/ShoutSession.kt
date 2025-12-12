package org.gisa.shout.models

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.shoutSessionsDb
import org.gisa.shout.UtilMisc
import org.gisa.shout.services.codec.ThreadId
import java.util.UUID

/**
 * PublicKey
 *
 * For each conversation, our user generates a public-private key pair.
 * The corresponding private key can be kept in the Android keystore
 *
 * TODO: Make sure foreign keys are set up
 */

typealias ShoutSessionId = Long

@Entity(tableName = "shout_sessions")
data class ShoutSession (
    @PrimaryKey(autoGenerate = true) val id: ShoutSessionId = 0,
    @ColumnInfo(name="thread_id") val threadId: ThreadId? = null,          // Assigned after handshake.
    @ColumnInfo(name="created_at") val createdAt: Int,
    @ColumnInfo(name="local_user_initiated_handshake") val weInitiatedHandshake: Boolean,
    @ColumnInfo(name="remote_invitation_hash") var invitationHash: String?,
    @ColumnInfo(name="local_uuid") var localSessionUuid: String?,
    @ColumnInfo(name="remote_uuid") var remoteSessionUuid: String?,
    @ColumnInfo(name="phone_number") var phoneNumber: String,
    @ColumnInfo(name="message_num") var messageNumber: Int
    ) {

    companion object {

        suspend fun beginSessionWithContact(context: Context, phoneNumber: String): ShoutSessionId? {

            val newSession = ShoutSession(
                threadId = null,
                createdAt = UtilMisc.timestamp().toInt(),
                weInitiatedHandshake = true,
                invitationHash = null,
                localSessionUuid = UUID.randomUUID().toString(),
                remoteSessionUuid = null,
                messageNumber = 0,
                phoneNumber = phoneNumber
            )

            var newId: Long?

            withContext(Dispatchers.IO) {
                newId = context.shoutSessionsDb.insertOrUpdate(newSession)
                context.keyAgreementUtils.issueAndStashKeys(newId)
            }

            return newId
        }

        private fun doesSessionExistAlready(newSessionId: ShoutSessionId, context: Context): Boolean {
            val existingRelationship = context.shoutSessionsDb.getShoutSessionWithId(newSessionId)
            return existingRelationship != null
        }

    }
}
