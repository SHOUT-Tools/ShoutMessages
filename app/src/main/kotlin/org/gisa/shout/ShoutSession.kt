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

/**
 * PublicKey
 *
 * For each conversation, our user generates a public-private key pair.
 * The corresponding private key can be kept in the Android keystore
 *
 * TODO: Make sure foreign keys are set up
 */

typealias ShoutSessionId = Long


enum class ShoutInvitationState() {
    READY_TO_BEGIN_BY_SENDING_INVITE,
    INVITE_SENT_AND_WAITING_FOR_PUBLIC_KEY_RESPONSE,

    READY_TO_RECIPROCATE_WITH_PUBLIC_KEY,

    HANDSHAKE_COMPLETE_BUT_AWAITING_FINAL_VERIFICATION,
    COMPLETE,
    ERROR,
    INVALID_AS_REMOTE_USER_INVITED_YOU_FIRST
}

enum class ShoutInviteAcceptanceState() {
    READY_TO_BEGIN_BY_SENDING_PUBLIC_KEY,
    AWAITING_REMOTE_PUBLIC_KEY,
    AWAITING_FINAL_VERIFICATION,
    COMPLETE,
    INVALID_AS_LOCAL_USER_IS_INVITER,
    ERROR

}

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

    @ColumnInfo("snippet") var snippet: String? = null,

    @ColumnInfo("is_verified") var isVerified: Boolean = false

    ) {

    fun getHandshakeRole(): ShoutHandshakeRole {
        return if (localUserIsInviter) ShoutHandshakeRole.INVITER else ShoutHandshakeRole.INVITEE
    }

    fun getLocalInviterState(): ShoutInvitationState {
        if (!localUserIsInviter || localUserHasAcceptedInvitation) {
            return ShoutInvitationState.INVALID_AS_REMOTE_USER_INVITED_YOU_FIRST
        }

        if (errorState) {
            return ShoutInvitationState.ERROR
        }

        if (!localUserHasSentInvitation && !remoteUserHasSentPublicKey) {
            return ShoutInvitationState.READY_TO_BEGIN_BY_SENDING_INVITE
        }

        if (!remoteUserHasSentPublicKey) {
            return ShoutInvitationState.INVITE_SENT_AND_WAITING_FOR_PUBLIC_KEY_RESPONSE
        }

        if (remoteUserHasSentPublicKey) {
            return ShoutInvitationState.READY_TO_RECIPROCATE_WITH_PUBLIC_KEY
        }

        if (!isVerified) {
            return ShoutInvitationState.HANDSHAKE_COMPLETE_BUT_AWAITING_FINAL_VERIFICATION
        }
        else {
            return ShoutInvitationState.COMPLETE
        }

        return ShoutInvitationState.ERROR
    }

    fun getLocalInviteeState(): ShoutInviteAcceptanceState {
        if (localUserIsInviter) {
            return ShoutInviteAcceptanceState.INVALID_AS_LOCAL_USER_IS_INVITER
        }

        if (errorState) {
            return ShoutInviteAcceptanceState.ERROR
        }

        if (!localUserHasSentPublicKey) {
            return ShoutInviteAcceptanceState.READY_TO_BEGIN_BY_SENDING_PUBLIC_KEY
        }

        if (!remoteUserHasSentPublicKey) {
            return ShoutInviteAcceptanceState.AWAITING_REMOTE_PUBLIC_KEY
        }

        if (!isVerified) {
            return ShoutInviteAcceptanceState.AWAITING_FINAL_VERIFICATION
        }

        if (isVerified) {
            return ShoutInviteAcceptanceState.COMPLETE
        }

        return ShoutInviteAcceptanceState.ERROR

    }


    companion object {

        suspend fun establishWithContact(context: Context, phoneNumber: String): ShoutSessionId? {

            val newSession = ShoutSession(
                id = null,
                threadId = null,
                createdAt = UtilMisc.timestamp().toInt(),
                localUserIsInviter = true,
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
