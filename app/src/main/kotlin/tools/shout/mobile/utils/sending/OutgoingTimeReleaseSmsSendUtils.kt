package tools.shout.mobile.utils.sending

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.fossify.messages.extensions.getHandshakeSubId
import org.fossify.messages.extensions.messagingUtils
import org.fossify.messages.messaging.getSendMessageSettings
import kotlin.time.Duration.Companion.milliseconds


class OutgoingTimeReleaseSmsSendUtils(val context: Context) {
    val messagingUtils = context.messagingUtils
    val settings by lazy { context.getSendMessageSettings() }

    val secondsTimeDelayBetweenSends = 5L

    suspend fun queueTextsForSending(smsTexts: List<String>, phoneNumber: String) {
        withContext(Dispatchers.IO) {

            for (smsText in smsTexts) {

                delay((secondsTimeDelayBetweenSends * 1000).milliseconds)
                messagingUtils.sendSmsMessage(
                    text = smsText,
                    addresses = setOf(phoneNumber),
                    subId = context.getHandshakeSubId(phoneNumber),
                    requireDeliveryReport = settings.deliveryReports,
                    messageId = null
                )
            }
        }
    }

}
