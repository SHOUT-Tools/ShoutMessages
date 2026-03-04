package org.gisa.shout.models

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.shoutSessionsDb
import org.fossify.messages.models.shout.ThreadId
import org.gisa.shout.UtilMisc
import java.util.UUID
import kotlin.io.path.Path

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
    @PrimaryKey(autoGenerate = true)
        @ColumnInfo("id")
        val id: ShoutSessionId?,
    @ColumnInfo(name="thread_id") var threadId: ThreadId? = null,          // Assigned after handshake. So it is a var.
    @ColumnInfo(name="created_at") val createdAt: Int,
    @ColumnInfo(name="local_user_is_inviter") val localUserIsInviter: Boolean,
    @ColumnInfo(name="remote_invitation_hash") var invitationHash: String?,
    @ColumnInfo(name="local_uuid") var localSessionUuid: String?,
    @ColumnInfo(name="remote_uuid") var remoteSessionUuid: String?,
    @ColumnInfo(name="phone_number") var phoneNumber: String,

    @ColumnInfo(name="local_user_sent_invitation") val localUserHasSentInvitation: Boolean = false,

    @ColumnInfo(name="local_user_sent_public_key") val localUserHasSentPublicKey: Boolean = false,

    @ColumnInfo(name="local_user_has_accepted_invitation") val localUserHasAcceptedInvitation: Boolean = false,

    @ColumnInfo(name="remote_user_sent_key") val remoteUserHasSentPublicKey: Boolean = false,

    @ColumnInfo(name="error_state") val errorState: Boolean = false,

    @ColumnInfo(name="message_num") var messageNumber: Int?,

    @ColumnInfo("snippet") var snippet: String? = "Secure chat",

    @ColumnInfo("is_verified") var isVerified: Boolean = false

    ) {

    fun isUnfinishedInvitation(): Boolean {
        return !isVerified
    }

    fun isInviter(): Boolean {
        return localUserIsInviter
    }

    fun isWaitingForOtherUser(): Boolean {
        if (isInviter()) {
            return (localUserHasSentInvitation && !remoteUserHasSentPublicKey)
        }
        else {
            return (localUserHasAcceptedInvitation && !remoteUserHasSentPublicKey)
        }
    }

    fun getSnippetMessage(name: String? = "User"): String {
        if (!isVerified) {
            return getHandshakeStatusMessage(name!!)
        }
        else {
            return snippet ?: "Secure chat"
        }
    }

    fun getHandshakeStatusMessage(name: String): String {
        if (localUserIsInviter) {
            return getHandshakeStatusMessageInviter(name)
        }
        else {
            return getHandshakeStatusMessageInvitee(name)
        }
    }

    private fun getHandshakeStatusMessageInvitee(name: String): String {
        if (!localUserHasAcceptedInvitation) {
            return "$name has invited you to a secure chat. Tap to accept."
        }
        if (!localUserHasSentPublicKey || !remoteUserHasSentPublicKey) {
            return "Working on setting up your secure chat."
        }
        if (!isVerified) {
            return "You need to verify your secure chat with $name."
        }
        return "Secure chat."
    }

    private fun getHandshakeStatusMessageInviter(name: String): String {
        if (!localUserHasSentInvitation) {
            return "Waiting for you to send an invitation to a secure chat."
        }
        if (!remoteUserHasSentPublicKey) {
            return "Waiting for $name to accept your invitation to a secure chat."
        }
        if (!isVerified) {
            return "You need to verify your secure chat with $name."
        }
        return "Secure chat."
    }


    companion object {

        // TODO: Keep an eye out for places to set ThreadId early!
        // TODO: This is possibly a premature place to establish the UUIDs? Wait until handshake messages are created?

        suspend fun establishWithContact(context: Context, isInviter: Boolean, phoneNumber: String, invitationHash: String? = null, threadId: ThreadId? = null): ShoutSessionId? {

            val newSession = ShoutSession(
                id = null,
                threadId = threadId,
                createdAt = UtilMisc.timestamp().toInt(),
                localUserIsInviter = isInviter,
                invitationHash = invitationHash,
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
            val existingRelationship = context.shoutSessionsDb.getShoutSession(newSessionId)
            return existingRelationship != null
        }

        suspend fun attemptToFindExistingShoutSession(threadId: ThreadId, phoneNumber: String, context: Context): ShoutSession? {
            val matchForThreadId = context.shoutSessionsDb.getShoutSessionWithThreadId(threadId)
            val matchForPhoneNumber = context.shoutSessionsDb.getShoutSessionWithPhoneNumber(phoneNumber)

            if (matchForThreadId != null) { return matchForThreadId }
            if (matchForPhoneNumber != null) { return matchForPhoneNumber }

            return null
        }


    }
}

enum class ShoutHandshakeRole {
    INVITER, INVITEE
}
