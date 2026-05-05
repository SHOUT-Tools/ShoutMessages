package org.gisa.shout.services.sending

import android.content.Context
import java.util.concurrent.TimeUnit

class OutgoingTimeReleaseSmsSendUtils(val context: Context) {


    val secondsTimeDelayBetweenSends = 5

    fun queueSmsForTimeDelayedSending(smsTexts: List<String>, phoneNumber: String) {
        val messageWorker = getMessageWorker()

        val sendRequest =
            PeriodicWorkRequestBuilder<SendNextSmsMessageWorker>(secondsTimeDelayBetweenSends, TimeUnit.SECONDS)
                // Additional configuration
                .build()
    }

    fun getMessageWorker(context: Context, smsTexts: List<String>, phoneNumber: String): Worker {

    }

    class SendNextSmsMessageWorker: Worker {

    }

}
