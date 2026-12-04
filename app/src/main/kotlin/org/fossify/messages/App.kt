package org.fossify.messages

//import org.bouncycastle.jce.provider.BouncyCastleProvider
import androidx.appcompat.app.AppCompatDelegate
import com.google.firebase.analytics.FirebaseAnalytics
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.fossify.commons.FossifyApp
import org.fossify.messages.extensions.emojiUtils
import tools.shout.mobile.debugging.LoggingUtils
import java.security.Security

class App : FossifyApp() {
    override val isAppLockFeatureAvailable = true

    override fun onCreate() {
        super.onCreate()
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        FirebaseAnalytics.getInstance(this)
        emojiUtils.load()
        LoggingUtils(this).secureLog("Shout Messages starts up")

        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val loggingUtils = LoggingUtils(this)
                loggingUtils.secureLogSync("App crashed on thread ${thread.name}: ${throwable.stackTraceToString()}")
            } catch (_: Exception) {
            }
            defaultHandler?.uncaughtException(thread, throwable)
        }
    }
}
