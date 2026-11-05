package tools.shout.mobile.utils.sending

import android.content.Context
import com.klinker.android.send_message.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.fossify.messages.extensions.getHandshakeSubId
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.messagingUtils
import org.fossify.messages.messaging.getSendMessageSettings
import kotlin.time.Duration.Companion.milliseconds


class OutgoingSendQueueUtils(val context: Context) {
    val messagingUtils = context.messagingUtils
    val settings by lazy { context.getSendMessageSettings() }
    val loggingUtils = context.loggingUtils

    val secondsTimeDelayBetweenSends = 5L

    suspend fun queueTextsForSending(smsTexts: List<String>, phoneNumber: String) {
        if (smsTexts.isEmpty()) return

        withContext(Dispatchers.IO) {
            for ((index, smsText) in smsTexts.withIndex()) {
                if (index > 0) {
                    delay((secondsTimeDelayBetweenSends * 1000).milliseconds)
                }

                try {
                    var subId = context.getHandshakeSubId(phoneNumber)
                    if (subId == -1) {
                        subId = Settings.DEFAULT_SUBSCRIPTION_ID
                    }

                    messagingUtils.sendSmsMessage(
                        text = smsText,
                        addresses = setOf(phoneNumber),
                        subId = subId,
                        requireDeliveryReport = settings.deliveryReports,
                        messageId = null
                    )
                    loggingUtils.secureLog("Successfully sent queued resend segment ${index + 1} of ${smsTexts.size} to $phoneNumber")
                } catch (e: Exception) {
                    loggingUtils.secureLog("Error sending queued resend segment ${index + 1} to $phoneNumber: ${e.message}")
                }
            }
        }
    }

}
