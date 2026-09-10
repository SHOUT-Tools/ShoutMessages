package tools.shout.mobile.debugging

import android.content.Context
import android.os.Build
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.fossify.messages.BuildConfig
import org.fossify.messages.extensions.getSimCardInformation
import java.io.BufferedReader
import java.io.FileNotFoundException
import java.io.InputStreamReader
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter


const val TAG_SHOUT = "SHOUT"



class LoggingUtils(val context: Context) {

    private val internalLogFilename = "log.txt"
    val newLine = System.getProperty("line.separator") ?: "\n"
    private val timestampFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")

    fun secureLog(text: String) {
        /**
         * In release build this will be a no-op.
         */

        Log.d("SHOUT", text)
        context.openFileOutput(internalLogFilename, Context.MODE_APPEND).use { output ->
            val currentTimestamp = LocalDateTime.now().format(timestampFormatter)
            val logEntry = "$currentTimestamp [${TAG_SHOUT}] $text$newLine"
            output.write(logEntry.toByteArray())
        }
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
        } catch (e: FileNotFoundException) {
            log.append("No local logs found.").append(newLine)
        } catch (e: Exception) {
            log.append("Error reading logs: ${e.message}").append(newLine)
        }

        return@withContext log.toString()
    }

    val phoneInformation: String
        get() {
            val osVersion = System.getProperty("os.version")
            val apiLevel = Build.VERSION.SDK_INT
            val device = Build.DEVICE
            val model = Build.MODEL
            val simCard = context.getSimCardInformation()?.joinToString()
            return "device $device, model $model\nsimCard $simCard, OS version: $osVersion, apiLevel $apiLevel"
        }

    val shoutVersionInformation: String
        get() {
            val versionCode: Int = BuildConfig.VERSION_CODE
            val versionName: String = BuildConfig.VERSION_NAME

            return "ShoutSMS v. $versionCode ($versionName)"
        }

}
