package tools.shout.mobile.models

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.Locale
import tools.shout.mobile.utils.misc.Timestamp

/**
 * ShoutSession
 *
 */

typealias ShoutSessionId = Long

const val SESSION_SECONDS_FOR_THROTTLING = 5
const val STALE_INVITE_SECONDS = 300
const val STALE_ACCEPTANCE_SECONDS = 120
const val HOURS_BEFORE_INVITE_EXPIRES = 24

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
    @ColumnInfo(name="sender_name") var senderName: String,
    @ColumnInfo(name="local_user_has_confirmed_partner_has_shout") var localUserHasConfirmedPartnerNeedsShout: Boolean = false,
    @ColumnInfo(name="local_user_sent_invitation") var localUserHasSentInvitation: Boolean = false,
    @ColumnInfo(name="local_user_sent_public_key") var localUserHasSentPublicKey: Boolean = false,
    @ColumnInfo(name="remote_user_sent_public_key") var remoteUserHasSentPublicKey: Boolean = false,
    @ColumnInfo(name="error_state") var messageFailedToSend: Boolean = false,
    @ColumnInfo("snippet") var snippet: String? = "Secure chat",
    @ColumnInfo("is_verified") var isVerified: Boolean = false,
    @ColumnInfo("failed_verification") var failedVerification: Boolean = false,
    @ColumnInfo("is_stale") var isStale: Boolean = false

    ) {

    enum class SessionState {
        INVITER_NEEDS_TO_CONFIRM_INVITEE_HAS_SECURE_MESSAGING,
        INVITER_NEEDS_TO_SEND_INVITE,
        INVITEE_NEEDS_TO_ACCEPT_INVITE,

        INVITER_WAITING_FOR_ACCEPTANCE,
        INVITER_WAITING_FOR_ACCEPTANCE_STALE,
        INVITEE_WAITING_FOR_PUBLIC_KEY,
        INVITEE_WAITING_FOR_PUBLIC_KEY_STALE,
        INVITER_NEEDS_TO_SEND_PUBLIC_KEY,

        NEEDS_VERIFICATION,
        VERIFIED,
        FAILED_VERIFICATION
    }

    fun getSessionState(): SessionState {
        if (failedVerification) {
            return SessionState.FAILED_VERIFICATION
        }

        return if (isInviter) {
            getInviterSessionState()
        } else {
            getInviteeSessionState()
        }
    }

    private fun getInviterSessionState(): SessionState {
        if (!localUserHasConfirmedPartnerNeedsShout) {
            return SessionState.INVITER_NEEDS_TO_CONFIRM_INVITEE_HAS_SECURE_MESSAGING
        }

        if (!localUserHasSentInvitation) {
            return SessionState.INVITER_NEEDS_TO_SEND_INVITE
        }
        if (!remoteUserHasSentPublicKey) {
            return if (shouldBeConsideredStale()) {
                SessionState.INVITER_WAITING_FOR_ACCEPTANCE_STALE
            } else {
                SessionState.INVITER_WAITING_FOR_ACCEPTANCE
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
            return if (shouldBeConsideredStale()) {
                SessionState.INVITEE_WAITING_FOR_PUBLIC_KEY_STALE
            } else {
                SessionState.INVITEE_WAITING_FOR_PUBLIC_KEY
            }
        }
        return getVerificationState()
    }

    private fun getVerificationState(): SessionState {
        return if (isVerified) {
            SessionState.VERIFIED
        } else {
            SessionState.NEEDS_VERIFICATION
        }
    }

    val isStillInHandshake: Boolean
    get() = !isVerified

    val isVerifying: Boolean
    get() = remoteUserHasSentPublicKey && localUserHasSentPublicKey && !isVerified

    val isInviter: Boolean
    get() = localUserIsInviter

    val isInvitee: Boolean
    get() = !isInviter

    fun getSnippetMessage(name: String? = "User"): String {
        return if (!isVerified) {
            "\uD83E\uDD1D ${getHandshakeStatusMessage(name!!)}"
        } else {
            snippet ?: "Secure chat"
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

        if (!localUserHasConfirmedPartnerNeedsShout) {
            return "Waiting for you to confirm your partner has Shout Messages."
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

    val isDueForCheck: Boolean
    get() = currentTime - stateLastUpdated > (SESSION_SECONDS_FOR_THROTTLING * 1000)

    fun shouldBeConsideredStale(): Boolean {
        val secondsElapsedSinceStateChanged = currentTime - stateLastUpdated
        val threshold = if (isInviter) STALE_INVITE_SECONDS else STALE_ACCEPTANCE_SECONDS
        return secondsElapsedSinceStateChanged > threshold
    }

    val weOwePublicKey: Boolean
    get() = getSessionState() == SessionState.INVITER_NEEDS_TO_SEND_PUBLIC_KEY

    val secondsSinceLastUpdated: Int
    get() = currentTime - stateLastUpdated

    val hoursSinceLastUpdated: Int
    get() = secondsSinceLastUpdated / 60

    val totalDurationSeconds: Int
    get() = (HOURS_BEFORE_INVITE_EXPIRES * 3600)

    fun getHumanReadableTimeLeft(): String? {
        val remainingSeconds = (totalDurationSeconds - secondsSinceLastUpdated).coerceAtLeast(0)
        val minutes = remainingSeconds / 60
        val seconds = remainingSeconds % 60
        return String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }

    fun inviteIsExpired(): Boolean {
        return hoursSinceLastUpdated > HOURS_BEFORE_INVITE_EXPIRES
    }

    private val currentTime: Int
    get() = Timestamp.inSeconds()
}
