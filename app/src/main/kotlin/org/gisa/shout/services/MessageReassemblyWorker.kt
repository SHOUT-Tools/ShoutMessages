//package org.gisa.shout.services
//
//import android.content.Context
//import android.database.Cursor
//import android.util.Log
//import androidx.work.Worker
//import androidx.work.WorkerParameters
//import org.fossify.messages.models.Message
//import org.gisa.shout.Constants
//import org.gisa.shout.Util
//import java.text.MessageFormat
//
///** Support for two modes (repeating, and re-scheduling windows)
//
//Runs every X seconds (via Alarm) after a new incoming first-of-multiple Shout SMS is received
//
//Checks DB for all partial incoming messages and checks completion status of each
//
//Also updates n_parts attribute for tracking and updating UI
//
//If resend conditions met, will trigger a resend request
//
//Cancels repeating alarm if no partial messages remain
//**/
//
//// TODO: Manage in prefs whether the two way protocol is enabled. (Double check what this is?)
//
//class MessageReassemblyWorker(appContext: Context, workerParams: WorkerParameters): Worker(appContext, workerParams) {
//
//    val CHECKS_START_TS = "CHECKS_START_TS"
//
//    private fun getPreferredCompletionCheckStyle(): Constants.CompletionCheckStyle {
//        return Constants.CompletionCheckStyle.WINDOWS // TODO: Make this a pref
//    }
//
//    override fun doWork(): Result {
//        val checksStartTs = inputData.getLong(CHECKS_START_TS, 0)
//        val runTime: Long = Util.timestamp() - checksStartTs
//
//        val completionCheckStyle = getPreferredCompletionCheckStyle()
//
//        var doCancel = runTime > Constants.INCOMING_SMS_RECENT_MINS * 60
//        Log.d(Constants.TAG, MessageFormat.format("[COMPLETION CHECKS] Receiver fired for repeating rechecks ({0} seconds after start)...", runTime))
//
//        val tsStart: Long = Util.timestamp() - Constants.INCOMING_SMS_RECENT_MINS * 60
//
//        val messageCursor: Cursor = decoder.mDBHelper.queryPartialMessagesForRecheck(tsStart)
//        if (messageCursor.getCount() > 0) {
//            while (messageCursor.moveToNext()) {
//                val msg: MessageModel = MessageDBHelper.fromCursor(messageCursor)
//                checkMessageCompletion(msg, context)
//            }
//        } else {
//            // No partial messages found, cancel
//            doCancel = true
//        }
//        if (doCancel) {
//            Log.d(Constants.TAG, "[COMPLETION CHECKS] Cancelling/avoiding schedule of further completion checks")
//            if (completionCheckStyle == Constants.CompletionCheckStyle.REPEATING) {
//                // TODO: Convert this to a workManager task
//                // TODO: What are we canceling exactly?
//                alarmManager.cancel(decoder.recheckIntent(checksStartTs))
//            }
//        } else {
//            if (completionCheckStyle == Constants.CompletionCheckStyle.WINDOWS) {
//                // If uncancelled, and using window style, set next window
//                Log.d(
//                    Constants.TAG, MessageFormat.format(
//                        "[COMPLETION CHECKS] Scheduling next recheck window to run in {0} secs within a {1} sec window",
//                        Constants.WINDOW_RECHECK_INTERVAL_SEC, Constants.WINDOW_RECHECK_INTERVAL_SEC
//                    )
//                )
//                val delayMs: Long = 1000L * Constants.WINDOW_RECHECK_INTERVAL_SEC
//                val lengthMs: Long = 1000L * Constants.WINDOW_RECHECK_INTERVAL_SEC
//                // TODO: Convert this to a workManager task
//                alarmManager!!.setWindow(AlarmManager.ELAPSED_REALTIME_WAKEUP, delayMs, lengthMs, decoder.recheckIntent(checksStartTs))
//            }
//        }
//        messageCursor.close()
//    }
//
//    private fun checkMessageCompletion(message: Message, context: Context) {
//        Log.d(Constants.TAG, MessageFormat.format("Rechecking parts for message in buffer ID {0}...", message.message_id))
//        decoder.setContact(null) // Contact populated in attemptToProcessComplete()
//        var messageCompleted = false
//        val res: MissingPartsResult = decoder.mpDBHelper.missingParts(message.message_id, message.contact_phone)
//        val haveAll = res.missingPartIndices != null && res.missingPartIndices.size() === 0
//        if (haveAll) {
//            val msgComplete: MessageModel? = decoder.attemptToProcessComplete(message.message_id, message.contact_phone)
//            if (msgComplete != null) {
//                messageCompleted = true
//                notificationsUtils.notifyOfCompleteMessage(context.getApplicationContext(), msgComplete)
//            }
//        }
//        if (!messageCompleted) {
//            val doResend = decoder.twoWayProtocolEnabled() && message.shouldRequestResend()
//            if (doResend) {
//                // Still not complete after re-check, send resend request
//                resendUtils.sendResendRequest(message.message_id, message.contact_phone, context)
//
//                // Update db to track resend time
//                message.ts_resend_request = Util.timestamp()
//                decoder.mDBHelper.insertOrUpdateMessage(message)
//            }
//
//            if (res.n_parts > message.n_parts) {
//                // Update n_parts and ts_latest_part_received in message DB
//                message.n_parts = res.n_parts
//                message.ts_latest_part_received = res.latest_part_ts
//                Log.d(Constants.TAG, MessageFormat.format("Update n_parts to {0}...", message.n_parts))
//                decoder.mDBHelper.insertOrUpdateMessage(message)
//            }
//        }
//    }
//
//}
