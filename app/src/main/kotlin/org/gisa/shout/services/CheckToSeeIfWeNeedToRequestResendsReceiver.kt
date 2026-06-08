//package org.gisa.shout.services
//
//import android.content.BroadcastReceiver
//import android.content.Context
//import android.content.Intent
//import android.util.Log
//import org.fossify.messages.extensions.reassemblyUtils
//import org.fossify.messages.extensions.shoutMessageBufferDB
//import org.fossify.messages.interfaces.ShoutMessageBufferDao
//import org.fossify.messages.models.Message
//import org.gisa.shout.Constants
//import org.gisa.shout.utils.misc.UtilsMisc
//import org.gisa.shout.utils.codec.ReassemblyUtils
//import java.text.MessageFormat
//
//// This daemon starts running as soon as a "first of multiple" part arrives.
//
//// Manages incomplete messages.
//
//// Potentially updates UI
//
//// How do we make sure we have not sent redundant resend requests?
//
//// Make sure we ignore parts that come in that we don't need! But i guess they won't be part 1 so at least those wouldn't set off an infinite loop
//
//// TODO: Do this with Work Manager
//
//// TODO: Idea of "stale"
//
//
//class CheckToSeeIfWeNeedToRequestResendsReceiver : BroadcastReceiver() {
//
//        private lateinit var reassemblyUtils: ReassemblyUtils
//        private lateinit var buffersDb: ShoutMessageBufferDao
//
//        override fun onReceive(context: Context, intent: Intent) {
//
//            reassemblyUtils = context.reassemblyUtils
//            buffersDb = context.shoutMessageBufferDB
//
//            val shouldCancelTheseChecks = getShouldCancelTheseChecks(intent)
//            val tsStart: Long = UtilsMisc.getTimestampNow() - Constants.INCOMING_SMS_RECENT_MINS * 60
//
//            if (isStillWaitingForMissingParts()) {
//                checkForMessageCompletion()
//                scheduleNewChecks()
//            }
//            else {
//                stopMessageCompletionTasks()
//            }
//
////            val messageCursor: Cursor = decoder.mDBHelper.queryPartialMessagesForRecheck(tsStart)
////            if (messageCursor.getCount() > 0) {
////                while (messageCursor.moveToNext()) {
////                    val msg: MessageModel = MessageDBHelper.fromCursor(messageCursor)
////                    checkMessageCompletion(msg, context)
////                }
////            } else {
////                // No partial messages found, cancel
////                shouldCancelTheseChecks = true
////            }
////            if (shouldCancelTheseChecks) {
////                Log.d(Constants.TAG, "[COMPLETION CHECKS] Cancelling/avoiding schedule of further completion checks")
////            } else {
////                    // If uncancelled, and using window style, set next window
////                Log.d(
////                    Constants.TAG, MessageFormat.format(
////                        "[COMPLETION CHECKS] Scheduling next recheck window to run in {0} secs within a {1} sec window",
////                        Constants.WINDOW_RECHECK_INTERVAL_SEC, Constants.WINDOW_RECHECK_INTERVAL_SEC
////                    )
////                )
////                val delayMs: Long = 1000L * Constants.WINDOW_RECHECK_INTERVAL_SEC
////                val lengthMs: Long = 1000L * Constants.WINDOW_RECHECK_INTERVAL_SEC
////                alarmManager.setWindow(AlarmManager.ELAPSED_REALTIME_WAKEUP, delayMs, lengthMs, decoder.recheckIntent(checksStartTs))
////            }
////            messageCursor.close()
//        }
//
//    private fun getShouldCancelTheseChecks(intent: Intent): Boolean {
//        val checksStartTs = intent.getLongExtra("checksStartTs", 0)
//        val runTime: Long = UtilsMisc.getTimestampNow() - checksStartTs
//        runTime > Constants.INCOMING_SMS_RECENT_MINS * 60
//        Log.d(Constants.TAG, MessageFormat.format("[COMPLETION CHECKS] Receiver fired for repeating rechecks ({0} seconds after start)...", runTime))
//    }
//
//    private fun isStillWaitingForMissingParts(): Boolean {
//        // Iterate through buffers
//    }
//
//    private fun checkForMessageCompletion(): Boolean {
//    }
//
//    private fun scheduleNewChecks() {
//
//    }
//
//    private fun stopMessageCompletionTasks() {
//
//    }
//
//    private fun checkMessageCompletion(message: Message, context: Context) {
//    // Check to see if message is complete
//
//        Log.d(Constants.TAG, MessageFormat.format("Rechecking parts for message ID {0}...", msg.message_id))
//
//        var messageCompleted = false
//        val res: MissingPartsResult = decoder.mpDBHelper.missingParts(msg.message_id, msg.contact_phone)
//        val haveAll = res.missingPartIdxs != null && res.missingPartIdxs.size() === 0
//        if (haveAll) {
//            val msgComplete: MessageModel? = decoder.attemptToProcessComplete(msg.message_id, msg.contact_phone)
//            if (msgComplete != null) {
//                messageCompleted = true
//                Notifications.notifyOfCompleteMessage(context.getApplicationContext(), msgComplete)
//            }
//        }
//        if (!messageCompleted) {
//            val doResend = decoder.twoWayProtocolEnabled() && msg.shouldRequestResend()
//            if (doResend) {
//                // Still not complete after re-check, send resend request
//                ResendProtocol.sendResendRequest(decoder.mpDBHelper, msg.message_id, msg.contact_phone, context)
//
//                // Update db to track resend time
//                msg.ts_resend_request = Util.timestamp()
//                decoder.mDBHelper.insertOrUpdateMessage(msg)
//            }
//
//            if (res.n_parts > msg.n_parts) {
//                // Update n_parts and ts_latest_part_received in message DB
//                msg.n_parts = res.n_parts
//                msg.ts_latest_part_received = res.latest_part_ts
//                Log.d(Constants.TAG, MessageFormat.format("Update n_parts to {0}...", msg.n_parts))
//                decoder.mDBHeålper.insertOrUpdateMessage(msg)
//            }
//        }
//    }
//}
