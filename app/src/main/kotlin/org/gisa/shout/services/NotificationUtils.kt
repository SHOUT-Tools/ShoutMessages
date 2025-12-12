package org.gisa.shout.services

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.TaskStackBuilder
import org.fossify.messages.models.Message
import org.gisa.shout.models.ShoutMessageCompletionStatus

class NotificationUtils(val context: Context) {

    fun notifyOfInvitationToShout() {
        // TODO: Create an invite that, upon being clicked, takes you to the "accept invitation" activity.
    }

    fun notifyOfCompleteMessage(message: Message) {
//        val topIntent: Intent = Intent(context, MainPagerActivity::class.java)
//        val notifyIntent: Intent = Intent(context, ConversationActivity::class.java)
//        notifyIntent.putExtra("contactId", message.contact_id)
//        //        Intent notifyIntent = new Intent(context, ViewMessageActivity.class);
////        notifyIntent.putExtra("message_uid", message.message_uid);
//        notifyIntent.setFlags(
//            Intent.FLAG_ACTIVITY_NEW_TASK
//                or Intent.FLAG_ACTIVITY_CLEAR_TASK
//        )
//
//        val notifyPendingIntent = TaskStackBuilder.create(context)
//            .addNextIntentWithParentStack(topIntent)
//            .addNextIntentWithParentStack(notifyIntent)
//            .getPendingIntent(0, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
//
//        var builder: NotificationCompat.Builder = NotificationCompat.Builder(context, Constants.REC_CHANNEL_ID)
//        builder = builder.setSmallIcon(R.drawable.shout_white)
//            .setContentTitle("Shout Message Received")
//            .setContentText("Click to view the message")
//            .setAutoCancel(true)
//        builder.setContentIntent(notifyPendingIntent)
//        val notificationManager = NotificationManagerCompat.from(context)
//        // TODO: Something better than timestamp for ID?
//        notificationManager.notify(Util.timestamp() as Int, builder.build())
    }

    fun notifyOfMessageFromUnlinkedSender(result: ShoutMessageCompletionStatus) {
//        val topIntent: Intent = Intent(context, MainPagerActivity::class.java)
//        val notifyIntent: Intent = Intent(context, ContactDetailActivity::class.java)
//        notifyIntent.putExtra("contactId", res.contact.contactId)
//        notifyIntent.putExtra("showLinkPrompt", true)
//        notifyIntent.putExtra("showLinkPromptMessageId", res.unlinkedContactMessageId)
//        notifyIntent.setFlags(
//            Intent.FLAG_ACTIVITY_NEW_TASK
//                or Intent.FLAG_ACTIVITY_CLEAR_TASK
//        )
//
//        val notifyPendingIntent = TaskStackBuilder.create(context)
//            .addNextIntentWithParentStack(topIntent)
//            .addNextIntentWithParentStack(notifyIntent)
//            .getPendingIntent(0, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
//
//        var builder: NotificationCompat.Builder = NotificationCompat.Builder(context, Constants.REC_CHANNEL_ID)
//        builder = builder.setSmallIcon(R.drawable.shout_white)
//            .setContentTitle("Someone sent you a message")
//            .setContentText("Finish linking this contact to view the message")
//            .setAutoCancel(true)
//        builder.setContentIntent(notifyPendingIntent)
//        val notificationManager = NotificationManagerCompat.from(context)
//        // TODO: Something better than timestamp for ID?
//        notificationManager.notify(Util.timestamp() as Int, builder.build())
    }

    fun setupNotificationChannels(ctx: Context) {
        // Create the NotificationChannel, but only on API 26+ because
        // the NotificationChannel class is new and not in the support library
//        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
//            val name: CharSequence? = Constants.REC_CHANNEL_NAME
//            val description: String? = Constants.REC_CHANNEL_DESC
//            val importance = NotificationManager.IMPORTANCE_HIGH
//            val channel = NotificationChannel(Constants.REC_CHANNEL_ID, name, importance)
//            channel.setDescription(description)
//            val notificationManager = ctx.getSystemService<NotificationManager?>(
//                NotificationManager::class.java)
//            notificationManager.createNotificationChannel(channel)
//            channel.setShowBadge(false) // Disable numeric badges on some devices
//        }
    }
}
