package org.gisa.shout.debugging

import android.content.Context
import android.content.pm.PackageInfo
import com.google.firebase.Firebase
import com.google.firebase.crashlytics.crashlytics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.fossify.messages.BuildConfig
import java.io.BufferedReader
import java.io.InputStreamReader
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter


const val KEY_HANDSHAKE_STATE = "handshake_state"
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

    suspend fun getShoutLog(): String = withContext(Dispatchers.IO) {
        val log = StringBuilder()

        try {
            context.openFileInput(internalLogFilename).use { input ->
                BufferedReader(InputStreamReader(input)).use { reader ->
                    var line: String?
                    log.append(shoutVersionInformation)
                    log.append(phoneInformation)
                    while (reader.readLine().also { line = it } != null) {
                        log.append(line).append(newLine)
                    }
                }
            }
        } catch (e: java.io.FileNotFoundException) {
            log.append("No local logs found.").append(newLine)
        } catch (e: Exception) {
            com.google.firebase.Firebase.crashlytics.recordException(e)
            log.append("Error reading logs: ${e.message}").append(newLine)
        }

        return@withContext log.toString()
    }

    val phoneInformation: String
        get() {
            val osVersion = System.getProperty("os.version")
            val apiLevel = android.os.Build.VERSION.SDK_INT
            val device = android.os.Build.DEVICE
            val model = android.os.Build.MODEL

            return "device $device, model $model, OS version: $osVersion, apiLevel $apiLevel"
        }

    val shoutVersionInformation: String
        get() {
            val versionCode: Int = BuildConfig.VERSION_CODE
            val versionName: String = BuildConfig.VERSION_NAME

            return "ShoutSMS v. $versionCode ($versionName)"
        }


}
