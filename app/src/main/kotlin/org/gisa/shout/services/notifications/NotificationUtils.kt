package org.gisa.shout.services.notifications

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import org.fossify.commons.extensions.getMyContactsCursor
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.extensions.getNameFromAddress
import org.fossify.messages.extensions.notificationHelper

class NotificationUtils(val context: Context) {

    fun showReceivedShoutNotification(
        messageId: Long,
        address: String,
        body: String,
        threadId: Long,
        bitmap: Bitmap?,
    ) {
        val privateCursor = context.getMyContactsCursor(favoritesOnly = false, withPhoneNumbersOnly = true)
        ensureBackgroundThread {
            val senderName = context.getNameFromAddress(address, privateCursor)

            Handler(Looper.getMainLooper()).post {

                context.notificationHelper.showMessageNotification(
                    messageId = messageId,
                    address = address,
                    body = body,
                    threadId = threadId,
                    bitmap = bitmap,
                    sender = senderName
                )
            }
        }
    }
}
