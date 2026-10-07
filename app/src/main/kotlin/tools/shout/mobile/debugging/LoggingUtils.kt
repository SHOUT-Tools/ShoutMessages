package tools.shout.mobile.debugging

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.security.crypto.EncryptedFile
import androidx.security.crypto.MasterKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.fossify.messages.BuildConfig
import org.fossify.messages.extensions.getSimCardInformation
import java.io.BufferedReader
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStreamReader
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter


const val TAG_SHOUT = "SHOUT"


class LoggingUtils(val context: Context) {

    private val internalLogFilename = "log.txt"
    val newLine = System.lineSeparator() ?: "\n"
    private val timestampFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")

    private val logFile: File
        get() = File(context.filesDir, internalLogFilename)

    init {
        ensureLogFileExists()
    }

    private fun ensureLogFileExists() {
        try {
            if (!logFile.exists()) {
                logFile.createNewFile()
            }
        } catch (e: Exception) {
            Log.e(TAG_SHOUT, "Error ensuring log file exists: ${e.message}")
        }
    }

    fun secureLog(text: String) {
        try {
            val masterKeyAlias = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC)
            val file = File(context.filesDir, internalLogFilename)

            val encryptedFile = EncryptedFile.Builder(
                file,
                context,
                masterKeyAlias,
                EncryptedFile.FileEncryptionScheme.AES256_GCM_HKDF_4KB
            ).build()

            val currentTimestamp = LocalDateTime.now().format(timestampFormatter)
            val logEntry = "$currentTimestamp [$TAG_SHOUT] $text$newLine"

            encryptedFile.openFileOutput().use { output ->
                output.write(logEntry.toByteArray())
            }
        } catch (e: IOException) {
            Log.e(TAG_SHOUT, "IO failure while writing log", e)
        }
    }

    suspend fun getShoutLog(): String = withContext(Dispatchers.IO) {
        val log = StringBuilder()

        // Always put version and phone information at the very top of the log export
        log.append(shoutVersionInformation).append(newLine)
        log.append(phoneInformation).append(newLine)
        log.append("----------------------------------------").append(newLine)

        try {
            ensureLogFileExists()
            if (logFile.exists() && logFile.length() > 0) {
                context.openFileInput(internalLogFilename).use { input ->
                    BufferedReader(InputStreamReader(input)).use { reader ->
                        var line: String?
                        var hasLogs = false
                        while (reader.readLine().also { line = it } != null) {
                            hasLogs = true
                            log.append(line).append(newLine)
                        }
                        if (!hasLogs) {
                            log.append("No local logs found.").append(newLine)
                        }
                    }
                }
            } else {
                log.append("No local logs found.").append(newLine)
            }
        } catch (_: FileNotFoundException) {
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
