package org.gisa.shout.services.notifications

import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager.IMPORTANCE_HIGH
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.Intent.EXTRA_PHONE_NUMBER
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import org.fossify.commons.extensions.getMyContactsCursor
import org.fossify.commons.extensions.notificationManager
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.R
import org.fossify.messages.activities.shout.NewHandshakeActivity
import org.fossify.messages.extensions.getNameFromAddress
import org.fossify.messages.extensions.notificationHelper
import org.fossify.messages.helpers.THREAD_TITLE
import org.gisa.shout.Constants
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

    // TODO: Add name parameter
    // TODO: If you're already in a session? If it's validated, don't send the notification.

    fun notifyUserOfInvitationToShout(
            message: ShoutEncodableHandshakeMessage.InvitationToShout,
            phoneNumber: String,
            name: String,
            sessionId: ShoutSessionId?
        ) {

        Log.d("Shout", "Notifying user of invitation to Shout")
        val sender = phoneNumber // TODO: Make this smarter
        val channelId = Constants.SHOUT_HANDSHAKE_CHANNEL
        createChannel(channelId, "Handshake request")
        val inviteTitle = "Invitation to a secure Shout chat"
        val inviteText = "$sender has invited you to set up a private conversation."

        // TODO: DRY this so we don't repeat from MainActivity

        val intent = Intent(context, NewHandshakeActivity::class.java).apply {
            putExtra(EXTRA_PHONE_NUMBER, phoneNumber)
            putExtra(EXTRA_INVITATION_HASH, message.invitationHash)
            putExtra(EXTRA_IS_INVITING_PARTY, false)
            putExtra(EXTRA_SESSION_ID, sessionId)
            putExtra(THREAD_TITLE, name)
        }

        val pendingIntent = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_messenger)
            .setContentTitle(inviteTitle)
            .setContentText(inviteText)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)

        with(NotificationManagerCompat.from(context)) {
            if (ActivityCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                println("Didn't have permission for handshake notification")
                    return@with
            }

            // notificationId is a unique int for each notification that you must define.
            notify(getNotificationId(), builder.build())
        }
    }

    // Incrementing notification ID

    private fun getNotificationId(): Int {
        val id = System.currentTimeMillis().toInt()
        return id
    }

    private fun createChannel(id: String, name: String) {
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .setLegacyStreamType(AudioManager.STREAM_NOTIFICATION)
            .build()

        val importance = IMPORTANCE_HIGH
        NotificationChannel(id, name, importance).apply {
            setBypassDnd(false)
            enableLights(true)
            enableVibration(true)
            context.notificationManager.createNotificationChannel(this)
        }
    }



}
