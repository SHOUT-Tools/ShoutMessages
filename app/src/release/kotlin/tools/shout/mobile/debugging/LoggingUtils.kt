package tools.shout.mobile.debugging

import android.content.Context
import org.fossify.messages.BuildConfig

class LoggingUtils(val context: Context) {

    val newLine: String = System.lineSeparator() ?: "\n"

    fun secureLog(logText: String) {
        // No-op in release builds
    }

    fun secureLogSync(logText: String) {
        // No-op in release builds
    }

    suspend fun getShoutLogText(): String {
        return ""
    }

    val phoneInformation: String
        get() = ""

    val shoutVersionInformation: String
        get() {
            val versionCode: Int = BuildConfig.VERSION_CODE
            val versionName: String = BuildConfig.VERSION_NAME

            return "ShoutSMS v. $versionCode ($versionName)"
        }
}
