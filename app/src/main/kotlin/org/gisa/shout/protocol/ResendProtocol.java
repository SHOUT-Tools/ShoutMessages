//package org.gisa.shout.protocol;
//
//import android.content.Context;
//import android.telephony.SmsManager;
//import android.util.Log;
//import android.widget.Toast;
//
//import java.text.MessageFormat;
//import java.util.ArrayList;
//import java.util.List;
//import java.util.regex.Matcher;
//import java.util.regex.Pattern;
//
//import tools.shout.mobile.Constants;
//import tools.shout.mobile.Util;
//import tools.shout.mobile.datastructures.MissingPartsResult;
//import tools.shout.mobile.datastructures.ResendRequestParseResult;
//import tools.shout.mobile.db.MessagePartModel;
//import tools.shout.mobile.db.MessagePartsDBHelper;
//import tools.shout.mobile.sms.SMSSender;
//
//
//public class ResendProtocol {
//
//	public static String generateResendRequest(int message_id, List<Integer> missingParts) {
//		String message = String.format("R|%02X", message_id);
//		for (Integer partIdx : missingParts) {
//			message += String.format("%03X", partIdx);
//		}
//		return message;
//	}
//
//	public static boolean isResendRequest(String smsText) {
//		// TODO: Regex
//		return smsText.startsWith("R|");
//	}
//
//	public static ResendRequestParseResult parseResendRequest(String messageText) {
//		ArrayList<Integer> part_ids = new ArrayList<Integer>();
//		Pattern pattern = Pattern.compile("R\\|([0-9A-F]{2})([0-9A-F]{3,60})");
//		Matcher matcher = pattern.matcher(messageText);
//		int message_id = -1;
//		if (matcher.find()) {
//			message_id = Util.hexToInt(matcher.group(1));
//			String all_part_ids = matcher.group(2);
//			if (all_part_ids.length() % 3 == 0) {
//				for (int i=0; i<=all_part_ids.length()-3; i+=3) {
//					part_ids.add(Util.hexToInt(all_part_ids.substring(i, i+3)));
//				}
//			}
//		}
//		return new ResendRequestParseResult(message_id, part_ids);
//	}
//
//	public static void sendResendRequest(MessagePartsDBHelper mpDBHelper, int message_id, String phone, Context context) {
//		// Resend request is formatted as "R|[message_id][part_id_0][part_id_1]..."
//		MissingPartsResult res = mpDBHelper.missingParts(message_id, phone);
//		if (res.missingPartIdxs != null) {
//			SmsManager smsManager = SmsManager.getDefault();
//			Toast.makeText(context, MessageFormat.format("Shout: Requesting resend of {0} dropped message(s).", res.missingPartIdxs.size()), Toast.LENGTH_SHORT).show();
//			String resendRequestMessage = ResendProtocol.generateResendRequest(message_id, res.missingPartIdxs);
//			Log.d(Constants.TAG, "Message incomplete in re-check, sending resend request: " + resendRequestMessage);
//			smsManager.sendTextMessage(phone, null, resendRequestMessage, null, null);
//		} else {
//			Log.d(Constants.TAG, "Tried to send resend request but no missing parts found");
//		}
//	}
//
//	public static void resendDroppedParts(Context context, MessagePartsDBHelper mpDBHelper, String sms_body, String from_phone) {
//		ResendRequestParseResult result = ResendProtocol.parseResendRequest(sms_body);
//		if (result.validResendRequest()) {
//			Log.d(Constants.TAG, MessageFormat.format("Valid resend request, resending {0} requested parts...", result.partIds.size()));
//			for (int part_id : result.partIds) {
//				MessagePartModel part = mpDBHelper.getLatestOutgoingPartForResend(result.message_id, part_id, from_phone);
//				SMSSender sender = new SMSSender(context, null);
//				sender.sendSMS(from_phone, part.getResendSMS());
//			}
//		}
//	}
//}
