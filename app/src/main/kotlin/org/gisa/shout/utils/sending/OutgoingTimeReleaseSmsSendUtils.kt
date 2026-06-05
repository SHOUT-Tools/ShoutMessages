package org.gisa.shout.utils.sending

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.work.Worker
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.fossify.messages.extensions.getHandshakeSubId
import org.fossify.messages.extensions.messagingUtils
import org.fossify.messages.messaging.getSendMessageSettings
import java.util.Calendar
import kotlin.jvm.java
import kotlin.time.Duration.Companion.milliseconds

// TODO: Decide if we need a foreground service for this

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
