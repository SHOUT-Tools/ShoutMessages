package tools.shout.mobile

import android.Manifest
import java.util.Arrays

const val MESSAGE_DIRECTION_INCOMING: Int = 0
const val MESSAGE_DIRECTION_OUTGOING: Int = 1

object Constants {

    // DEBUG FLAGS
    var DEBUG_DROP_SMS_PCT: Float = 0.0f // CONFIRM 0.0f for production!
    var STORAGE_VERSION_PREFIX: String = "Shout1_5_"
    var TAG: String = "SHOUT"
    var EMAIL_ADDRESS: String = "connect@shout.tools"
    var APP_NAME: String = "Shout"
    var WEBSITE_URL: String = "https://shout.tools"
    var WARN_IF_THIS_MANY_MESSAGES: Int = 10
    var MAX_NUM_MESSAGES_FOR_IMAGE: Int = 100
    var MAX_CONTENT_LENGTH_PER_PART: Int =
        100

    var MAX_CONTENT_BYTES_PER_PART: Int = 75

    var PASTE_MESSAGE_LIMIT: Int = 265

    // Other packages
    var PKG_WHATSAPP: String = "com.whatsapp"
    var PKG_SIGNAL: String = "org.thoughtcrime.securesms"
    var PKG_ANDROID_MESSAGES: String = "com.google.android.apps.messaging"

    // Permissions
    var SMS_PERMS_REQUIRED: MutableList<String?> =
        Arrays.asList<String?>(Manifest.permission.SEND_SMS, Manifest.permission.RECEIVE_SMS)

    // Keys
    var SP_USER_PHONE: String = "SHOUT_USER_PHONE"
    var SP_USER_CC: String = "SHOUT_USER_CC"

    // Strings
    var LAST_MESSAGE_IMAGE_SENT_PH: String = "[Sent image]"
    var LAST_MESSAGE_IMAGE_REC_PH: String = "[Received image]"

    // SMS
    var SEND_SLEEP_MS: Int = 500
    var RECHECK_INTERVAL_SEC: Int = 15
    var WINDOW_RECHECK_INTERVAL_SEC: Int = 5
    var RESEND_AFTER_SECS: Int = 30 // Delay after latest part received to request resend
    var INCOMING_SMS_RECENT_MINS: Int = 10
    var TAB_NAMES: Array<String?> = arrayOf<String?>("Conversations", "Contacts")

    // Notifications
    var REC_CHANNEL_NAME: String = "Messages Received"
    var REC_CHANNEL_ID: String = "MessagesReceived"
    var REC_CHANNEL_DESC: String = "Receive notifications when you receive Shout messages"

    // Protocol
    var DIV_SYMBOL: String = "|"
    var END_SYMBOL: String = "]"
    var THIS_IS_A_RESEND_SYMBOL: String = "!" // As opposed to the resend request symbols


    var METADATA_REGEX: String = "[||\\]][0-9A-F]{5}"
    var ENCODED_SMS_SPLIT_LEN: Int = 150

    // Message types
    var TYPE_UNKNOWN: Int = -1
    var TYPE_TEXT_MSG: Int = 0
    var TYPE_IMAGE_MSG: Int = 1

    // Message statuses
    var MSG_STATUS_FIRST: Int = 1
    var MSG_STATUS_FULL: Int = 2

    // Message part directions


    // Encryption
    val MESSAGE_NONCE_LENGTH = 12
    val MESSAGE_AUTH_LENGTH = 16

    val IDENTIFIER_BYTE_LENGTH = 16
    val PUBLIC_KEY_BYTE_LENGTH = 32

    var PREFS_FILENAME: String = "prefs"

    enum class CompletionCheckStyle {
        REPEATING,
        WINDOWS
    }

    enum class SMS_SEND_STYLE {
        DIRECT_SEND,
        SMS_APP_INTENT
    }

    const val EXTRA_ORIGINAL_IMAGE_URI = "extra_image_original_uri"
    const val EXTRA_MODIFIED_IMAGE_URI = "extra_image_modified_url"
    const val EXTRA_IMAGE_SCALE_FACTOR = "extra_scale"
    const val EXTRA_IMAGE_QUALITY = "extra_quality"
    const val EXTRA_IMAGE_BYTES = "extra_image_bytes"
    const val EXTRA_MIME_TYPE = "extra_mime_type"
    const val EXTRA_SESSION_ID = "extra_session_id"
    const val EXTRA_SHOUT_ATTACHMENT_ID = "extra_shout_attachment_id"
    const val EXTRA_ESTIMATED_NUM_SHOUTS = "extra_estimated_num_shouts"

    const val EXTRA_ADDRESS = "extra_address"
    const val EXTRA_CHAT_PARTNER_NAME = "extra_sender"
    const val EXTRA_INVITATION_HASH = "extra_invitation_hash"

    const val EXTRA_IS_INVITING_PARTY = "extra_is_inviting_party"
    const val EXTRA_IS_SHOUT = "extra_is_shout"
    const val EXTRA_IS_SECURE = "extra_is_secure"

    const val HANDSHAKE_EVENT_INCOMING_INVITATION = "handshake_event_incoming_invitation" // Send in notification.

    const val HANDSHAKE_EVENT_INCOMING_PUBLIC_KEPUBLIC_KEY = "handshake_event_incoming_public_key"
    const val HANDSHAKE_EVENT_MESSAGE_FINISHED_SENDING = "handshake_event_message_finished_sending"

    const val SHOUT_MESSAGE_CHANNEL = "shout_messages"
    const val SHOUT_HANDSHAKE_CHANNEL = "shout_handshake"


}
