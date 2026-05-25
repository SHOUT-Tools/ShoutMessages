package org.gisa.shout.models

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import org.fossify.messages.models.shout.ThreadId

/**
 * PublicKey
 *
 * For each conversation, our user generates a public-private key pair.
 * The corresponding private key can be kept in the Android keystore
 *
 * TODO: Make sure foreign key relationships are set up
 */

typealias ShoutSessionId = Long

const val SESSION_SECONDS_FOR_THROTTLING = 5
const val SESSION_SECONDS_BEFORE_CONSIDERED_STALE = 10

@Entity(tableName = "shout_sessions")
data class ShoutSession (
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo("id") val id: ShoutSessionId?,
    @ColumnInfo(name="thread_id") var threadId: ThreadId? = null,
    @ColumnInfo(name="created_at") val createdAt: Int,
    @ColumnInfo(name="updated_at") var stateLastUpdated: Int,
    @ColumnInfo(name="local_user_is_inviter") val localUserIsInviter: Boolean,

    @ColumnInfo(name="remote_invitation_hash") var invitationHash: ByteArray?,
    @ColumnInfo(name="local_session_nonce") var localSessionNonce: ByteArray?,
    @ColumnInfo(name="remote_session_nonce") var remoteSessionNonce: ByteArray?,

    @ColumnInfo(name="phone_number") var phoneNumber: String,

    @ColumnInfo(name="local_user_sent_invitation") var localUserHasSentInvitation: Boolean = false,

    @ColumnInfo(name="local_user_sent_public_key") var localUserHasSentPublicKey: Boolean = false,

    @ColumnInfo(name="remote_user_sent_public_key") var remoteUserHasSentPublicKey: Boolean = false,

    @ColumnInfo(name="error_state") var errorState: Boolean = false,

    @ColumnInfo("snippet") var snippet: String? = "Secure chat",

    @ColumnInfo("is_verified") var isVerified: Boolean = false,

    @ColumnInfo("failed_verification") var failedVerification: Boolean = false

    ) {

    enum class SessionState {
        INVITER_NEEDS_TO_SEND_INVITE,
        INVITEE_NEEDS_TO_ACCEPT_INVITE,

        INVITER_WAITING_FOR_ACCEPTANCE,
        INVITER_WAITING_FOR_ACCEPTANCE_STALE,
        INVITEE_WAITING_FOR_PUBLIC_KEY,
        INVITEE_WAITING_FOR_PUBLIC_KEY_STALE,
        INVITER_NEEDS_TO_SEND_PUBLIC_KEY,

        NEEDS_VERIFICATION,
        VERIFIED,
        NEEDS_RETRY,
        FAILED_VERIFICATION
    }

    fun getSessionState(): SessionState {
        if (failedVerification) {
            return SessionState.FAILED_VERIFICATION
        }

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
            if (isStale()) {
                return SessionState.INVITER_WAITING_FOR_ACCEPTANCE_STALE
            }
            else {
                return SessionState.INVITER_WAITING_FOR_ACCEPTANCE
            }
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
            if (isStale()) {
                return SessionState.INVITEE_WAITING_FOR_PUBLIC_KEY_STALE
            }
            else {
                return SessionState.INVITEE_WAITING_FOR_PUBLIC_KEY
            }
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

    fun isInvitee(): Boolean {
        return !isInviter()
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
        if (failedVerification) {
            return "The codes don't match."
        }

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
        if (failedVerification) {
            return "The codes don't match."
        }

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

    fun isDueForCheck(): Boolean {
        return ((System.currentTimeMillis() / 1000) - stateLastUpdated > SESSION_SECONDS_FOR_THROTTLING)
    }

    fun isStale(): Boolean {
        return ((System.currentTimeMillis() / 1000) - stateLastUpdated > SESSION_SECONDS_BEFORE_CONSIDERED_STALE)
    }

    fun weOwePublicKey(): Boolean {
        return (getSessionState() == SessionState.INVITER_NEEDS_TO_SEND_PUBLIC_KEY)
    }

    fun theyNeedToAcceptOurInvite(): Boolean {
        return (getSessionState() == SessionState.INVITER_WAITING_FOR_ACCEPTANCE)
    }

    fun theyOwePublicKey(): Boolean {
        return (getSessionState() == SessionState.INVITEE_WAITING_FOR_PUBLIC_KEY)
    }

}
