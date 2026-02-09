package org.gisa.shout.services.notifications

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import org.fossify.commons.extensions.getMyContactsCursor
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.R
import org.fossify.messages.activities.shout.NewHandshakeActivity
import org.fossify.messages.extensions.getNameFromAddress
import org.fossify.messages.extensions.notificationHelper
import org.fossify.messages.helpers.NOTIFICATION_CHANNEL_ID
import org.gisa.shout.Constants.EXTRA_ADDRESS
import org.gisa.shout.Constants.EXTRA_INVITATION_HASH
import org.gisa.shout.Constants.EXTRA_IS_INVITING_PARTY
import org.gisa.shout.Constants.EXTRA_SENDER
import org.gisa.shout.Constants.EXTRA_SESSION_ID
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.services.codec.models.ShoutEncodableHandshakeMessage
import org.gisa.shout.services.session.ShoutHandshakeMessage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale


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

    fun notifyUserOfInvitationToShout(
            message: ShoutEncodableHandshakeMessage.InvitationToShout,
            phoneNumber: String,
            sessionId: ShoutSessionId
        ) {
        val sender = "Unknown sender" // TODO: Make this smarter
        val channelId = NOTIFICATION_CHANNEL_ID
        val inviteTitle = "Invitation to a private Shout chat"
        val inviteText = "$sender has invited you to set up an encrypted conversation."

        val intent = Intent(context, NewHandshakeActivity::class.java).apply {
            putExtra(EXTRA_SENDER, sender)
            putExtra(EXTRA_ADDRESS, phoneNumber)        // TODO: Right?
            putExtra(EXTRA_INVITATION_HASH, message.invitationHash)
            putExtra(EXTRA_SESSION_ID, sessionId)
            putExtra(EXTRA_IS_INVITING_PARTY, false)
        }

        val pendingIntent = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_messenger)
            .setContentTitle(inviteTitle)
            .setContentText(inviteText)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)

        with(NotificationManagerCompat.from(context)) {
            if (ActivityCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                // TODO: Ask for missing permissions
                return@with

            }
            // notificationId is a unique int for each notification that you must define.
            notify(getNotificationId(), builder.build())
        }
    }

    // Incrementing notification ID

    private fun getNotificationId(): Int {
        val now = Date()
        val id = SimpleDateFormat("ddHHmmss", Locale.US).format(now).toInt()
        return id
    }

    private fun createID(): Int {
        val now = Date()
        val id = SimpleDateFormat("ddHHmmss", Locale.US).format(now).toInt()
        return id
    }

}
