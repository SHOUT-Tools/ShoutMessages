package org.gisa.shout.debugging

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.crashlytics.crashlytics

const val KEY_HANDSHAKE_STATE = "handshake_state"
const val TAG_HANDSHAKE_STATE = "HANDSHAKE"

class LoggingUtils(context: Context) {

    fun logHandshakeStep(text: String) {
        Log.d(TAG_HANDSHAKE_STATE, text)
        Firebase.crashlytics.log(text)
    }

    fun setStringKey(keyName: String, value: String) {
        Firebase.crashlytics.setCustomKey(keyName, value)
    }

    fun setBoolKey(keyName: String, value: Boolean) {
        Firebase.crashlytics.setCustomKey(keyName, value)
    }

    fun setIntKey(keyName: String, value: Int) {
        Firebase.crashlytics.setCustomKey(keyName, value)
    }

    fun setLongKey(keyName: String, value: Int) {
        Firebase.crashlytics.setCustomKey(keyName, value)
    }
}
