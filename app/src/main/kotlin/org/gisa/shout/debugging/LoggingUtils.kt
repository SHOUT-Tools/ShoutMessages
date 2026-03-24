package org.gisa.shout.debugging

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.crashlytics.crashlytics

class LoggingUtils(context: Context) {

    fun logHandshakeStep(text: String) {
        Log.d("HANDSHAKE", text)
        Firebase.crashlytics.log(text)
    }
}
