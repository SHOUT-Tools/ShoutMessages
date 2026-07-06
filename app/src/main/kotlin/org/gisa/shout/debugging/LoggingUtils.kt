package org.gisa.shout.debugging

import android.content.Context
import android.content.pm.PackageInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.fossify.messages.BuildConfig
import java.io.BufferedReader
import java.io.InputStreamReader
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter


const val KEY_HANDSHAKE_STATE = "handshake_state"
const val TAG_SHOUT = "SHOUT"


class LoggingUtils(val context: Context) {

    private val internalLogFilename = "log.txt"
    val newLine = System.getProperty("line.separator") ?: "\n"
    private val timestampFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")

    fun log(text: String) {
        // No-op in release build
    }

    suspend fun getShoutLog(): String = withContext(Dispatchers.IO) {
        // No-op in release build

        return@withContext ""

    }

    val phoneInformation: String
        get() {
            return ""
        }

    val shoutVersionInformation: String
        get() {
            val versionCode: Int = BuildConfig.VERSION_CODE
            val versionName: String = BuildConfig.VERSION_NAME

            return "ShoutSMS v. $versionCode ($versionName)"
        }


}
