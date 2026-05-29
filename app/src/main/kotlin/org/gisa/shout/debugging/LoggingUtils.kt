package org.gisa.shout.debugging

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.crashlytics.crashlytics
import java.io.BufferedReader
import java.io.InputStreamReader
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter


const val KEY_HANDSHAKE_STATE = "handshake_state"
const val TAG_HANDSHAKE_STATE = "HANDSHAKE"
const val TAG_SHOUT = "SHOUT"

// TODO: Disable in release by replacing with a no-op in source set.

class LoggingUtils(val context: Context) {

    private val internalLogFilename = "log.txt"
    val newLine = System.getProperty("line.separator") ?: "\n"
    private val timestampFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")

    fun log(text: String) {
        context.openFileOutput(internalLogFilename, Context.MODE_APPEND).use { output ->
            val currentTimestamp = LocalDateTime.now().format(timestampFormatter)
            val logEntry = "$currentTimestamp [$TAG_SHOUT] $text$newLine"
            output.write(logEntry.toByteArray())
            Firebase.crashlytics.log(text)
        }
    }

    fun setStringKey(keyName: String, value: String) {
        Firebase.crashlytics.setCustomKey(keyName, value)
    }

    suspend fun getShoutLog(): String {
        val process = Runtime.getRuntime().exec("logcat -d tag")
        val bufferedReader = BufferedReader(
            InputStreamReader(process.inputStream)
        )

        val log = StringBuilder()
        var line: String? = ""

        while ((bufferedReader.readLine().also { line = it }) != null) {
            if (line != null && line.contains("SHOUT")) {
                log.append(line)
                log.append(newLine)
            }
        }

        val phoneInformation = getPhoneInformation()
        log.append(newLine)
        log.append(phoneInformation)
        return log.toString()
    }

    private fun getPhoneInformation(): String {
        val osVersion = System.getProperty("os.version")
        val apiLevel = android.os.Build.VERSION.SDK_INT
        val device = android.os.Build.DEVICE
        val model = android.os.Build.MODEL
        val product = android.os.Build.PRODUCT

        return "device $device, model $model, OS version: $osVersion, apiLevel $apiLevel"
    }

}
