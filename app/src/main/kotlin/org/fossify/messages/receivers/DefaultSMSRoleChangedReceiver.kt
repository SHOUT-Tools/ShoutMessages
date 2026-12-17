package org.fossify.messages.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.app.role.RoleManager
import android.os.Build
import android.provider.Telephony
import androidx.core.content.edit

const val DEFAULT_SMS_PREFS_SETTINGS = "default_sms_settings"
const val PREF_USER_LEFT_SHOUT_FOR_OTHER_MESSENGER_APP = "pref_user_abandoned_shout_for_other_messenger_app"
const val PREF_USER_RETURNED_TO_SHOUT_AFTER_ABANDONING = "pref_user_returned_to_shout_after_abandoning"

class DefaultSMSRoleChangedReceiver: BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val isRoleHolderChange = action == ROLE_HOLDER_CHANGED_ACTION &&
            (intent.getStringExtra(EXTRA_ROLE_NAME) == null ||
                intent.getStringExtra(EXTRA_ROLE_NAME) == RoleManager.ROLE_SMS)
        val isLegacyDefaultChange = action == Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT

        if (!isRoleHolderChange && !isLegacyDefaultChange) {
            return
        }

        val isOurs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.getSystemService(RoleManager::class.java)
                ?.isRoleHeld(RoleManager.ROLE_SMS) == true
        } else {
            Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
        }

        val preferences =
            context.getSharedPreferences(DEFAULT_SMS_PREFS_SETTINGS, Context.MODE_PRIVATE)
        preferences.edit {
            if (isOurs) {
                if (preferences.getBoolean(PREF_USER_LEFT_SHOUT_FOR_OTHER_MESSENGER_APP, false)) {
                    putBoolean(PREF_USER_LEFT_SHOUT_FOR_OTHER_MESSENGER_APP, false)
                    putBoolean(PREF_USER_RETURNED_TO_SHOUT_AFTER_ABANDONING, true)
                }
            } else {
                putBoolean(PREF_USER_LEFT_SHOUT_FOR_OTHER_MESSENGER_APP, true)
                putBoolean(PREF_USER_RETURNED_TO_SHOUT_AFTER_ABANDONING, false)
            }
        }
    }

    private companion object {
        const val ROLE_HOLDER_CHANGED_ACTION = "android.app.role.action.ROLE_HOLDER_CHANGED"
        const val EXTRA_ROLE_NAME = "android.app.role.extra.ROLE_NAME"
    }
}
