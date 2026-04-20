package org.gisa.shout.debugging

import android.content.Context
import com.google.firebase.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.crashlytics.crashlytics

const val KEY_HANDSHAKE_STATE = "handshake_state"
const val TAG_HANDSHAKE_STATE = "HANDSHAKE"
const val TAG_SHOUT = "SHOUT"

class LoggingUtils(context: Context) {

    fun log(text: String) {
        if (BuildConfig.DEBUG) {
            Firebase.crashlytics.log(text)
        }
    }

    fun setStringKey(keyName: String, value: String) {
        Firebase.crashlytics.setCustomKey(keyName, value)
    }

}
