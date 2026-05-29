package org.gisa.shout.debugging

import android.R
import android.content.Context
import android.util.Log
import android.widget.TextView
import com.google.firebase.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.crashlytics.crashlytics
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader


const val KEY_HANDSHAKE_STATE = "handshake_state"
const val TAG_HANDSHAKE_STATE = "HANDSHAKE"
const val TAG_SHOUT = "SHOUT"

// TODO: Disable in release by replacing with a no-op in source set.

class LoggingUtils(context: Context) {

    suspend fun waitForNextShoutLog(timeoutMillis: Long = 5000): String? {
        return withTimeoutOrNull(timeoutMillis) {
            logFlow.first()
        }
    }

    private val _logFlow = MutableSharedFlow<String>(extraBufferCapacity = 64)
    val logFlow: SharedFlow<String> = _logFlow.asSharedFlow()

    fun log(message: String) {
        Firebase.crashlytics.log(message)

        if (message.contains("SHOUT")) {
            _logFlow.tryEmit(message)
        }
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
