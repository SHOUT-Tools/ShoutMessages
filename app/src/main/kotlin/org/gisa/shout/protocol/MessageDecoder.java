//package org.gisa.shout.protocol;
//
//import static tools.shout.mobile.Constants.DIRECTION_IN;
//
//import android.app.AlarmManager;
//import android.app.PendingIntent;
//import android.content.Context;
//import android.content.Intent;
//import android.content.SharedPreferences;
//import android.graphics.Bitmap;
//import android.graphics.BitmapFactory;
//import android.net.Uri;
//import android.util.Base64;
//import android.util.Log;
//import android.widget.Toast;
//
//import androidx.preference.PreferenceManager;
//
//import com.google.firebase.crashlytics.FirebaseCrashlytics;
//
//import java.io.IOException;
//import java.text.MessageFormat;
//import java.util.regex.Matcher;
//import java.util.regex.Pattern;
//
//import tools.shout.mobile.Constants;
//import tools.shout.mobile.R;
//import tools.shout.mobile.Util;
//import tools.shout.mobile.datastructures.ReceivePartResult;
//import tools.shout.mobile.datastructures.StitchedResult;
//import tools.shout.mobile.db.ContactModel;
//import tools.shout.mobile.db.ContactsDBHelper;
//import tools.shout.mobile.db.MessageDBHelper;
//import tools.shout.mobile.db.MessageModel;
//import tools.shout.mobile.db.MessagePartModel;
//import tools.shout.mobile.db.MessagePartsDBHelper;
//import tools.shout.mobile.encryption.AesGcmCipher;
//import tools.shout.mobile.encryption.KeyExchangeHandler;
//import tools.shout.mobile.media.MediaHelper;
//import tools.shout.mobile.receivers.CompletionRecheckBroadcastReceiver;
//
// TODO: Port this from old app to use our new RoomDB models.
// TODO: Think about reducing coupling to the old DB and classes.
//
//public class MessageDecoder {
//	// Class to handle decoding incoming messages
//
//	public Context context;
//	public ContactModel contact; // Sender or recipient
//	public MessagePartsDBHelper mpDBHelper;
//	public ContactsDBHelper contactDBHelper;
//	public MessageDBHelper mDBHelper;
//	public KeyExchangeHandler keyExchangeHandler;
//	public int messageType;
//	public int nPartsReceived;
//	public SharedPreferences sharedPref;
//	public Constants.COMPLETION_CHECK_STYLE checkStyle = Constants.COMPLETION_CHECK_STYLE.WINDOWS;
//
//	public MessageDecoder(Context context, ContactModel contact) {
//		this.keyExchangeHandler = new KeyExchangeHandler();
//		this.context = context;
//		this.contact = contact;
//		this.mpDBHelper = new MessagePartsDBHelper(context);
//		this.mpDBHelper.open();
//		this.mDBHelper = new MessageDBHelper(context);
//		this.mDBHelper.open();
//		this.contactDBHelper = new ContactsDBHelper(context);
//		this.contactDBHelper.open();
//		this.sharedPref = PreferenceManager.getDefaultSharedPreferences(this.context);
//	}
//
//	public boolean twoWayProtocolEnabled() {
//		return sharedPref.getBoolean(this.context.getString(R.string.pref_two_way_drop), true);
//	}
//	public boolean hasContact() {
//		return this.contact != null;
//	}
//
//	public static int messageType(String cleanEncoded) throws NumberFormatException {
//		return Integer.parseInt(cleanEncoded.substring(0, 1));
//	}
//
//	public static boolean validMessagePartFormat(String sms_body_text) {
//		if (sms_body_text == null || sms_body_text.length() == 0) return false;
//		boolean first_ok = (sms_body_text.startsWith(Constants.DIV_SYMBOL) ||
//				(sms_body_text.startsWith(Constants.END_SYMBOL)) ||
//				(sms_body_text.startsWith(Constants.RESEND_SYMBOL)));
//		if (first_ok) {
//			Matcher m = Pattern.compile(Constants.METADATA_REGEX).matcher(sms_body_text);
//			int matchCount = 0;
//			while (m.find()) {
//				matchCount++;
//			}
//			return sms_body_text.length() > 10 && matchCount > 0;
//		} else return false;
//	}
//
//	public boolean getContactByPhone(String phone) {
//		ContactModel cm = this.contactDBHelper.getContactByPhone(phone);
//		boolean success = cm != null;
//		if (success) this.setContact(cm);
//		return success;
//	}
//
//	public void setContact(ContactModel contact) {
//		this.contact = contact;
//	}
//
//	public MessagePartModel parse(String sms_body_text, String sender_phone) {
//		// Attempt to parse a single SMS
//		// We assume now that message parts are prefixed with metadata, and,
//		// if terminal, end with a terminal suffix.
//		// Note: This method doesn't support the interspersed metadata regime.
//		// Format: |image_id(2)index(3)........
//		// If terminal, ends with: ...]image_id(2)index(3)
//		// If resend, prefixed with !
//		if (MessageDecoder.validMessagePartFormat(sms_body_text)) {
//			try {
//				boolean is_resend = false;
//				if (sms_body_text.startsWith(Constants.RESEND_SYMBOL)) {
//					is_resend = true;
//					sms_body_text = sms_body_text.substring(1); // Drop first
//				}
//				int message_id = Util.hexToInt(sms_body_text.substring(1, 3));
//				int index = Util.hexToInt(sms_body_text.substring(3, 6));
//
//				String cleanEncoded = sms_body_text.replaceAll(Constants.METADATA_REGEX, "");
//				boolean is_terminal = sms_body_text.contains(Constants.END_SYMBOL);
//				long ts = Util.timestamp();
//				MessagePartModel part =  new MessagePartModel(
//						message_id,
//						index,
//						is_terminal,
//						ts,
//						cleanEncoded,
//						DIRECTION_IN,
//						sender_phone);
//				part.is_resend = is_resend;
//				return part;
//			} catch (Exception e) {
//				Log.d(Constants.TAG, "Parse error: " + e);
//				return null;
//			}
//		} else return null;
//	}
//
//	public MessageModel attemptToProcessComplete(int message_id, String fromPhone) {
//		// Saves to DB and returns MessageModel if successful
//		MessageModel msg = null;
//		if (!this.hasContact()) this.getContactByPhone(fromPhone);
//		if (this.hasContact()) {
//			StitchedResult res = this.mpDBHelper.completeEncodedMessage(message_id, fromPhone);
//			if (res.content.length() > 0) {
//				msg = this.processFullCleanEncodedMessage(message_id, res.content, res.n_parts, this.context);
//			}
//		}
//		return msg;
//	}
//
//	public PendingIntent recheckIntent(long checksStartTs) {
//		if (checksStartTs == 0) checksStartTs = Util.timestamp();
//		int requestCode = 100; // TODO Confirm OK to not regenerate
//		Intent broadcastReceiverIntent = new Intent(this.context, CompletionRecheckBroadcastReceiver.class);
//		broadcastReceiverIntent.putExtra("checksStartTs", checksStartTs);
//		return PendingIntent.getBroadcast(context, requestCode, broadcastReceiverIntent, PendingIntent.FLAG_UPDATE_CURRENT);
//	}
//
//	public void scheduleRechecks() {
//		// Schedule broadcast receiver run via AlarmManager
//		AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
//		if (checkStyle == Constants.COMPLETION_CHECK_STYLE.WINDOWS) {
//			Log.d(Constants.TAG, MessageFormat.format("[COMPLETION CHECKS] Scheduling first recheck window to run in {0} within a {1} seconds window",
//					Constants.WINDOW_RECHECK_INTERVAL_SEC, Constants.WINDOW_RECHECK_INTERVAL_SEC));
//			long delayMs = 1000L * Constants.WINDOW_RECHECK_INTERVAL_SEC;
//			long lengthMs = 1000L * Constants.WINDOW_RECHECK_INTERVAL_SEC;
//			alarmManager.setWindow(AlarmManager.ELAPSED_REALTIME_WAKEUP, delayMs, lengthMs, this.recheckIntent(0));
//		} else if (checkStyle == Constants.COMPLETION_CHECK_STYLE.REPEATING) {
//			Log.d(Constants.TAG, MessageFormat.format("[COMPLETION CHECKS] Scheduling rechecks to run at intervals of {0} after {1} seconds from now",
//					Constants.RECHECK_INTERVAL_SEC, Constants.RECHECK_INTERVAL_SEC));
//			long delayMs = 1000L * Constants.RECHECK_INTERVAL_SEC;
//			long intervalMs = 1000L * Constants.RECHECK_INTERVAL_SEC;
//			alarmManager.setInexactRepeating(AlarmManager.ELAPSED_REALTIME_WAKEUP, delayMs, intervalMs, this.recheckIntent(0));
//		}
//	}
//
//	public ReceivePartResult receiveSMS(String sms_message_body, String from_phone) {
//		// Parse and store a single annotated SMS as a message part.
//		// If terminal or resend, immediately check if we now have all parts
//		Log.d(Constants.TAG, "FROM: " + from_phone + " MESSAGE (clipped): " + Util.truncate(sms_message_body, 10));
//		MessageModel msg = null;
//		boolean scheduling_recheck = false;
//		from_phone = Util.cleanPhone(from_phone);
//		boolean complete_from_unlinked_contact = false;
//		int unlinked_contact_message_id = -1;
//		boolean gotContact = this.getContactByPhone(from_phone);
//		if (gotContact) {
//			if (ResendProtocol.isResendRequest(sms_message_body)) {
//				ResendProtocol.resendDroppedParts(
//						this.context,
//						this.mpDBHelper,
//						sms_message_body,
//						from_phone);
//			} else {
//				MessagePartModel part = this.parse(sms_message_body, from_phone);
//				if (part != null) {
//					this.mpDBHelper.addPart(part);
//					boolean placeholderCreated = false;
//					boolean haveCompleteMessage = false;
//					if (part.shouldCreatePlaceholder()) {
//						// Add MessageModel immediately as placeholder
//						msg = MessageModel.NewIncoming(this.contact, part.message_id, 1);
//						mDBHelper.insertOrUpdateMessage(msg);
//						placeholderCreated = true;
//					}
//					if (part.shouldImmediatelyCheckForComplete()) {
//						// TODO: Should we do haveAllParts and attemptToProcessComplete with a single query? (performance)
//						haveCompleteMessage = this.mpDBHelper.haveAllParts(part.message_id, from_phone);
//						if (haveCompleteMessage) {
//							if (!this.contact.isLinked()) {
//								complete_from_unlinked_contact = true;
//								unlinked_contact_message_id = part.message_id;
//							} else {
//								msg = this.attemptToProcessComplete(part.message_id, from_phone);
//							}
//						}
//					}
//					if (placeholderCreated && !haveCompleteMessage) {
//						// Not complete yet, begin scheduled rechecks
//						scheduleRechecks();
//						scheduling_recheck = true;
//					}
//				}
//			}
//		} else Log.d(Constants.TAG, "No contact found matching phone " + from_phone + ". Can't decode...");
//		return new ReceivePartResult(msg, this.contact, scheduling_recheck, complete_from_unlinked_contact, unlinked_contact_message_id);
//	}
//
//	public MessageModel processFullCleanEncodedMessage(int message_id, String encoded, int n_parts, Context ctx) {
//		// If successfully processed, creates a MessageModel, stores to DB, updates contact, and
//		// returns this class.
//		if (!this.hasContact()) {
//			Log.d(Constants.TAG, "Can't link with contact, so can't decrypt");
//			return null;
//		}
//		MessageModel msg = null;
//		byte [] decrypted = decryptCleanEncoded(encoded);
//		if (decrypted == null) {
//			String log = "Error decrypting Shout message...";
//			Toast.makeText(this.context, log, Toast.LENGTH_SHORT).show();
//			Log.d(Constants.TAG, log);
//		} else {
//			Log.d(Constants.TAG, MessageFormat.format("Decrypted {0} bytes", decrypted.length));
//
//			// Maybe update existing record by querying for latest MessageModel matching sender, direction, and message_id
//			msg = mDBHelper.getPartialMessage(this.contact, message_id);
//			if (msg == null) {
//				msg = MessageModel.NewIncoming(this.contact, message_id, n_parts);
//			}
//			if (msg != null) {
//				msg.type = this.messageType;
//				msg.status = Constants.MSG_STATUS_FULL; // Mark complete
//				msg.n_parts = n_parts;
//				String lastMessageForContact = "";
//				if (this.messageType == Constants.TYPE_TEXT_MSG) {
//					msg.content_text = Util.bytesToString(decrypted);
//					lastMessageForContact = msg.content_text;
//				} else if (this.messageType == Constants.TYPE_IMAGE_MSG) {
//					Uri imageUri = null;
//					try {
//						imageUri = this.decryptAndSaveImage(message_id, decrypted, ctx);
//					} catch (IOException e) {
//						e.printStackTrace();
//						FirebaseCrashlytics.getInstance().recordException(e);
//					}
//					if (imageUri != null) msg.content_image_uri = imageUri.toString();
//					lastMessageForContact = Constants.LAST_MESSAGE_IMAGE_REC_PH;
//				}
//				mDBHelper.insertOrUpdateMessage(msg);
//				this.contact.setLastMessage(lastMessageForContact);
//				contactDBHelper.updateContact(this.contact);
//			}
//		}
//		return msg;
//	}
//
//	public MessageModel receiveCompleteMessage(String smsMessageText) {
//		// This is the handling method for full messages including metadata (either when pasted into
//		// EditText in UI, or received as a single long re-concatenated message).
//		// Returns either null, or a MessageModel object
//		// Format: |image_id(2)index(3)...encrypted content...
//		MessageModel msg = null;
//		if (MessageDecoder.validMessagePartFormat(smsMessageText)) {
//			// Parse remaining metadata
//			int message_id = Util.hexToInt(smsMessageText.substring(1, 3));
//			String cleanEncoded = smsMessageText.replaceAll(Constants.METADATA_REGEX, "");
//			msg = this.processFullCleanEncodedMessage(message_id, cleanEncoded, 1, this.context);
//			mDBHelper.insertOrUpdateMessage(msg);
//		} else {
//			Log.d(Constants.TAG, "message invalid...");
//		}
//		return msg;
//	}
//
//	public byte[] decryptCleanEncoded(String cleanEncoded) {
//		// Takes a full encrypted and base-64 encoded string, with metadata removed, and attempts to
//		// decrypt into a byte array of the original content.
//		try {
//			this.messageType = MessageDecoder.messageType(cleanEncoded);
//		} catch (NumberFormatException e) {
////			FirebaseCrashlytics.getInstance().log("Error getting message type in: " + cleanEncoded);
////			FirebaseCrashlytics.getInstance().recordException(e);
//			return null;
//		}
//
//		cleanEncoded = cleanEncoded.substring(1); // Drop type character
//
//		AesGcmCipher aesCipher = new AesGcmCipher(this.contact.secretAlias);
//		byte[] decrypted = null;
//
//		try {
//			// Base-64 decode
//			byte[] decoded = Base64.decode(cleanEncoded.getBytes(), Base64.NO_WRAP); // TODO: Handle base64 decoding error
//			// Decrypt
//			decrypted = aesCipher.doDecrypt(decoded);
//		} catch (Exception e) {
//			Log.e(Constants.TAG, "Error decrypting: " + e);
//			return null;
//		}
//		return decrypted;
//	}
//
//	// Methods for image processing only
//
//	public Uri decryptAndSaveImage(int message_id, byte[] decrypted, Context context) throws IOException {
//		Bitmap bitmap = BitmapFactory.decodeByteArray(decrypted, 0, decrypted.length);
//
//		String filename = MessageFormat.format("shout_image_{0}_{1}", Util.isoDate(), message_id);
//
//		Uri imageUri = MediaHelper.saveCompressedImageLocallySupportingA9(context, context.getContentResolver(), filename, bitmap);
//
//		Log.d(Constants.TAG, "Saved message " + message_id + " to device at "+imageUri.toString());
//
//		return imageUri;
//	}
//
//	public void cleanUp() {
//		try {
//			contactDBHelper.close();
//			mpDBHelper.close();
//			mDBHelper.close();
//		} catch (Exception e) {
//
//		}
//	}
//
//}
