package org.gisa.shout.debugging

import android.R
import android.content.Context
import android.util.Log
import android.widget.TextView
import com.google.firebase.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.crashlytics.crashlytics
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader


const val KEY_HANDSHAKE_STATE = "handshake_state"
const val TAG_HANDSHAKE_STATE = "HANDSHAKE"
const val TAG_SHOUT = "SHOUT"

// TODO: Disable in release by replacing with a no-op in source set.

class LoggingUtils(context: Context) {

    fun log(text: String) {
        Log.d("SHOUT", text)
        Firebase.crashlytics.log(text)
    }

    fun setStringKey(keyName: String, value: String) {
        Firebase.crashlytics.setCustomKey(keyName, value)
    }

    fun getShoutLog(): String {
        val process = Runtime.getRuntime().exec("logcat -d tag")
        val bufferedReader = BufferedReader(
            InputStreamReader(process.inputStream)
        )

        val log = StringBuilder()
        var line: String? = ""
        val newLine = System.getProperty("line.separator")

        while ((bufferedReader.readLine().also { line = it }) != null) {
            if (line != null && line.contains("SHOUT")) {
                log.append(line)
                log.append(newLine)
            }
        }
        return log.toString()
    }

}
