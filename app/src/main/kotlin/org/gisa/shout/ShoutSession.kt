package org.gisa.shout.models

import android.content.Context
import android.util.Log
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

    @ColumnInfo(name="local_user_sent_invitation") var localUserHasSentInvitation: Boolean = false,

    @ColumnInfo(name="local_user_sent_public_key") var localUserHasSentPublicKey: Boolean = false,

    @ColumnInfo(name="remote_user_sent_public_key") var remoteUserHasSentPublicKey: Boolean = false,

    @ColumnInfo(name="error_state") var errorState: Boolean = false,

    @ColumnInfo(name="message_num") var messageNumber: Int?,

    @ColumnInfo("snippet") var snippet: String? = "Secure chat",

    @ColumnInfo("is_verified") var isVerified: Boolean = false

    ) {

    enum class SessionState {
        INVITER_NEEDS_TO_SEND_INVITE,
        INVITEE_NEEDS_TO_ACCEPT_INVITE,

        INVITER_WAITING_FOR_ACCEPTANCE,
        INVITEE_WAITING_FOR_PUBLIC_KEY,

        INVITER_NEEDS_TO_SEND_PUBLIC_KEY,

        NEEDS_VERIFICATION,
        VERIFIED,

        NEEDS_RETRY

    }

    fun getSessionState(): SessionState {
        if (errorState) {
            return SessionState.NEEDS_RETRY
        }

        return if (isInviter()) {
            getInviterSessionState()
        } else {
            getInviteeSessionState()
        }
    }

    private fun getInviterSessionState(): SessionState {
        if (!localUserHasSentInvitation) {
            return SessionState.INVITER_NEEDS_TO_SEND_INVITE
        }
        if (!remoteUserHasSentPublicKey) {
            return SessionState.INVITER_WAITING_FOR_ACCEPTANCE
        }
        if (!localUserHasSentPublicKey) {
            return SessionState.INVITER_NEEDS_TO_SEND_PUBLIC_KEY
        }
        return getVerificationState()
    }

    private fun getInviteeSessionState(): SessionState {
        if (!localUserHasSentPublicKey) {
            return SessionState.INVITEE_NEEDS_TO_ACCEPT_INVITE
        }
        if (!remoteUserHasSentPublicKey) {
            return SessionState.INVITEE_WAITING_FOR_PUBLIC_KEY
        }
        return getVerificationState()
    }

    private fun getVerificationState(): SessionState {
        if (isVerified) { return SessionState.VERIFIED } else { return SessionState.NEEDS_VERIFICATION }
    }

    fun isStillInHandshake(): Boolean {
        return !isVerified
    }

    fun isVerifying(): Boolean {
        return remoteUserHasSentPublicKey && localUserHasSentPublicKey && !isVerified

    }

    fun isInviter(): Boolean {
        return localUserIsInviter
    }

    fun isWaitingForOtherUser(): Boolean {
        if (isInviter()) {
            return (localUserHasSentInvitation && !remoteUserHasSentPublicKey)
        }
        else {
            return (localUserHasSentPublicKey && !remoteUserHasSentPublicKey)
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
        return if (localUserIsInviter) {
            getHandshakeStatusMessageInviter(name)
        } else {
            getHandshakeStatusMessageInvitee(name)
        }
    }

    private fun getHandshakeStatusMessageInvitee(name: String): String {
        if (!localUserHasSentPublicKey) {
            return "$name has invited you to a secure chat. Tap to accept."
        }
        if (!remoteUserHasSentPublicKey) {
            return "You have accepted an invitation to a secure chat with $name."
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

    fun haveFinishedExchangingKeys(isInvitingParty: Boolean): Boolean {

        if (isInvitingParty) {
            if (!localUserHasSentInvitation) {
                Log.d("SHOUT", "You still haven't sent an invite.")
                return false
            }
            if (!remoteUserHasSentPublicKey) {
                Log.d("SHOUT", "Still waiting for remote public key.")
                return false
            }
            if (!localUserHasSentPublicKey) {
                Log.d("SHOUT", "You still haven't sent your public key.")
                return false
            }
            return true
        }
        else {
            if (!this.localUserHasSentPublicKey) {
                Log.d("SHOUT", "You still haven't sent your public key.")
                return false
            }
            if (!this.remoteUserHasSentPublicKey) {
                Log.d("SHOUT", "The remote user still hasn't sent their public key.")
                return false
            }
            return true
        }
    }


    companion object {

        suspend fun establishWithContact(context: Context, isInviter: Boolean, standardizedPhoneNumber: String, invitationHash: String? = null): ShoutSessionId? {

            val preexistingSession = getPreexistingSession(standardizedPhoneNumber, context)
            if (preexistingSession != null) {
                Log.d("SHOUT", "Tried to start a Shout conversation but a session existed already.")
                return null
            }

            var newSessionId: ShoutSessionId? = null

            // TODO: Validate phone numbers to make sure that only E.164 goes in and out here.

            val newSession = ShoutSession(
                id = null,
                createdAt = UtilMisc.timestamp().toInt(),
                localUserIsInviter = isInviter,
                invitationHash = invitationHash,
                localSessionUuid = UUID.randomUUID().toString(),
                remoteSessionUuid = null,
                messageNumber = 0,
                phoneNumber = standardizedPhoneNumber
            )

            var newlyCreatedSession: ShoutSession?

            withContext(Dispatchers.IO) {
                newSessionId = context.shoutSessionsDb.insertOrUpdate(newSession)
                context.keyAgreementUtils.issueAndStashKeys(newSessionId)
                return@withContext (newSessionId)
            }

            return newSessionId

        }

        private fun getPreexistingSession(standardizedPhoneNumber: String, context: Context): ShoutSession? {
            val existingSession = context.shoutSessionsDb.getShoutSessionWithPhoneNumber(standardizedPhoneNumber)
            return existingSession
        }




    }
}
