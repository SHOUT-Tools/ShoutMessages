package org.gisa.shout

import android.Manifest
import java.util.Arrays

object Constants {
    val PROTOTYPE_MODE = false
    val COMBINE_LOCAL_AND_REMOTE_KEYS_INFO = "SHOUT P2P DR v1.5".encodeToByteArray()


    // Absolutely do not ever use this in real-world situations.
    val PROTOTYPE_MESSAGE_KEY = "ky3d2zK6DGomYLZHHWPfNkCaoka1bTYMVsUF6RgXa/g="

    // DEBUG FLAGS
    var DEBUG_DROP_SMS_PCT: Float = 0.0f // CONFIRM 0.0f for production!
    var STORAGE_VERSION_PREFIX: String = "Shout1_5_"
    var TAG: String = "SHOUT"
    var EMAIL_ADDRESS: String = "connect@shout.tools"
    var APP_NAME: String = "Shout"
    var WEB_BASE: String = "https://shout.tools"
    var WARN_IF_THIS_MANY_MESSAGES: Int = 10
    var MAX_MESSAGES: Int = 500
    var MAX_CONTENT_LENGTH_PER_PART: Int =
        100 // TODO: Let's see how much we need for encryption keys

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
    var PACKAGE_NAME: String = "tools.shout.mobile"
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
    var MESSAGE_DIRECTION_INCOMING: Int = 0
    var MESSAGE_DIRECTION_OUTGOING: Int = 1


    // Encryption
    val MESSAGE_NONCE_LENGTH = 12
    val MESSAGE_AUTH_LENGTH = 16

    val UUID_BYTE_LENGTH = 16   // TODO: Right? Or should it be 32
    var DH_l: Int = 8192
    var DH_g: Long = 2
    var DH_p: String =
        "ffffffffffffffffc90fdaa22168c234c4c6628b80dc1cd129024e088a67cc74020bbea63b139b22514a08798e3404ddef9519b3cd3a431b302b0a6df25f14374fe1356d6d51c245e485b576625e7ec6f44c42e9a637ed6b0bff5cb6f406b7edee386bfb5a899fa5ae9f24117c4b1fe649286651ece45b3dc2007cb8a163bf0598da48361c55d39a69163fa8fd24cf5f83655d23dca3ad961c62f356208552bb9ed529077096966d670c354e4abc9804f1746c08ca18217c32905e462e36ce3be39e772c180e86039b2783a2ec07a28fb5c55df06f4c52c9de2bcbf6955817183995497cea956ae515d2261898fa051015728e5a8aaac42dad33170d04507a33a85521abdf1cba64ecfb850458dbef0a8aea71575d060c7db3970f85a6e1e4c7abf5ae8cdb0933d71e8c94e04a25619dcee3d2261ad2ee6bf12ffa06d98a0864d87602733ec86a64521f2b18177b200cbbe117577a615d6c770988c0bad946e208e24fa074e5ab3143db5bfce0fd108e4b82d120a92108011a723c12a787e6d788719a10bdba5b2699c327186af4e23c1a946834b6150bda2583e9ca2ad44ce8dbbbc2db04de8ef92e8efc141fbecaa6287c59474e6bc05d99b2964fa090c3a2233ba186515be7ed1f612970cee2d7afb81bdd762170481cd0069127d5b05aa993b4ea988d8fddc186ffb7dc90a6c08f4df435c93402849236c3fab4d27c7026c1d4dcb2602646dec9751e763dba37bdf8ff9406ad9e530ee5db382f413001aeb06a53ed9027d831179727b0865a8918da3edbebcf9b14ed44ce6cbaced4bb1bdb7f1447e6cc254b332051512bd7af426fb8f401378cd2bf5983ca01c64b92ecf032ea15d1721d03f482d7ce6e74fef6d55e702f46980c82b5a84031900b1c9e59e7c97fbec7e8f323a97a7e36cc88be0f1d45b7ff585ac54bd407b22b4154aacc8f6d7ebf48e1d814cc5ed20f8037e0a79715eef29be32806a1d58bb7c5da76f550aa3d8a1fbff0eb19ccb1a313d55cda56c9ec2ef29632387fe8d76e3c0468043e8f663f4860ee12bf2d5b0b7474d6e694f91e6dbe115974a3926f12fee5e438777cb6a932df8cd8bec4d073b931ba3bc832b68d9dd300741fa7bf8afc47ed2576f6936ba424663aab639c5ae4f5683423b4742bf1c978238f16cbe39d652de3fdb8befc848ad922222e04a4037c0713eb57a81a23f0c73473fc646cea306b4bcbc8862f8385ddfa9d4b7fa2c087e879683303ed5bdd3a062b3cf5b3a278a66d2a13f83f44f82ddf310ee074ab6a364597e899a0255dc164f31cc50846851df9ab48195ded7ea1b1d510bd7ee74d73faf36bc31ecfa268359046f4eb879f924009438b481c6cd7889a002ed5ee382bc9190da6fc026e479558e4475677e9aa9e3050e2765694dfc81f56e880b96e7160c980dd98edd3dfffffffffffffffff"
    var PBKDF2_SALT: String = "0d489af7f1a06178bb6fe78e06e146"

    var PREFS_FILENAME: String = "prefs"

    enum class CompletionCheckStyle {
        REPEATING,
        WINDOWS
    }

    enum class SMS_SEND_STYLE {
        DIRECT_SEND,
        SMS_APP_INTENT
    }

    const val EXTRA_IMAGE_URI = "extra_image_uri"
    const val EXTRA_IMAGE_SCALE_FACTOR = "extra_scale"
    const val EXTRA_IMAGE_QUALITY = "extra_quality"

    const val EXTRA_SESSION_ID = "extra_session_id"
    const val EXTRA_ESTIMATED_NUM_SHOUTS = "extra_estimated_num_shouts"

    const val EXTRA_ADDRESS = "extra_address"
    const val EXTRA_SENDER = "extra_sender"
    const val EXTRA_INVITATION_HASH = "extra_invitation_hash"

    const val EXTRA_IS_INVITING_PARTY = "extra_is_inviting_party"
    const val EXTRA_IS_SHOUT = "extra_is_shout"

    const val HANDSHAKE_EVENT_INCOMING_INVITATION = "handshake_event_incoming_invitation" // Send in notification.

    const val HANDSHAKE_EVENT_INCOMING_PUBLIC_KEY = "handshake_event_incoming_public_key"
    const val HANDSHAKE_EVENT_MESSAGE_FINISHED_SENDING = "handshake_event_message_finished_sending"

    const val SHOUT_MESSAGE_CHANNEL = "shout_messages"
    const val SHOUT_HANDSHAKE_CHANNEL = "shout_handshake"


}
