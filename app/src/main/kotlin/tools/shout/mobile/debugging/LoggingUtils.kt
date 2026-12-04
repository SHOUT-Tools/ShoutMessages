package tools.shout.mobile.debugging

import android.content.Context
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.fossify.messages.BuildConfig
import org.fossify.messages.extensions.coroutineScope
import org.fossify.messages.extensions.getSimCardInformation
import org.fossify.messages.extensions.shoutLogsDb
import tools.shout.mobile.models.ShoutLog
import tools.shout.mobile.utils.misc.Timestamp
import java.io.BufferedReader
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStreamReader
import java.time.format.DateTimeFormatter


const val TAG_SHOUT = "SHOUT"


class LoggingUtils(val context: Context) {

    private val internalLogFilename = "log.txt"
    val newLine = System.lineSeparator() ?: "\n"
    private val timestampFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")

    private val logFile: File
        get() = File(context.filesDir, internalLogFilename)


    private fun redactText(text: String): String {
        if (BuildConfig.DEBUG) {
            return text
        }
        val phoneRegex = Regex("(\\+?[0-9][0-9\\s\\-()]{6,}[0-9]|\\b[2-9]\\d{9}\\b|\\b1\\d{10}\\b)")
        return phoneRegex.replace(text, "[REDACTED]")
    }

    fun secureLog(logText: String) {
        val processedText = redactText(logText)
        try {
            coroutineScope.launch(Dispatchers.IO) {
                try {
                    val timestamp = timestampFormatter.format(java.time.LocalDateTime.now())
                    val logEntry = "$timestamp\t$processedText$newLine"
                    logFile.parentFile?.mkdirs()
                    logFile.appendText(logEntry)
                } catch (e: Exception) {
                    e.printStackTrace()
                }

                try {
                    val newLog = ShoutLog(text = processedText)
                    context.shoutLogsDb.insertOrUpdate(newLog)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
        catch(e: Exception) {
            throw e
        }
    }

    fun secureLogSync(logText: String) {
        val processedText = redactText(logText)
        try {
            val timestamp = timestampFormatter.format(java.time.LocalDateTime.now())
            val logEntry = "$timestamp\t$processedText$newLine"
            logFile.parentFile?.mkdirs()
            logFile.appendText(logEntry)
        } catch (e: Exception) {
            e.printStackTrace()
        }

        try {
            val newLog = ShoutLog(text = processedText)
            context.shoutLogsDb.insertOrUpdate(newLog)
        }
        catch(e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun getShoutLogText(): String = withContext(Dispatchers.IO) {
        val outboundLogText = StringBuilder()

        // Always put version and phone information at the very top of the log export
        outboundLogText.append(shoutVersionInformation).append(newLine)
        outboundLogText.append(phoneInformation).append(newLine)
        outboundLogText.append("----------------------------------------").append(newLine)

        try {
            val rawLogs = if (logFile.exists() && logFile.length() > 0) {
                logFile.readText()
            } else {
                val sb = StringBuilder()
                context.shoutLogsDb.getAll().map {
                    val ts = Timestamp.getHumanReadable(it.createdAt)
                    sb.append("$ts\t${it.text}\n")
                }
                sb.toString()
            }
            outboundLogText.append(redactText(rawLogs))
        } catch (_: FileNotFoundException) {
            outboundLogText.append("No local logs found.").append(newLine)
        } catch (e: Exception) {
            outboundLogText.append("Error reading logs: ${e.message}").append(newLine)
        }
        return@withContext outboundLogText.toString()
    }

    val phoneInformation: String
        get() {
            val osVersion = System.getProperty("os.version")
            val apiLevel = Build.VERSION.SDK_INT
            val device = Build.DEVICE
            val model = Build.MODEL
            val simCard = context.getSimCardInformation()?.joinToString()
            val info = "device $device, model $model\nsimCard $simCard, OS version: $osVersion, apiLevel $apiLevel"
            return redactText(info)
        }

    val shoutVersionInformation: String
        get() {
            val versionCode: Int = BuildConfig.VERSION_CODE
            val versionName: String = BuildConfig.VERSION_NAME

            return "ShoutSMS v. $versionCode ($versionName)"
        }

}
