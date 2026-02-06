//package org.gisa.shout.services
//
//import android.content.Context
//import android.icu.text.MessageFormat
//import android.telephony.SmsManager
//import android.widget.Toast
//import org.fossify.messages.extensions.reassemblyUtils
//import org.fossify.messages.extensions.shoutMessagePartsDB
//import org.fossify.messages.messaging.SmsSender
//import org.gisa.shout.Constants
//import org.gisa.shout.Util
//import org.fossify.messages.shout.ShoutMessageCompletionState
//import org.fossify.messages.shout.ResendRequestParseResult
//import java.util.regex.Pattern
//
//// Resend request is formatted as "R|[bufferId][part_id_0][part_id_1]..."
//
////  TODO: See if we can do retries with Work tasks rather than intents/alarmManger. SDK level OK for this?
//// TODO: Make sure we handle a situation where the terminal message never arrived
//
//class RetrySendingUtils(val context: Context) {
//
//    val reassemblyUtils = context.reassemblyUtils
//    val messagePartsDb = context.shoutMessagePartsDB
//
//    fun generateResendRequest(bufferId: Int, missingParts: MutableList<Int>): String {
//        var message = String.format("R|%02X", bufferId)
//        for (partIndex in missingParts) {
//            message += String.format("%03X", partIndex)
//        }
//        return message
//    }
//
//    fun isResendRequest(smsText: String): Boolean {
//        return smsText.startsWith("R|")
//    }
//
//    fun parseResendRequest(messageText: String): ResendRequestParseResult {
//        val partIds = ArrayList<Int>()
//        val pattern = Pattern.compile("R\\|([0-9A-F]{2})([0-9A-F]{3,60})")
//        val matcher = pattern.matcher(messageText)
//        var bufferId = -1
//        if (matcher.find()) {
//            bufferId = Util.hexToInt(matcher.group(1))
//            val allPartIds = matcher.group(2)
//            if (allPartIds.length % 3 == 0) {
//                var i = 0
//                while (i <= allPartIds.length - 3) {
//                    partIds.add(Util.hexToInt(allPartIds.substring(i, i + 3)))
//                    i += 3
//                }
//            }
//        }
//        return ResendRequestParseResult(bufferId, partIds)
//    }
//
//    fun evaluateMissingPartsThenRespond(bufferId: Int, phone: String?, context: Context?) {
//        val missingPartsSituation = reassemblyUtils.checkForCompletion(bufferId)
//        when (missingPartsSituation) {
//            ShoutMessageCompletionState.COMPLETE -> {
//                print("Tried to send resend request but no missing parts found")
//            }
//
//            is ShoutMessageCompletionState.INCOMPLETE_FINISHED_WITH_MISSING_PARTS -> {
//                val numParts = missingPartsSituation.numParts
//                val missingIndices = missingPartsSituation.missingPartsIndices
//                val lastPartReceived = missingPartsSituation.lastPartReceived
//
//                requestResend(bufferId, missingPartsSituation)
//            }
//
//            is ShoutMessageCompletionState.INCOMPLETE_NO_TERMINAL_YET -> {
//                print("Tried to send resend request but it is premature, as we have not yet received the concluding message")
//            }
//        }
//    }
//
//    fun requestResend(bufferId: Int, missingPartsSituation: ShoutMessageCompletionState) {
//        val smsManager = SmsManager.getDefault()
//        Toast.makeText(context, MessageFormat.format("Shout: Requesting resend of {0} dropped message(s).", missingPartIndices.size), Toast.LENGTH_SHORT)
//                .show()
//        val resendRequestMessage = generateResendRequest(bufferId, missingPartsSituation.missingPartsIndices)
//        print("Message incomplete in re-check, sending resend request: " + resendRequestMessage)
//        smsManager.sendTextMessage(phone, null, resendRequestMessage, null, null)
//    }
//
//    fun resendDroppedParts(context: Context?, mpDBHelper: MessagePartsDBHelper, sms_body: String, from_phone: String?) {
//        val result: ResendRequestParseResult = parseResendRequest(sms_body)
//        if (result.validResendRequest()) {
//            Log.d(Constants.TAG, MessageFormat.format("Valid resend request, resending {0} requested parts...", result.partIds.size()))
//            for (partId in result.partIds) {
//                val part: MessagePartModel = mpDBHelper.getLatestOutgoingPartForResend(result.bufferId, partId, from_phone)
//                val sender: SmsSender = SmsSender(context, null)
//                sender.sendSMS(from_phone, part.getResendSMS())
//            }
//        }
//    }
//
//
//fun recheckIntent(checksStartTs: Long): PendingIntent? {
//    var checksStartTs = checksStartTs
//    if (checksStartTs == 0L) checksStartTs = Util.timestamp()
//    val requestCode = 100 // TODO Confirm OK to not regenerate
//    return null
//    TODO("Check if we want to do this this way")
//
////        val broadcastReceiverIntent: Intent = Intent(this.context, CompletionRecheckBroadcastReceiver::class.java)
////        broadcastReceiverIntent.putExtra("checksStartTs", checksStartTs)
////        return PendingIntent.getBroadcast(context, requestCode, broadcastReceiverIntent, PendingIntent.FLAG_UPDATE_CURRENT)
//}
//
//fun scheduleRechecks() {
//    // TODO: Make this a pref, etc. eventually #lowpriority
//    val checkStyle = Constants.CompletionCheckStyle.WINDOWS
//
//    // Schedule broadcast receiver run via AlarmManager
////        val workManager = getWorkManager()
//    if (checkStyle === Constants.CompletionCheckStyle.WINDOWS) {
//        Log.d(
//            Constants.TAG, MessageFormat.format(
//                "[COMPLETION CHECKS] Scheduling first recheck window to run in {0} within a {1} seconds window",
//                Constants.WINDOW_RECHECK_INTERVAL_SEC, Constants.WINDOW_RECHECK_INTERVAL_SEC
//            )
//        )
//        val delayMs = 1000L * Constants.WINDOW_RECHECK_INTERVAL_SEC
//        val lengthMs = 1000L * Constants.WINDOW_RECHECK_INTERVAL_SEC
////            workManager.setWindow(AlarmManager.ELAPSED_REALTIME_WAKEUP, delayMs, lengthMs, this.recheckIntent(0)!!)
//    } else if (checkStyle === Constants.CompletionCheckStyle.REPEATING) {
//        Log.d(
//            Constants.TAG, MessageFormat.format(
//                "[COMPLETION CHECKS] Scheduling rechecks to run at intervals of {0} after {1} seconds from now",
//                Constants.RECHECK_INTERVAL_SEC, Constants.RECHECK_INTERVAL_SEC
//            )
//        )
//        val delayMs = 1000L * Constants.RECHECK_INTERVAL_SEC
//        val intervalMs = 1000L * Constants.RECHECK_INTERVAL_SEC
////            workManager.setInexactRepeating(AlarmManager.ELAPSED_REALTIME_WAKEUP, delayMs, intervalMs, this.recheckIntent(0)!!)
//    }
//}
//
//}
